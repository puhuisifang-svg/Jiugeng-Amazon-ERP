"""Root-owned, fixed-scope read-only release checks. Never emits runtime secrets."""
import fcntl
import hashlib
import zipfile
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import urllib.request

from deploy_contract import HOST_FILES, assess, file_hash, valid_migration
from provider_config import collect_config

ROOT = Path('/srv/jiugeng')
TOOLS = Path('/usr/local/lib/jiugeng')


def command(*args, timeout=20):
    return subprocess.check_output(args, stderr=subprocess.DEVNULL, timeout=timeout).decode().strip()


def get_json(url):
    # Fixed loopback endpoints only; no credential-bearing HTTP redirects.
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    with urllib.request.build_opener(NoRedirect).open(url, timeout=5) as response:
        return json.loads(response.read(65536))


def backup_ok(root, pattern, now):
    candidates = sorted(root.glob(pattern), reverse=True)
    if not candidates:
        return False
    path = candidates[0]
    if path.is_symlink() or not -300 <= now - path.stat().st_mtime <= 36 * 3600:
        return False
    proof = path.with_name(path.name + '.sha256')
    if proof.is_symlink() or not proof.is_file():
        return False
    expected = proof.read_text().split()[0]
    if not re.fullmatch('[0-9a-f]{64}', expected) or file_hash(path) != expected:
        return False
    command('gzip', '-t', str(path), timeout=120)
    return True


# Audited Spring property sources for this host's fixed storage/backup policy.
# A config change requires review of storage coverage and an explicit update,
# rather than treating a writable default directory as effective configuration.
APP_CONFIG_HASHES = {
    'application.yml': '6df2d037569e3842f39778f74f32c511b7293d7e96514832de628cf2de985f55',
    'application-mysql.yml': '8cb77c45c36cd0c722331f87497d0c46a789640f214cb9777f1ce84a8c3cbd59',
}


def packaged_storage_sources(jar):
    with zipfile.ZipFile(jar) as archive:
        names = archive.namelist()
        if any(n in names for n in ('BOOT-INF/classes/application.properties',
                                    'BOOT-INF/classes/application-mysql.properties')):
            return False
        for name, digest in APP_CONFIG_HASHES.items():
            if hashlib.sha256(archive.read('BOOT-INF/classes/' + name)).hexdigest() != digest:
                return False
    return True


