"""Fixed-scope provider readiness. Never execute env files or return their values."""
from decimal import Decimal, InvalidOperation
import re
import stat

CONFIG_PATH = 'infra/production/provider-requirements.json'
FIELDS = {
    'kuaidi100': {
        'ERP_LOGISTICS_KUAIDI100_CUSTOMER': ('secret', None),
        'ERP_LOGISTICS_KUAIDI100_KEY': ('secret', None),
    },
    'amazon_public': {
        'ERP_COLLECTION_AMAZON_ENABLED': ('boolean', None),
    },
    'apify': {
        'ERP_COLLECTION_APIFY_TOKEN': ('secret', None),
        'ERP_COLLECTION_APIFY_ENABLED': ('boolean', None),
        'ERP_COLLECTION_APIFY_DAILY_LIMIT_USD': ('decimal', '3'),
        'ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD': ('decimal', '0.03'),
        'ERP_COLLECTION_APIFY_STORE_LIMIT_USD': ('decimal', '0.50'),
        'ERP_COLLECTION_APIFY_STORE_PAGES': ('integer', '3'),
    },
}
NAMES = {name for fields in FIELDS.values() for name in fields}


def validate_policy(policy):
    if (not isinstance(policy, dict) or set(policy) != {'schema', 'providers'}
            or policy['schema'] != 1 or not isinstance(policy['providers'], dict)
            or set(policy['providers']) not in ({'kuaidi100', 'apify'}, set(FIELDS))
            or ('amazon_public' in policy['providers'] and policy['providers']['amazon_public'] not in ('enabled', 'disabled'))
            or policy['providers']['kuaidi100'] != 'required'
            or policy['providers']['apify'] not in ('staged', 'enabled', 'disabled')):
        raise ValueError('Invalid provider policy; review provider-requirements.json (no secrets)')


def field_status(value, rule):
    if value is None or not value.strip():
        return 'missing'
    kind, maximum = rule
    if kind == 'secret':
        # Reject common example placeholders without returning even a prefix/hash.
        return ('invalid' if len(value) > 4096 or re.search(r'\s|[<>]', value)
                or value.lower() in {'changeme', 'replace_me', 'replace-me', 'your-token', 'your-key'}
                else 'valid')
    if kind == 'boolean':
        return 'valid' if value in ('true', 'false') else 'invalid'
    try:
        number = Decimal(value)
        valid = (bool(re.fullmatch(r'[0-9]+(?:\.[0-9]+)?', value))
                 and number.is_finite() and 0 < number <= Decimal(maximum))
        if kind == 'integer':
            valid = valid and bool(re.fullmatch(r'[0-9]+', value))
        return 'valid' if valid else 'invalid'
    except InvalidOperation:
        return 'invalid'


def snapshot(env, invalid=()):
    result = {}
    for provider, fields in FIELDS.items():
        statuses = {name: ('invalid' if name in invalid else field_status(env.get(name), rule))
                    for name, rule in fields.items()}
        result[provider] = {'fields': statuses}
        if provider in ('apify', 'amazon_public'):
            key = 'ERP_COLLECTION_APIFY_ENABLED' if provider == 'apify' else 'ERP_COLLECTION_AMAZON_ENABLED'
            result[provider]['enabled'] = {'true': True, 'false': False}.get(env.get(key))
    return result


def read_environment(path):
    """Conservative supported subset of systemd EnvironmentFile, never shell source.

    Existing unrelated assignments are ignored. Provider assignments allow one
    unquoted token or a single/double quoted token, no expansion/escape/continuation.
    Unsupported syntax and duplicate provider keys fail closed, not guessed.
    """
    st = path.lstat()
    if not stat.S_ISREG(st.st_mode) or st.st_uid != 0 or st.st_mode & 0o077 or st.st_size > 1024**2:
        raise ValueError('Unsafe environment file')
    env, invalid = {}, set()
    safe_sources = True
    for line in path.read_text().splitlines():
        line = line.strip()
        if not line or line.startswith(('#', ';')):
            continue
        key, sep, value = line.partition('=')
        key = key.strip()
        normalized = re.sub('[^a-z0-9]', '', key.lower())
        if normalized.startswith('spring') or key in ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS'):
            safe_sources = False
        if key not in NAMES:
            if normalized.startswith(('erplogisticskuaidi100', 'erpcollectionapify', 'erpcollectionamazon')):
                safe_sources = False  # Includes misspellings; don't echo unknown input.
            continue
        if key in env or not sep:
            invalid.add(key)
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ('"', "'"):
            value = value[1:-1]
        if not re.fullmatch(r'[A-Za-z0-9_.-]*', value):
            invalid.add(key)
        env[key] = value
    return env, invalid, safe_sources


def collect_config(path, runtime):
    # A malformed file must not leak lines, exception details or credentials.
    try:
        env, invalid, sources = read_environment(path)
        return {'schema': 1, 'fileSafe': True, 'sourcesSafe': sources,
                'configured': snapshot(env, invalid), 'runtime': snapshot(runtime),
                'runtimeMatches': {key: key in env and env[key] == runtime.get(key) for key in sorted(NAMES)}}
    except (OSError, ValueError, UnicodeError):
        return {'schema': 1, 'fileSafe': False}


def assess_config(report, policy, *, after=False):
    validate_policy(policy)
    issues, states = [], {}
    if not isinstance(report, dict) or report.get('schema') != 1:
        return ['CONFIG_PROTOCOL: install reviewed host tools; provider checks unavailable'], states
    if report.get('fileSafe') is not True:
        issues.append('CONFIG_FILE: restore /etc/jiugeng/backend.env as a root-owned 0600 regular file')
    if report.get('sourcesSafe') is not True:
        issues.append('CONFIG_SOURCE: use documented ERP_* names; remove external Spring/JVM overrides or provider typos after review')
    scope = 'runtime' if after else 'configured'
    for provider, mode in policy['providers'].items():
        info = report.get(scope, {}).get(provider, {})
        bad = report.get('fileSafe') is not True or report.get('sourcesSafe') is not True
        for name, rule in FIELDS[provider].items():
            status = info.get('fields', {}).get(name)
            if status != 'valid':
                bad = True
                code = 'CONFIG_MISSING' if status == 'missing' else 'CONFIG_INVALID'
                hint = ('supply privately through administrator channel' if rule[0] == 'secret'
                        else 'set true or false' if rule[0] == 'boolean'
                        else 'set a positive ' + rule[0] + ' <= ' + rule[1])
                issues.append(code + ': ' + name + '; ' + hint)
            if after and report.get('runtimeMatches', {}).get(name) is not True:
                bad = True
                issues.append('CONFIG_NOT_LOADED: ' + name + '; inspect service environment and controlled restart; do not replay deployment')
        if provider in ('apify', 'amazon_public') and mode in ('enabled', 'disabled') and info.get('enabled') is not (mode == 'enabled'):
            bad = True
            issues.append('CONFIG_ACTIVATION: ' + provider + '; expected ' + mode + '; follow migration/budget cutover procedure')
        states[provider] = ('blocked' if bad else 'pending_activation' if provider == 'apify'
                            and info.get('enabled') is False else 'configured')
    return issues, states
