"""Preflight and externally verified release receipts, without business data."""
import argparse
from contextlib import contextmanager
from functools import partial
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tarfile
import tempfile
import time
import urllib.parse
import urllib.request
import uuid

from deploy_contract import assess, requirements, validate_contract
from provider_config import assess_config


def ssh_command(control_path=None):
    ssh = ['ssh', '-T', '-o', 'BatchMode=yes', '-o', 'IdentitiesOnly=yes',
           '-o', 'StrictHostKeyChecking=yes', '-o', 'ConnectTimeout=15',
           '-o', 'ServerAliveInterval=20', '-o', 'ServerAliveCountMax=3',
           '-o', 'UserKnownHostsFile=' + os.environ['DEPLOY_KNOWN_HOSTS_FILE'],
           '-i', os.environ['DEPLOY_KEY_FILE']]
    if control_path is not None:
        ssh += ['-o', 'ControlMaster=auto', '-o', 'ControlPersist=60',
                '-o', 'ControlPath=' + str(control_path)]
    return [*ssh, 'erp-deploy@' + os.environ['DEPLOY_HOST']]


@contextmanager
def shared_connection():
    # A private, short-lived socket; never share authentication across CI jobs.
    with tempfile.TemporaryDirectory(prefix='erp-ssh-') as directory:
        control_path = Path(directory) / 'control'
        try:
            yield partial(invoke, control_path=control_path)
        finally:
            if control_path.exists():
                command = ssh_command(control_path)
                try:
                    subprocess.run([*command[:-1], '-O', 'exit', command[-1]],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                                   timeout=10, check=False)
                except (OSError, subprocess.TimeoutExpired):
                    pass  # Preserve the original result; idle master expires in 60 seconds.


def invoke(args, data=None, activation=False, *, control_path=None):
    ssh = ssh_command(control_path)
    result = subprocess.run([*ssh, ' '.join(args)], input=data or b'', stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, timeout=900 if activation else 300)
    if result.returncode:
        # Root tools return only operational output, but SSH diagnostics can include config paths.
        if activation:
            print(result.stdout.decode(errors='replace'), end='')
            print(result.stderr.decode(errors='replace'), file=sys.stderr, end='')
        raise subprocess.CalledProcessError(result.returncode, args[0])
    return result.stdout.decode()


def archive_contract(path, revision):
    with tarfile.open(path, 'r:gz') as archive:
        entries = [m for m in archive.getmembers() if m.name == 'manifest.json']
        if len(entries) != 1 or not entries[0].isfile() or entries[0].size > 4 * 1024**2:
            raise ValueError('Invalid release manifest')
        manifest = json.load(archive.extractfile(entries[0]))
    if manifest.get('revision') != revision:
        raise ValueError('Release revision mismatch')
    validate_contract(manifest.get('requirements'))
    return manifest['requirements']


def preflight(contract, call=invoke, *, revision=None, after=False):
    report = json.loads(call(['stage-preflight']))
    issues = assess(report, contract, revision=revision, after=after)
    states = {}
    if contract['schema'] == 2:
        _, states = assess_config(report.get('providerConfig'), contract['providerConfig'], after=after)
    return {'stage': 'postdeploy' if after else 'preflight', 'revision': revision,
            'checkedAt': int(time.time()), 'ok': not issues, 'issues': issues, 'providers': states, 'host': report}


def validate_origin(url):
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme not in ('http', 'https') or not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment or parsed.path not in ('', '/'):
        raise ValueError('Expected a public origin without credentials/path')


def validate_origins(origins):
    if not isinstance(origins, list) or len(origins) != 2 or len(set(origins)) != 2:
        raise ValueError('Exactly two distinct public ERP origins required')
    for origin in origins:
        validate_origin(origin)


def public_version(url):
    validate_origin(url)
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    request = urllib.request.Request(url.rstrip('/') + '/version.json?release_check=' + uuid.uuid4().hex,
                                     headers={'Cache-Control': 'no-cache, no-store', 'Pragma': 'no-cache'})
    with urllib.request.build_opener(NoRedirect).open(request, timeout=10) as response:
        return json.loads(response.read(65536)).get('revision')


