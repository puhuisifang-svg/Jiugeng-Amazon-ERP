import copy
import json
from pathlib import Path
import re
import tempfile
import unittest
from unittest.mock import patch

from candidate_contract import read_contract
from deploy_contract import assess, requirements, validate_contract, HOST_FILES
from provider_config import (CONFIG_PATH, FIELDS, NAMES, assess_config, collect_config,
                             field_status, snapshot, validate_policy)
from release_control import preflight, write_report
from test_release_checks import CONTRACT, healthy

POLICY = {'schema': 1, 'providers': {'kuaidi100': 'required', 'apify': 'staged', 'amazon_public': 'enabled'}}
VALUES = {
    'ERP_COLLECTION_AMAZON_ENABLED': 'true',
    'ERP_LOGISTICS_KUAIDI100_CUSTOMER': 'test-customer-ONLY',
    'ERP_LOGISTICS_KUAIDI100_KEY': 'test-key-ONLY',
    'ERP_COLLECTION_APIFY_TOKEN': 'test-token-ONLY',
    'ERP_COLLECTION_APIFY_ENABLED': 'false',
    'ERP_COLLECTION_APIFY_DAILY_LIMIT_USD': '1',
    'ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD': '0.03',
    'ERP_COLLECTION_APIFY_STORE_LIMIT_USD': '0.50',
    'ERP_COLLECTION_APIFY_STORE_PAGES': '3',
}
V2 = {**CONTRACT, 'schema': 2, 'providerConfig': POLICY}


def ready(env=None, runtime=None):
    env = VALUES if env is None else env
    runtime = env if runtime is None else runtime
    return {'schema': 1, 'fileSafe': True, 'sourcesSafe': True,
            'configured': snapshot(env), 'runtime': snapshot(runtime),
            'runtimeMatches': {k: k in env and env[k] == runtime.get(k) for k in NAMES}}


