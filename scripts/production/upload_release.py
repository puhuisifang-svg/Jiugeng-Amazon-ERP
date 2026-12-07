"""Resumable SSH upload client; SSH identity/known-hosts stay in environment paths."""
import hashlib
import json
import os
import re
from pathlib import Path
import subprocess
import sys
import time

from staged_upload import CHUNK_SIZE, digest_file, validate


def upload(path, revision, invoke, *, sleep=time.sleep, metrics=None):
    metrics = metrics if metrics is not None else {}
    metrics.update(revision=revision, chunks=0, statusQueries=0, retries=0,
                   activationAttempted=False, alreadyActive=False, acknowledgedBytes=0)
    size, digest = path.stat().st_size, digest_file(path)
    base = [revision, digest, str(size)]
    validate(['stage-status', *base])
    expected = invoke(['stage-current'], None).strip()
    if not re.fullmatch('[0-9a-f]{40}', expected):
        raise ValueError('Invalid current server revision')
    if expected == revision:
        metrics['alreadyActive'] = True
        print('Target already active; skip transfer/activation and verify results', flush=True)
        return
    failures = 0
    offset = None
    started = time.monotonic()
    with path.open('rb') as source:
        while True:
            try:
                # A successful chunk ACK is the committed offset. Re-query only
                # initially or after a transport error (including a lost ACK).
                if offset is None:
                    metrics['statusQueries'] += 1
                    status = invoke(['stage-status', *base], None).strip()
                    if not status.isdecimal() or not 0 <= int(status) <= size:
                        raise ValueError('Invalid remote upload offset')
                    offset = int(status)
                    metrics['acknowledgedBytes'] = offset
                if offset == size:
                    break
                source.seek(offset)
                chunk = source.read(CHUNK_SIZE)
                result = invoke(['stage-chunk', *base, str(offset), str(len(chunk)),
                                 hashlib.sha256(chunk).hexdigest()], chunk).strip()
                if result != str(offset + len(chunk)):
                    raise ValueError('Invalid remote chunk acknowledgement')
                print(f'Upload committed: {offset + len(chunk)}/{size}', flush=True)
                offset += len(chunk)
                metrics['acknowledgedBytes'] = offset
                metrics['chunks'] += 1
                failures = 0
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
                offset = None
                failures += 1
                metrics['retries'] += 1
                if failures >= 5:
                    raise
                print('Transfer interrupted; resuming verified prefix', flush=True)
                sleep(min(failures * 3, 15))
    # Never automatically replay activation: a lost acknowledgement needs version inspection.
    metrics['transferSeconds'] = round(time.monotonic() - started, 3)
    metrics['activationAttempted'] = True
    print(invoke(['stage-activate', *base, expected], None, activation=True), end='', flush=True)
    metrics['activationAcknowledged'] = True


def main():
    from release_control import shared_connection, archive_contract, preflight, write_report, validate_origins
    validate_origins(json.loads(os.environ['PRODUCTION_PUBLIC_URLS']))
    path, revision = Path(sys.argv[1]), sys.argv[2]
    metrics = {'revision': revision, 'activationAttempted': False}
    started = time.monotonic()
    try:
        with shared_connection() as call:
            report = preflight(archive_contract(path, revision), call, revision=revision)
            write_report(Path('release-reports/before-upload.json'), report)
            if not report['ok']:
                raise SystemExit(1)
            upload(path, revision, call, metrics=metrics)
    finally:
        metrics['elapsedSeconds'] = round(time.monotonic() - started, 3)
        target = Path('release-reports/upload.json')
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(metrics, indent=2) + '\n')



if __name__ == '__main__':
    main()