def verify_public(revision, origins, *, reader=public_version, sleep=time.sleep, attempts=6):
    validate_origins(origins)
    results = []
    for attempt in range(attempts):
        results = []
        for index, origin in enumerate(origins):
            try:
                ok = reader(origin) == revision
            except Exception:
                ok = False
            results.append({'entry': index + 1, 'ok': ok})
        if all(r['ok'] for r in results):
            break
        if attempt < attempts - 1:
            sleep(5)
    return results


def write_report(path, report):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(report, indent=2) + '\n')
    summary = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary:
        with open(summary, 'a') as out:
            out.write('\n### ' + report['stage'] + '\n\n')
            out.write('Target: `' + str(report.get('revision', '')) + '`\n\n')
            out.write('Passed\n' if report['ok'] else 'Blocked / not verified\n')
            for issue in report.get('issues', []):
                out.write('- ' + issue + '\n')
            for provider, state in report.get('providers', {}).items():
                out.write('- Provider `' + provider + '`: `' + state + '` (configuration only, not live API acceptance)\n')
    print(json.dumps({k: report[k] for k in ('stage', 'ok', 'issues', 'providers') if k in report}))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=('preflight', 'verify', 'notify'))
    parser.add_argument('revision')
    parser.add_argument('--archive', type=Path)
    parser.add_argument('--contract', type=Path)
    parser.add_argument('--report', type=Path, required=True)
    args = parser.parse_args()
    if not re.fullmatch('[0-9a-f]{40}', args.revision):
        parser.error('full SHA required')
    if args.action == 'notify':
        # Only the same job's fully successful verification can trigger a notification.
        proof = json.loads(args.report.read_text())
        if proof.get('stage') != 'postdeploy' or proof.get('ok') is not True or proof.get('revision') != args.revision:
            raise ValueError('Successful release verification required')
        # Everything after verification belongs to the notification result,
        # including receipt I/O. It must never invalidate a verified release.
        try:
            try:
                status = json.loads(invoke(['stage-notify', args.revision]))
            except Exception:
                status = {'status': 'unavailable'}
            Path(str(args.report) + '.sms.json').write_text(json.dumps(status) + '\n')
            print('Release SMS: ' + status.get('status', 'unknown'))
            summary = os.environ.get('GITHUB_STEP_SUMMARY')
            if summary:
                with open(summary, 'a') as out:
                    out.write('\nSMS: `' + status.get('status', 'unknown') + '` (independent of deployment result)\n')
        except Exception:
            print('::warning::Notification or receipt unavailable; verified deployment remains successful')
        return
    report = {'stage': 'postdeploy' if args.action == 'verify' else 'preflight',
              'revision': args.revision, 'ok': False, 'issues': []}
    try:
        contract = (archive_contract(args.archive, args.revision) if args.archive else
                    json.loads(args.contract.read_text()) if args.contract else requirements(Path('.')))
        if args.action == 'preflight':
            validate_origins(json.loads(os.environ['PRODUCTION_PUBLIC_URLS']))
        report = preflight(contract, revision=args.revision, after=args.action == 'verify')
        if args.action == 'verify':
            origins = json.loads(os.environ['PRODUCTION_PUBLIC_URLS'])
            report['public'] = verify_public(args.revision, origins)
            if not all(item['ok'] for item in report['public']):
                report['issues'].append('PUBLIC_VERSION: inspect proxy/cache/DNS; do not replay activation')
            report['ok'] = report['ok'] and all(item['ok'] for item in report['public'])
    except Exception as error:
        report.update(ok=False, issues=['CHECK_UNAVAILABLE: ' + type(error).__name__ +
                      '; inspect credentials/host tools/connectivity; no release success claimed'])
    write_report(args.report, report)
    if not report['ok']:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
