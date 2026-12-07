"""Administrator-only host tool installation, through the existing admin channel.

Not exposed by forced SSH. Validate the reviewed payload digest before use.
No application activation, configuration change or service restart occurs here.
"""
import argparse
import base64
import datetime
import fcntl
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from deploy_contract import HOST_FILES, validate_contract


def install(payload, tools, recovery):
    contract = payload['requirements']
    validate_contract(contract)
    if set(payload['files']) != set(HOST_FILES):
        raise ValueError('Unexpected host tools')
    files = {n: base64.b64decode(v, validate=True) for n, v in payload['files'].items()}
    for name, contents in files.items():
        if hashlib.sha256(contents).hexdigest() != contract['tools'][name]:
            raise ValueError('Host payload checksum mismatch')
        if name.endswith('.py'):
            compile(contents, name, 'exec')
    tools.mkdir(parents=True, exist_ok=True)
    recovery.mkdir(mode=0o700, parents=True, exist_ok=False)
    with tempfile.TemporaryDirectory(prefix='.tools-', dir=tools.parent) as temp:
        staging = Path(temp)
        for name, contents in files.items():
            path = staging/name
            path.write_bytes(contents)
            path.chmod(0o755 if name.endswith('.sh') else 0o644)
            if name.endswith('.sh'):
                subprocess.run(['bash', '-n', str(path)], check=True, capture_output=True)
        existing = []
        for name in HOST_FILES:
            source = tools/name
            if source.exists():
                if source.is_symlink() or not source.is_file():
                    raise ValueError('Unexpected existing host tool type')
                shutil.copy2(source, recovery/name)
                existing.append(name)
        (recovery/'installation.json').write_text(json.dumps({'previous': existing, 'installed': list(HOST_FILES)}))
        replaced = []
        try:
            # Entry points last; no SSH command widens beyond fixed reviewed actions.
            order = [n for n in HOST_FILES if n not in ('receive.sh', 'ssh-entry.sh')] + ['receive.sh', 'ssh-entry.sh']
            for name in order:
                os.replace(staging/name, tools/name)
                replaced.append(name)
            for name, digest in contract['tools'].items():
                if hashlib.sha256((tools/name).read_bytes()).hexdigest() != digest:
                    raise ValueError('Installed checksum mismatch')
        except BaseException:
            for name in reversed(replaced):
                if name in existing:
                    shutil.copy2(recovery/name, tools/name)
                else:
                    (tools/name).unlink()
            raise
    return contract


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('payload', type=Path)
    parser.add_argument('sha256')
    args = parser.parse_args()
    if os.geteuid() != 0 or args.payload.stat().st_size > 1024**2:
        raise SystemExit(2)
    data = args.payload.read_bytes()
    if hashlib.sha256(data).hexdigest() != args.sha256:
        raise ValueError('Payload differs from reviewed digest')
    with Path('/run/lock/jiugeng-deploy.lock').open('a+b') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        backup = Path('/srv/jiugeng/recovery')/('erp121-tools-' + datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ'))
        contract = install(json.loads(data), Path('/usr/local/lib/jiugeng'), backup)
        print(json.dumps({'installed': contract['tools'], 'recovery': str(backup)}))


if __name__ == '__main__':
    main()