class ProviderConfigTest(unittest.TestCase):
    def test_missing_credentials_block_even_when_apify_is_staged(self):
        for name in NAMES:
            env = {k: v for k, v in VALUES.items() if k != name}
            issues, _ = assess_config(ready(env), POLICY)
            self.assertTrue(any('CONFIG_MISSING: ' + name in i for i in issues))
        report = {**healthy(), 'providerConfig': ready({})}
        self.assertFalse(preflight(V2, lambda _: json.dumps(report))['ok'])

    def test_staged_disabled_is_explicit_and_enabled_policy_is_enforced(self):
        issues, states = assess_config(ready(), POLICY)
        self.assertEqual(issues, [])
        self.assertEqual(states['apify'], 'pending_activation')
        required = copy.deepcopy(POLICY); required['providers']['apify'] = 'enabled'
        self.assertTrue(assess_config(ready(), required)[0])
        enabled = {**VALUES, 'ERP_COLLECTION_APIFY_ENABLED': 'true'}
        self.assertEqual(assess_config(ready(enabled), required)[0], [])
        required['providers']['apify'] = 'disabled'
        self.assertTrue(assess_config(ready(enabled), required)[0])

    def test_invalid_limits_and_boolean_do_not_silently_use_application_defaults(self):
        for key, rule in FIELDS['apify'].items():
            if rule[0] in ('decimal', 'integer'):
                for value in ('0', '-1', 'NaN', 'Infinity', '1e9', '999', 'garbage'):
                    self.assertEqual(field_status(value, rule), 'invalid', (key, value))
        self.assertEqual(field_status('1.2', ('integer', '3')), 'invalid')
        self.assertEqual(field_status('TRUE', ('boolean', None)), 'invalid')
        self.assertEqual(field_status('changeme', ('secret', None)), 'invalid')
        self.assertEqual(field_status('0.01', ('decimal', '0.03')), 'valid')

    def test_authorized_daily_three_dollar_ceiling_preserves_per_run_cap(self):
        daily = FIELDS['apify']['ERP_COLLECTION_APIFY_DAILY_LIMIT_USD']
        self.assertEqual(field_status('3', daily), 'valid')
        self.assertEqual(field_status('3.001', daily), 'invalid')
        self.assertEqual(assess_config(ready({**VALUES, 'ERP_COLLECTION_APIFY_DAILY_LIMIT_USD': '3'}), POLICY)[0], [])
        self.assertEqual(field_status('0.031', FIELDS['apify']['ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD']), 'invalid')

    def test_public_source_must_be_enabled_and_loaded_but_old_policy_can_roll_back(self):
        disabled = {**VALUES, 'ERP_COLLECTION_AMAZON_ENABLED': 'false'}
        self.assertTrue(any('CONFIG_ACTIVATION: amazon_public' in issue for issue in assess_config(ready(disabled), POLICY)[0]))
        self.assertTrue(any('CONFIG_NOT_LOADED: ERP_COLLECTION_AMAZON_ENABLED' in issue for issue in assess_config(ready(VALUES, disabled), POLICY, after=True)[0]))
        legacy = {'schema': 1, 'providers': {'kuaidi100': 'required', 'apify': 'staged'}}
        self.assertEqual(assess_config(ready(disabled), legacy)[0], [])

    def test_postdeploy_requires_loaded_values_including_secret_rotations(self):
        for key in NAMES:
            runtime = {**VALUES, key: 'other-valid-secret' if 'TOKEN' in key or key.endswith('KEY') else '0'}
            report = {**healthy(), 'providerConfig': ready(VALUES, runtime)}
            # File is correct before activation; old process may not have new config yet.
            self.assertEqual(assess(report, V2), [])
            issues = assess(report, V2, revision=report['revision'], after=True)
            self.assertTrue(any('CONFIG_NOT_LOADED: ' + key in i for i in issues), key)

    def test_old_or_incomplete_host_report_cannot_claim_new_contract_passed(self):
        self.assertTrue(any('CONFIG_PROTOCOL' in s for s in assess(healthy(), V2)))
        for report in ({}, {'schema': 1}, {**ready(), 'fileSafe': False}, {**ready(), 'sourcesSafe': False}):
            self.assertTrue(assess_config(report, POLICY)[0])
        for policy in (None, {}, {**POLICY, 'token': 'secret'},
                       {'schema': 1, 'providers': {'apify': 'optional'}},
                       {'schema': 1, 'providers': {'apify': 'staged', 'kuaidi100': 'optional'}}):
            with self.assertRaises(ValueError): validate_policy(policy)
        with self.assertRaises(ValueError): validate_contract({**V2, 'providerConfig': {}})

    def test_environment_reader_is_private_read_only_and_never_executes(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'env'
            content = '\n'.join(k + '="' + v + '"' for k, v in VALUES.items()) + '\n'
            path.write_text(content); path.chmod(0o600)
            original = Path.lstat
            def root_stat(p, *args, **kwargs):
                st = original(p, *args, **kwargs)
                from types import SimpleNamespace
                return SimpleNamespace(st_mode=st.st_mode, st_uid=0, st_size=st.st_size)
            with patch.object(Path, 'lstat', root_stat):
                result = collect_config(path, VALUES)
                self.assertEqual(assess_config(result, POLICY, after=True)[0], [])
                self.assertEqual(path.read_text(), content)
                for extra in ('ERP_COLLECTION_APIFY_ENABLED=true\n',
                              'ERP_COLLECTION_APIFY_TOKEN=$(touch marker)\n'):
                    path.write_text(content + extra)
                    self.assertTrue(assess_config(collect_config(path, VALUES), POLICY)[0])
                    self.assertFalse((Path(d)/'marker').exists())
                for extra in ('SPRING_CONFIG_IMPORT=x\n', 'JAVA_TOOL_OPTIONS=x\n',
                              'ERP_COLLECTION_APIFY_TOKNE=x\n'):
                    path.write_text(content + extra)
                    self.assertFalse(collect_config(path, VALUES)['sourcesSafe'])
                path.write_text(content); path.chmod(0o644)
                self.assertFalse(collect_config(path, VALUES)['fileSafe'])
                path.chmod(0o600)
                link = Path(d)/'link'; link.symlink_to(path)
                self.assertFalse(collect_config(link, VALUES)['fileSafe'])
            self.assertFalse(collect_config(Path(d)/'missing', VALUES)['fileSafe'])

    def test_reports_and_summary_never_include_credential_values_or_hashes(self):
        import hashlib
        report = {**healthy(), 'providerConfig': ready()}
        receipt = preflight(V2, lambda _: json.dumps(report))
        with tempfile.TemporaryDirectory() as d, patch.dict('os.environ', {'GITHUB_STEP_SUMMARY': str(Path(d)/'summary')}):
            import contextlib, io
            out = io.StringIO()
            with contextlib.redirect_stdout(out): write_report(Path(d)/'report', receipt)
            rendered = (Path(d)/'report').read_text() + (Path(d)/'summary').read_text() + out.getvalue()
            self.assertIn('pending_activation', rendered)
            for key, value in VALUES.items():
                if next(fields[key] for fields in FIELDS.values() if key in fields)[0] == 'secret':
                    self.assertNotIn(value, rendered)
                    self.assertNotIn(hashlib.sha256(value.encode()).hexdigest(), rendered)

    def test_policy_tracks_current_application_properties_and_packaged_requirements(self):
        repo = Path(__file__).resolve().parents[2]
        self.assertEqual(requirements(repo)['providerConfig'], {**POLICY, 'providers': {**POLICY['providers'], 'apify': 'enabled'}})
        java = repo/'deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java'
        properties = set()
        for path in java.rglob('*.java'):
            properties.update(re.findall(r'\$\{(erp\.(?:collection\.(?:apify|amazon)|logistics\.kuaidi100)\.[a-z.-]+):', path.read_text()))
        names = {p.upper().replace('.', '_').replace('-', '_') for p in properties}
        self.assertEqual(names, NAMES, 'New provider property must be added to host validation and release policy')

    def test_candidate_policy_is_read_as_git_data_never_executed(self):
        calls = []
        def git(args, **_):
            calls.append(args)
            if args[1] == 'for-each-ref': return b'refs/remotes/origin/candidate\n'
            if args[1] == 'ls-tree':
                return b'deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V1__init.sql\n'
            if args[-1].endswith(':' + CONFIG_PATH): return json.dumps(POLICY).encode()
            return b'raise RuntimeError("candidate must never execute")'
        with patch('candidate_contract.subprocess.check_output', side_effect=git):
            contract = read_contract('a'*40)
        self.assertEqual(contract['providerConfig'], POLICY)
        self.assertEqual(contract['schema'], 2)
        self.assertTrue(all(c[0] == 'git' for c in calls))
        self.assertEqual(set(contract['tools']), set(HOST_FILES))


if __name__ == '__main__':
    unittest.main()
