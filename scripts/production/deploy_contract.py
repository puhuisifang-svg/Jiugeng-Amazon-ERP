"""Versioned, non-secret host requirements carried inside the tested artifact."""
import hashlib
import json
import re
from pathlib import Path
from provider_config import CONFIG_PATH, assess_config, validate_policy

HOST_FILES = ('backup.sh', 'receive.sh', 'receive_stream.py', 'release.py',
              'ssh-entry.sh', 'staged_upload.py', 'deploy_contract.py',
              'host_checks.py', 'release_sms.py', 'provider_config.py')
MIGRATIONS = 'deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration'
JAVA_MIGRATIONS = 'deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/db/migration'


def valid_migration(value):
    return isinstance(value, str) and bool(re.fullmatch(
        r'(?:V[0-9_]+__[A-Za-z0-9_]+\.sql|db\.migration\.V[0-9_]+__[A-Za-z0-9_]+)', value))


def migration_names(paths):
    names = []
    for value in paths:
        path = Path(value)
        if path.parent.as_posix().endswith(MIGRATIONS):
            name = path.name
        elif path.parent.as_posix().endswith(JAVA_MIGRATIONS) and path.suffix == '.java':
            name = 'db.migration.' + path.stem
        else:
            continue
        if valid_migration(name):
            names.append(name)
    return sorted(names)


def file_hash(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(block)
    return digest.hexdigest()


def requirements(repo):
    policy = json.loads((repo/CONFIG_PATH).read_text())
    validate_policy(policy)
    return {'schema': 2, 'providerConfig': policy,
            'tools': {name: file_hash(repo/'scripts/production'/name) for name in HOST_FILES},
            'migrations': migration_names([*(repo/MIGRATIONS).glob('V*__*.sql'),
                                           *(repo/JAVA_MIGRATIONS).glob('V*__*.java')])}


def validate_contract(contract):
    if (not isinstance(contract, dict) or contract.get('schema') not in (1, 2)
            or set(contract.get('tools', {})) != set(HOST_FILES)
            or not all(re.fullmatch('[0-9a-f]{64}', str(v)) for v in contract['tools'].values())
            or not isinstance(contract.get('migrations'), list)
            or not contract['migrations'] or len(contract['migrations']) > 10000
            or not all(valid_migration(v) for v in contract['migrations'])):
        raise ValueError('Invalid or missing deployment requirements; rebuild a tested package')
    if contract['schema'] == 2:
        validate_policy(contract.get('providerConfig'))
    elif 'providerConfig' in contract:
        raise ValueError('Provider policy requires deployment schema 2')


def assess(report, contract, *, revision=None, after=False):
    validate_contract(contract)
    issues = []
    if report.get('schema') != 1:
        return ['HOST_PROTOCOL: install reviewed ERP-121 host tools before release']
    for name, digest in contract['tools'].items():
        if report.get('tools', {}).get(name) != digest:
            issues.append('HOST_TOOL_DRIFT: ' + name + '; install reviewed host tools')
    for check, ok in report.get('checks', {}).items():
        if ok is not True:
            issues.append('HOST_CHECK: ' + check + '; inspect server before retry')
    required = {'gate', 'disk', 'lock', 'services', 'health', 'backend_revision', 'frontend', 'backup_sql',
                'backup_files', 'development_directory', 'migrations'}
    if not required <= report.get('checks', {}).keys():
        issues.append('INCOMPLETE_REPORT: required server checks missing')
    applied = set(report.get('migrations', []))
    target = set(contract['migrations'])
    if not applied <= target:
        issues.append('SCHEMA_AHEAD: target omits applied migrations; forward fix required')
    if after and applied != target:
        issues.append('SCHEMA_INCOMPLETE: target migrations not all applied')
    if after and report.get('revision') != revision:
        issues.append('VERSION_MISMATCH: current server revision differs from target')
    if contract['schema'] == 2:
        config_issues, _ = assess_config(report.get('providerConfig'), contract['providerConfig'], after=after)
        issues.extend(config_issues)
    return issues
