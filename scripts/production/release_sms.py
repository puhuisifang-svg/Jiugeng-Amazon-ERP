"""One notification attempt per verified revision; secrets stay root-only on host.

A timeout can mean provider acceptance with a lost response. Persist 'pending'
BEFORE calling SendSms and never auto-retry an ambiguous result. OutId is a
trace identifier, not an idempotency guarantee. Provider OK means accepted,
not proof of delivery to the handset.
"""
import datetime
import fcntl
import hashlib
import hmac
import json
import os
from pathlib import Path
import re
import sys
import urllib.parse
import urllib.request
import uuid

CONFIG = Path('/etc/jiugeng/release-sms.json')
STATE = Path('/srv/jiugeng/notifications')


def signed_request(config, revision, *, now=None, nonce=None):
    params = {'PhoneNumbers': config['phone'], 'SignName': config['sign'],
              'TemplateCode': config['template'], 'OutId': 'release-' + revision}
    query = urllib.parse.urlencode(sorted(params.items()), quote_via=urllib.parse.quote, safe='~')
    payload_hash = hashlib.sha256(b'').hexdigest()
    headers = {'host': 'dysmsapi.aliyuncs.com', 'x-acs-action': 'SendSms',
               'x-acs-version': '2017-05-25', 'x-acs-content-sha256': payload_hash,
               'x-acs-date': now or datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'),
               'x-acs-signature-nonce': nonce or str(uuid.uuid4())}
    if config.get('securityToken'):
        headers['x-acs-security-token'] = config['securityToken']
    names = ';'.join(sorted(headers))
    canonical_headers = ''.join(k + ':' + headers[k].strip() + '\n' for k in sorted(headers))
    canonical = '\n'.join(('POST', '/', query, canonical_headers, names, payload_hash))
    to_sign = 'ACS3-HMAC-SHA256\n' + hashlib.sha256(canonical.encode()).hexdigest()
    signature = hmac.new(config['accessKeySecret'].encode(), to_sign.encode(), hashlib.sha256).hexdigest()
    headers['Authorization'] = ('ACS3-HMAC-SHA256 Credential=' + config['accessKeyId'] +
                                ',SignedHeaders=' + names + ',Signature=' + signature)
    return urllib.request.Request('https://dysmsapi.aliyuncs.com/?' + query,
                                  data=b'', headers=headers, method='POST')


def send(config, revision):
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    with urllib.request.build_opener(NoRedirect).open(signed_request(config, revision), timeout=20) as response:
        result = json.loads(response.read(65536))
    # Never return provider messages: they can contain phone/template parameters.
    if result.get('Code') == 'OK':
        return {'status': 'accepted', 'bizId': str(result.get('BizId', ''))[:128]}
    return {'status': 'rejected', 'code': re.sub('[^A-Za-z0-9_.-]', '', str(result.get('Code', 'UNKNOWN')))[:100]}


def instance_credentials(role):
    if not re.fullmatch('[A-Za-z0-9_-]{1,64}', role):
        raise ValueError('Invalid instance role')
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect)
    base = 'http://100.100.100.200/latest/'
    request = urllib.request.Request(base + 'api/token', data=b'', method='PUT',
                                    headers={'X-aliyun-ecs-metadata-token-ttl-seconds': '60'})
    with opener.open(request, timeout=3) as response:
        token = response.read(4096).decode()
    request = urllib.request.Request(base + 'meta-data/ram/security-credentials/' + role,
                                    headers={'X-aliyun-ecs-metadata-token': token})
    with opener.open(request, timeout=3) as response:
        value = json.loads(response.read(16384))
    if value.get('Code') != 'Success':
        raise ValueError('Instance credentials unavailable')
    return {'accessKeyId': value['AccessKeyId'], 'accessKeySecret': value['AccessKeySecret'],
            'securityToken': value['SecurityToken']}


def load_config(path):
    st = path.stat()
    if path.is_symlink() or st.st_uid != 0 or st.st_mode & 0o077:
        raise ValueError('SMS config must be root-owned 0600')
    config = json.loads(path.read_text())
    if (config.get('enabled') is not True or not re.fullmatch(r'1[0-9]{10}', config.get('phone', ''))
            or not re.fullmatch('SMS_[0-9]+', config.get('template', ''))
            or not isinstance(config.get('sign'), str) or not config['sign']):
        raise ValueError('SMS config incomplete')
    config.update(instance_credentials(config.get('instanceRole', '')))
    return config


def record(path, value):
    temp = path.with_suffix('.tmp')
    with temp.open('w') as stream:
        json.dump(value, stream)
        stream.flush()
        os.fsync(stream.fileno())
    os.replace(temp, path)
    fd = os.open(path.parent, os.O_RDONLY)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def notify(revision, *, state=STATE, config_path=CONFIG, sender=send, check=None):
    if not re.fullmatch('[0-9a-f]{40}', revision):
        raise ValueError('Invalid revision')
    if check is not None and not check(revision):
        return {'status': 'blocked', 'code': 'RELEASE_NOT_VERIFIED'}
    try:
        config = load_config(config_path)
    except Exception:
        return {'status': 'not_configured'}
    state.mkdir(mode=0o700, parents=True, exist_ok=True)
    with (state/'.lock').open('a+b') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        path = state/(revision + '.json')
        if path.exists():
            previous = json.loads(path.read_text())
            return {'status': 'already_attempted', 'previousStatus': previous['status']}
        receipt = {'revision': revision, 'status': 'pending'}
        record(path, receipt)
        try:
            receipt.update(sender(config, revision))
        except Exception:
            receipt.update(status='unknown', code='CHECK_PROVIDER_BEFORE_MANUAL_RETRY')
        record(path, receipt)
        return {k: v for k, v in receipt.items() if k != 'revision'}


def main():
    if os.geteuid() != 0 or len(sys.argv) != 2:
        raise SystemExit(2)
    from host_checks import collect
    from deploy_contract import assess
    revision = sys.argv[1]
    # Serialize with activation; never send a success SMS during a different deployment.
    with Path('/run/lock/jiugeng-deploy.lock').open('rb') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        def verified(target):
            manifest = json.loads(Path('/srv/jiugeng/current/manifest.json').read_text())
            return manifest.get('revision') == target and not assess(
                collect(lock_held=True), manifest.get('requirements'), revision=target, after=True)
        print(json.dumps(notify(revision, check=verified)))


if __name__ == '__main__':
    try:
        main()
    except Exception:
        print(json.dumps({'status': 'unavailable', 'code': 'INSPECT_NOTIFICATION_STATE'}))
        raise SystemExit(1)