def default_storage_sources(env, argv, cwd, secret_dir):
    """Fail closed on Spring sources that could silently bypass the backed-up path."""
    default = '/srv/jiugeng/data/development'
    if any(env.get(k) for k in ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS')):
        return False
    if any(re.sub('[^a-z0-9]', '', k.lower()).startswith('spring') for k in env):
        return False
    if any(re.sub('[^a-z0-9]', '', k.lower()).startswith('appdevelopment') and k != 'APP_DEVELOPMENT_STORAGE_DIR' for k in env):
        return False
    if env.get('ERP_DEVELOPMENT_STORAGE_DIR', default) != default or env.get('APP_DEVELOPMENT_STORAGE_DIR', default) != default:
        return False
    if any(arg.startswith('-D') for arg in argv) or '-jar' not in argv:
        return False
    start = argv.index('-jar')
    if argv[start + 1:] != ['/srv/jiugeng/current/backend.jar', '--spring.profiles.active=mysql',
                            '--server.address=127.0.0.1', '--server.port=8080']:
        return False
    # Spring's default external config search locations. Even an unrelated file
    # requires review because it can import another property source.
    if any(cwd.glob('application*')) or (cwd/'config').exists():
        return False
    if not secret_dir.is_dir():
        return False
    # This application's configtree uses flat credential keys only, not Spring
    # property names. Unknown/nested keys require review; values are never read.
    allowed = {'mysql_app_password', 'smtp_password', 'sms_webhook_token',
               'user_defaults_key', 'oss-credentials'}
    return all(p.is_file() and not p.is_symlink() and p.name in allowed for p in secret_dir.iterdir())


def collect(*, lock_held=False):
    result = {'schema': 1, 'checkedAt': int(time.time()), 'checks': {}, 'tools': {}, 'migrations': []}
    checks = result['checks']
    def check(name, operation):
        try:
            checks[name] = operation() is True
        except Exception:
            checks[name] = False
    for name in HOST_FILES:
        try:
            path = TOOLS/name
            # Refuse writable/unowned host tools, including symlinks.
            st = path.stat()
            if path.is_symlink() or st.st_uid != 0 or st.st_mode & 0o022:
                continue
            result['tools'][name] = file_hash(path)
        except OSError:
            pass
    check('gate', lambda: Path('/etc/jiugeng/deploy-enabled').is_file())
    check('disk', lambda: shutil.disk_usage(ROOT).free >= 3 * 1024**3)
    def lock_available():
        if lock_held:
            return True
        # Opening an existing lock without truncation; never delete another owner's lock.
        with Path('/run/lock/jiugeng-deploy.lock').open('rb') as stream:
            fcntl.flock(stream, fcntl.LOCK_EX | fcntl.LOCK_NB)
            fcntl.flock(stream, fcntl.LOCK_UN)
        return True
    check('lock', lock_available)
    check('services', lambda: all(command('systemctl', 'is-active', s) == 'active'
                                  for s in ('jiugeng', 'mysql', 'caddy')))
    check('health', lambda: get_json('http://127.0.0.1:8080/actuator/health').get('status') == 'UP')
    try:
        revision = (ROOT/'current').resolve(strict=True).name
        if re.fullmatch('[0-9a-f]{40}', revision):
            result['revision'] = revision
    except OSError:
        pass
    def backend_revision():
        pid = command('systemctl', 'show', '-p', 'MainPID', '--value', 'jiugeng')
        return pid.isdecimal() and pid != '0' and Path('/proc', pid, 'cwd').resolve().name == result.get('revision')
    check('backend_revision', backend_revision)
    check('frontend', lambda: bool(result.get('revision')) and
          get_json('http://127.0.0.1:4173/version.json').get('revision') == result['revision'])
    check('backup_sql', lambda: backup_ok(ROOT/'backups', 'mysql-*.sql.gz', time.time()))
    check('backup_files', lambda: backup_ok(ROOT/'backups', 'development-*.tar.gz', time.time()))
    def directory():
        pid = command('systemctl', 'show', '-p', 'MainPID', '--value', 'jiugeng')
        if not pid.isdecimal() or pid == '0':
            return False
        env = dict(entry.decode().split('=', 1) for entry in Path('/proc', pid, 'environ').read_bytes().split(bytes([0])) if b'=' in entry)
        argv = [x.decode() for x in Path('/proc', pid, 'cmdline').read_bytes().split(bytes([0])) if x]
        if not default_storage_sources(env, argv, Path('/proc', pid, 'cwd').resolve(),
                                       Path(env.get('ERP_MYSQL_SECRET_DIR', '/nonexistent'))):
            return False
        if not packaged_storage_sources(ROOT/'current/backend.jar'):
            return False
        path = ROOT/'data/development'
        if not path.is_dir() or path.is_symlink():
            return False
        command('runuser', '-u', 'jiugeng', '--', 'test', '-w', str(path))
        command('runuser', '-u', 'jiugeng', '--', 'test', '-x', str(path))
        return True
    check('development_directory', directory)
    def migrations():
        rows = command('mysql', '--batch', '--skip-column-names', 'jiugeng_erp', '-e',
                       'SELECT script,success FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank')
        parsed = [row.split('\t') for row in rows.splitlines()]
        if not parsed or any(len(row) != 2 or row[1] != '1' or
                             not valid_migration(row[0]) for row in parsed):
            return False
        result['migrations'] = [row[0] for row in parsed]
        return True
    check('migrations', migrations)
    try:
        pid = command('systemctl', 'show', '-p', 'MainPID', '--value', 'jiugeng')
        if not pid.isdecimal() or pid == '0':
            raise ValueError('Service process unavailable')
        runtime = dict(entry.decode().split('=', 1) for entry in Path('/proc', pid, 'environ').read_bytes().split(bytes([0])) if b'=' in entry)
        result['providerConfig'] = collect_config(Path('/etc/jiugeng/backend.env'), runtime)
    except Exception:
        result['providerConfig'] = {'schema': 1, 'fileSafe': False}
    return result


def main():
    if os.geteuid() != 0:
        raise SystemExit(2)
    if len(sys.argv) == 1:
        print(json.dumps(collect(), sort_keys=True))
    elif len(sys.argv) == 3 and sys.argv[1] == 'activation':
        # Internal receiver call only, after the global lock and safe unpack.
        manifest = json.loads(Path(sys.argv[2]).read_text())
        issues = assess(collect(lock_held=True), manifest.get('requirements'))
        if not packaged_storage_sources(Path(sys.argv[2]).parent/'backend.jar'):
            issues.append('STORAGE_CONFIG: target property sources need backup coverage review')
        if issues:
            print('\n'.join(issues), file=sys.stderr)
            raise SystemExit(1)
        print('Activation preflight passed')
    else:
        raise SystemExit(2)


if __name__ == '__main__':
    main()
