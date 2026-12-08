import contextlib
import copy
import gzip
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from deploy_contract import HOST_FILES, assess, requirements, validate_contract, valid_migration, migration_names, MIGRATIONS, JAVA_MIGRATIONS
from host_checks import backup_ok, default_storage_sources, packaged_storage_sources, APP_CONFIG_HASHES
from release_control import archive_contract, preflight, verify_public
from release_sms import notify, signed_request
from upload_release import upload

SHA = 'a' * 40
CONTRACT = {'schema': 1, 'tools': {n: 'b'*64 for n in HOST_FILES}, 'migrations': ['V1__initial.sql', 'V2__next.sql']}
CHECKS = ('gate', 'disk', 'lock', 'services', 'health', 'backend_revision', 'frontend', 'backup_sql', 'backup_files', 'development_directory', 'migrations')


def healthy():
    return {'schema': 1, 'revision': SHA, 'tools': CONTRACT['tools'].copy(),
            'checks': dict.fromkeys(CHECKS, True), 'migrations': CONTRACT['migrations'].copy()}


class ChecksTest(unittest.TestCase):
    def test_contract_fails_closed_and_does_not_accept_arbitrary_host_paths(self):
        for value in (None, {}, {'schema': 2}, {**CONTRACT, 'tools': {'../../etc/shadow': 'b'*64}},
                      {**CONTRACT, 'migrations': ['../../secret']}):
            with self.subTest(value=value), self.assertRaises(ValueError):
                validate_contract(value)

    def test_drift_lock_missing_backups_and_incomplete_reports_block(self):
        self.assertEqual(assess(healthy(), CONTRACT), [])
        for check in CHECKS:
            r = healthy()
            r['checks'][check] = False
            self.assertTrue(assess(r, CONTRACT), check)
            del r['checks'][check]
            self.assertTrue(assess(r, CONTRACT), check)
        r = healthy(); r['tools']['backup.sh'] = 'c'*64
        self.assertIn('HOST_TOOL_DRIFT', assess(r, CONTRACT)[0])
        self.assertTrue(assess({}, CONTRACT))

    def test_migration_gap_allowed_only_before_activation_not_after(self):
        r = healthy(); r['migrations'] = ['V1__initial.sql']
        self.assertEqual(assess(r, CONTRACT), [])
        self.assertTrue(assess(r, CONTRACT, revision=SHA, after=True))
        r['migrations'].append('V3__unknown.sql')
        self.assertTrue(assess(r, CONTRACT))
        self.assertTrue(assess(healthy(), CONTRACT, revision='c'*40, after=True))

    def test_java_and_sql_migration_inventory_matches_flyway_names(self):
        names = migration_names([MIGRATIONS + '/V1__initial.sql',
                                 JAVA_MIGRATIONS + '/V28__shipment_dispatch.java',
                                 JAVA_MIGRATIONS + '/Helper.java'])
        self.assertEqual(names, ['V1__initial.sql', 'db.migration.V28__shipment_dispatch'])
        contract = {**CONTRACT, 'migrations': names}
        validate_contract(contract)
        report = {**healthy(), 'migrations': names}
        self.assertEqual(assess(report, contract, revision=SHA, after=True), [])
        report['migrations'] = names[:1]
        self.assertTrue(assess(report, contract, revision=SHA, after=True))
        for value in ('db.other.V28__bad', 'db.migration.Helper', '../V1__initial.sql'):
            self.assertFalse(valid_migration(value))
        repo = Path(__file__).resolve().parents[2]
        actual = requirements(repo)['migrations']
        self.assertIn('db.migration.V28__shipment_dispatch', actual)
        self.assertIn('V114__fba_replenishment_plans.sql', actual)

    def test_preflight_is_read_only(self):
        calls = []
        def call(args):
            calls.append(args)
            return json.dumps(healthy())
        self.assertTrue(preflight(CONTRACT, call)['ok'])
        self.assertEqual(calls, [['stage-preflight']])

    def test_public_checks_require_both_actual_revisions_and_retry_cache_mismatch(self):
        calls = []
        def reader(url):
            calls.append(url)
            return 'old' if len(calls) <= 2 else SHA
        self.assertTrue(all(x['ok'] for x in verify_public(SHA, ['https://one.invalid','http://two.invalid'], reader=reader, sleep=lambda _: None)))
        result = verify_public(SHA, ['https://one.invalid','http://two.invalid'], reader=lambda u: SHA if 'one' in u else 'wrong', sleep=lambda _: None, attempts=2)
        self.assertEqual([r['ok'] for r in result], [True, False])
        with self.assertRaises(ValueError):
            verify_public(SHA, ['https://one.invalid'])

    def test_same_sha_retry_never_reactivates(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'bundle'; path.write_bytes(b'bytes')
            calls = []
            def call(args, data, **kw):
                calls.append(args[0]); return SHA
            with contextlib.redirect_stdout(io.StringIO()):
                upload(path, SHA, call)
            self.assertEqual(calls, ['stage-current'])

    def test_backup_freshness_hash_gzip_and_symlink(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d); path = root/'mysql-20000101T000000Z.sql.gz'
            self.assertFalse(backup_ok(root, 'mysql-*.sql.gz', 10000))
            path.write_bytes(gzip.compress(b'backup')); os.utime(path, (10000,10000))
            proof = path.with_name(path.name + '.sha256')
            proof.write_text(hashlib.sha256(path.read_bytes()).hexdigest() + '  backup\n')
            self.assertTrue(backup_ok(root, 'mysql-*.sql.gz', 10000))
            self.assertFalse(backup_ok(root, 'mysql-*.sql.gz', 200000))
            self.assertFalse(backup_ok(root, 'mysql-*.sql.gz', 1))
            proof.write_text('0'*64)
            self.assertFalse(backup_ok(root, 'mysql-*.sql.gz', 10000))
            proof.unlink(); proof.symlink_to(path)
            self.assertFalse(backup_ok(root, 'mysql-*.sql.gz', 10000))

    def test_storage_overrides_are_rejected_even_if_default_exists(self):
        argv = ['java', '-Xmx1024m', '-jar', '/srv/jiugeng/current/backend.jar',
                '--spring.profiles.active=mysql', '--server.address=127.0.0.1', '--server.port=8080']
        with tempfile.TemporaryDirectory() as d:
            cwd = Path(d)/'release'; cwd.mkdir()
            secrets = Path(d)/'secrets'; secrets.mkdir(); (secrets/'mysql_app_password').touch()
            self.assertTrue(default_storage_sources({}, argv, cwd, secrets))
            self.assertTrue(default_storage_sources({
                'ERP_LOGISTICS_KUAIDI100_CUSTOMER': 'synthetic-customer',
                'ERP_LOGISTICS_KUAIDI100_KEY': 'synthetic-key',
                'ERP_COLLECTION_APIFY_TOKEN': 'synthetic-token',
                'ERP_COLLECTION_APIFY_ENABLED': 'false',
                'ERP_COLLECTION_APIFY_DAILY_LIMIT_USD': '1',
                'ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD': '0.03',
                'ERP_COLLECTION_APIFY_STORE_LIMIT_USD': '0.50',
                'ERP_COLLECTION_APIFY_STORE_PAGES': '3',
            }, argv, cwd, secrets))
            for env in ({'ERP_DEVELOPMENT_STORAGE_DIR':'/elsewhere'}, {'APP_DEVELOPMENT_STORAGEDIR':'/elsewhere'},
                        {'SPRING_CONFIG_ADDITIONAL_LOCATION':'file:/etc/jiugeng/integrations.properties'},
                        {'SPRING_CONFIG_IMPORT':'file:/elsewhere'}, {'JAVA_TOOL_OPTIONS':'-Dapp.development.storage-dir=/elsewhere'},
                        {'SPRING_APPLICATION_JSON':'{}'}):
                self.assertFalse(default_storage_sources(env, argv, cwd, secrets))
            self.assertFalse(default_storage_sources({}, argv+['--app.development.storage-dir=/elsewhere'], cwd, secrets))
            self.assertFalse(default_storage_sources({}, ['java','-Dfoo=bar']+argv[1:], cwd, secrets))
            (cwd/'application.yml').touch()
            self.assertFalse(default_storage_sources({}, argv, cwd, secrets))
            (cwd/'application.yml').unlink(); (secrets/'app.development.storage-dir').touch()
            self.assertFalse(default_storage_sources({}, argv, cwd, secrets))

    def test_activation_guard_precedes_service_stop_and_is_under_lock(self):
        source = Path(__file__).with_name('receive.sh').read_text()
        self.assertLess(source.index('flock -n'), source.index('host_checks.py activation'))
        self.assertLess(source.index('host_checks.py activation'), source.index('systemctl stop jiugeng'))
        self.assertLess(source.index('release.py unpack'), source.index('host_checks.py activation'))

    def test_forced_commands_cannot_add_notification_recipient_or_run_shell(self):
        script = Path(__file__).with_name('ssh-entry.sh')
        for value in ('stage-preflight extra', 'stage-preflight; id', 'stage-notify '+SHA+' recipient',
                      'stage-notify ../../etc/passwd', 'stage-notify '+SHA+';id'):
            p = subprocess.run(['bash', str(script)], env={**os.environ, 'SSH_ORIGINAL_COMMAND': value}, capture_output=True)
            self.assertEqual(p.returncode, 2)


class SmsTest(unittest.TestCase):
    def test_dedup_and_ambiguous_timeout_never_resends(self):
        for response in ({'status': 'accepted'}, {'status': 'rejected', 'code': 'DENIED'}, TimeoutError()):
            with tempfile.TemporaryDirectory() as d, patch('release_sms.load_config', return_value={}):
                calls = []
                def sender(*args):
                    calls.append(args)
                    if isinstance(response, Exception): raise response
                    return response
                first = notify(SHA, state=Path(d), sender=sender)
                again = notify(SHA, state=Path(d), sender=sender)
                self.assertEqual(len(calls), 1)
                self.assertEqual(again['status'], 'already_attempted')
                self.assertEqual(again['previousStatus'], first['status'])
                self.assertEqual(json.loads((Path(d)/(SHA+'.json')).read_text())['status'], first['status'])

    def test_pending_record_survives_interruption_and_blocks_replay(self):
        with tempfile.TemporaryDirectory() as d, patch('release_sms.load_config', return_value={}):
            def crash(*_): raise KeyboardInterrupt()
            with self.assertRaises(KeyboardInterrupt):
                notify(SHA, state=Path(d), sender=crash)
            self.assertEqual(notify(SHA, state=Path(d), sender=crash)['previousStatus'], 'pending')

    def test_unverified_or_unconfigured_never_sends(self):
        with tempfile.TemporaryDirectory() as d:
            def forbidden(*_): raise AssertionError('must not send')
            self.assertEqual(notify(SHA, state=Path(d), sender=forbidden, check=lambda _: False)['status'], 'blocked')
            self.assertEqual(notify(SHA, state=Path(d), config_path=Path(d)/'missing', sender=forbidden)['status'], 'not_configured')
            self.assertFalse((Path(d)/(SHA+'.json')).exists())

    def test_client_notification_and_receipt_errors_do_not_fail_verified_release(self):
        from release_control import main
        with tempfile.TemporaryDirectory() as d:
            proof = Path(d)/'result.json'
            proof.write_text(json.dumps({'stage':'postdeploy','ok':True,'revision':SHA}))
            argv = ['release_control.py','notify',SHA,'--report',str(proof)]
            for fault in ('send', 'receipt', 'summary'):
                with self.subTest(fault=fault), patch('sys.argv',argv), contextlib.redirect_stdout(io.StringIO()), contextlib.ExitStack() as stack:
                    stack.enter_context(patch('release_control.invoke', side_effect=TimeoutError() if fault=='send' else None,
                                              return_value='{"status":"accepted"}'))
                    if fault=='receipt': stack.enter_context(patch.object(Path,'write_text',side_effect=OSError('full')))
                    if fault=='summary': stack.enter_context(patch.dict(os.environ,{'GITHUB_STEP_SUMMARY':str(Path(d)/'missing'/'summary')}))
                    main()  # must not raise or change release result
            self.assertTrue(json.loads(proof.read_text())['ok'])

    def test_signed_request_is_fixed_endpoint_and_content_with_no_redirect_retry(self):
        config = {'phone':'10000000000', 'sign':'Test', 'template':'SMS_1', 'accessKeyId':'test', 'accessKeySecret':'test'}
        request = signed_request(config, SHA, now='2023-10-26T10:22:32Z', nonce='fixed')
        self.assertTrue(request.full_url.startswith('https://dysmsapi.aliyuncs.com/?'))
        self.assertEqual(request.method, 'POST')
        self.assertEqual(request.get_header('X-acs-action'), 'SendSms')
        self.assertIn('ACS3-HMAC-SHA256 Credential=test,', request.get_header('Authorization'))
        self.assertIn('OutId=release-'+SHA, request.full_url)

class InstallationTest(unittest.TestCase):
    def test_validates_before_replacement_and_rolls_back_failed_installation(self):
        import base64
        from install_host_tools import install
        files = {name: (b'#!/bin/bash\ntrue\n' if name.endswith('.sh') else b'value = 1\n') for name in HOST_FILES}
        contract = {**CONTRACT, 'tools': {n:hashlib.sha256(v).hexdigest() for n,v in files.items()}}
        payload = {'requirements':contract,'files':{n:base64.b64encode(v).decode() for n,v in files.items()}}
        with tempfile.TemporaryDirectory() as d:
            root = Path(d); target=root/'tools'; target.mkdir()
            (target/'backup.sh').write_text('original'); (target/'unrelated').write_text('keep')
            bad = copy.deepcopy(payload); bad['files']['backup.sh'] = base64.b64encode(b'wrong').decode()
            with self.assertRaises(ValueError): install(bad,target,root/'bad')
            self.assertEqual((target/'backup.sh').read_text(),'original')
            original = os.replace
            count = 0
            def fail_second(*args):
                nonlocal count
                count += 1
                if count == 2: raise OSError('injected install failure')
                return original(*args)
            with patch('install_host_tools.os.replace',side_effect=fail_second), self.assertRaises(OSError):
                install(payload,target,root/'rollback')
            self.assertEqual((target/'backup.sh').read_text(),'original')
            self.assertFalse((target/'release.py').exists())
            install(payload,target,root/'success')
            self.assertEqual((target/'backup.sh').read_bytes(),files['backup.sh'])
            self.assertEqual((target/'unrelated').read_text(),'keep')


class PackagedConfigurationTest(unittest.TestCase):
    def test_audited_configs_match_and_override_or_changed_config_blocks(self):
        import zipfile
        resources = Path(__file__).resolve().parents[2]/'deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources'
        with tempfile.TemporaryDirectory() as d:
            jar = Path(d)/'backend.jar'
            for altered in (None, 'changed', 'override'):
                with zipfile.ZipFile(jar, 'w') as archive:
                    for name in APP_CONFIG_HASHES:
                        data = (resources/name).read_bytes()
                        if altered == 'changed' and name == 'application.yml': data += b'\n# changed\n'
                        archive.writestr('BOOT-INF/classes/'+name, data)
                    if altered == 'override':
                        archive.writestr('BOOT-INF/classes/application.properties', 'app.development.storage-dir=/elsewhere')
                self.assertEqual(packaged_storage_sources(jar), altered is None)


if __name__ == '__main__':
    unittest.main()
