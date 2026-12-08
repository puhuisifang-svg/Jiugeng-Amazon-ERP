import copy
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

from build_parts import BACKEND, capture, assemble
from release_control import shared_connection
from release_result import summarize, read_receipts, markdown, main

SHA = 'a' * 40


class ConnectionTest(unittest.TestCase):
    def test_reuses_private_socket_and_preserves_host_verification(self):
        env = {'DEPLOY_HOST':'host.invalid', 'DEPLOY_KEY_FILE':'/private/key',
               'DEPLOY_KNOWN_HOSTS_FILE':'/private/known_hosts'}
        seen = []
        def run(command, **kwargs):
            seen.append((command, kwargs))
            control = Path(next(x for x in command if x.startswith('ControlPath=')).split('=',1)[1])
            self.assertEqual(control.parent.stat().st_mode & 0o777, 0o700)
            control.touch()
            return subprocess.CompletedProcess(command, 0, b'ok', b'')
        with patch.dict(os.environ, env), patch('release_control.subprocess.run', side_effect=run):
            with shared_connection() as call:
                self.assertEqual(call(['stage-current']), 'ok')
                self.assertEqual(call(['stage-status', SHA], b'data'), 'ok')
                self.assertEqual(call(['stage-activate', SHA], activation=True), 'ok')
        paths = [next(x for x in c if x.startswith('ControlPath=')) for c, _ in seen]
        self.assertEqual(len(set(paths)), 1)
        self.assertFalse(Path(paths[0].split('=',1)[1]).parent.exists())
        for command, _ in seen:
            self.assertIn('StrictHostKeyChecking=yes', command)
            self.assertIn('IdentitiesOnly=yes', command)
            self.assertIn('ControlPersist=60', command)
        self.assertEqual([kw['timeout'] for _, kw in seen], [300,300,900,10])
        self.assertIn('-O', seen[-1][0])
        self.assertIn('exit', seen[-1][0])

    def test_failed_cleanup_does_not_mask_failed_transfer(self):
        env = {'DEPLOY_HOST':'host.invalid', 'DEPLOY_KEY_FILE':'/private/key',
               'DEPLOY_KNOWN_HOSTS_FILE':'/private/known_hosts'}
        def run(command, **kwargs):
            Path(next(x for x in command if x.startswith('ControlPath=')).split('=',1)[1]).touch()
            if '-O' in command:
                raise subprocess.TimeoutExpired('ssh', 10)
            return subprocess.CompletedProcess(command, 255, b'', b'private diagnostic')
        with patch.dict(os.environ, env), patch('release_control.subprocess.run', side_effect=run):
            with self.assertRaises(subprocess.CalledProcessError) as error:
                with shared_connection() as call:
                    call(['stage-current'])
            self.assertNotIn('private', str(error.exception))


class BuildPartsTest(unittest.TestCase):
    def setUp(self):
        self.work = tempfile.TemporaryDirectory(); self.addCleanup(self.work.cleanup)
        self.root = Path(self.work.name); self.repo = self.root / 'repo'
        self.parts = self.root / 'parts'
        jar = self.repo / BACKEND; jar.parent.mkdir(parents=True); jar.write_bytes(b'tested jar')
        front = self.repo / 'frontend/dist'; front.mkdir(parents=True)
        (front / 'index.html').write_text('<html>tested frontend</html>')
        self.env = patch.dict(os.environ, {'GITHUB_RUN_ID':'123','GITHUB_RUN_ATTEMPT':'1'})
        self.env.start(); self.addCleanup(self.env.stop)
        for part in ('backend','frontend'):
            capture(self.repo, self.parts / part, SHA, part)

    def test_exact_tested_outputs_assemble(self):
        output = self.root / 'assembled'
        assemble(output, self.parts, SHA)
        self.assertEqual((output / BACKEND).read_bytes(), b'tested jar')
        self.assertEqual((output / 'frontend/dist/index.html').read_bytes(),
                         (self.repo / 'frontend/dist/index.html').read_bytes())

    def test_wrong_sha_run_attempt_or_component_rejected_before_copy(self):
        target = self.parts / 'frontend/part.json'; original = json.loads(target.read_text())
        for key, value in (('revision','b'*40), ('buildRun','124'), ('buildAttempt','2'), ('component','backend')):
            with self.subTest(key=key):
                proof = {**original, key:value}; target.write_text(json.dumps(proof))
                with self.assertRaisesRegex(ValueError, 'identity mismatch'):
                    assemble(self.root / 'output', self.parts, SHA)
                self.assertFalse((self.root / 'output').exists())

    def test_corrupt_extra_and_symlinked_files_rejected(self):
        payload = self.parts / 'frontend/payload'
        entry = payload / 'index.html'; original = entry.read_bytes()
        for fault in ('corrupt','extra','symlink'):
            with self.subTest(fault=fault):
                if fault == 'corrupt': entry.write_bytes(b'changed')
                elif fault == 'extra': (payload / 'unexpected.js').touch()
                else:
                    entry.unlink(); entry.symlink_to(self.repo / 'frontend/dist/index.html')
                with self.assertRaises(ValueError): assemble(self.root / 'output', self.parts, SHA)
                if fault == 'corrupt': entry.write_bytes(original)
                elif fault == 'extra': (payload / 'unexpected.js').unlink()
                self.assertFalse((self.root / 'output').exists())


class ReleaseResultTest(unittest.TestCase):
    def setUp(self):
        self.run = dict(id=123, run_attempt=1, name='Production', head_sha=SHA,
                        path='.github/workflows/production.yml', conclusion='success',
                        run_started_at='2026-01-01T00:00:00Z', updated_at='2026-01-01T00:03:00Z',
                        html_url='https://github.com/example/repo/actions/runs/123',
                        head_branch='main', event='push', status='completed',
                        repository={'full_name':'example/repo'})
        self.jobs = [dict(name='release', conclusion='success',
                         steps=[dict(name='Deploy through restricted SSH command', conclusion='success')])]
        self.receipts = {'result.json': dict(stage='postdeploy', ok=True, revision=SHA,
                          host={'revision':SHA}, public=[{'entry':1,'ok':True},{'entry':2,'ok':True}]),
                         'result.json.sms.json':{'status':'accepted'}}

    def test_success_requires_live_receipt_not_just_green_workflow(self):
        r = summarize(self.run, self.jobs, self.receipts)
        self.assertEqual(r['deployment'], 'verified')
        self.assertEqual(r['elapsedSeconds'], 180)
        self.assertEqual(r['sms'], 'accepted')
        self.assertEqual(summarize(self.run, self.jobs, {})['deployment'], 'unverified')

    def test_provider_activation_is_separate_from_successful_deployment(self):
        from release_result import markdown
        self.receipts['result.json']['providers'] = {'apify': 'pending_activation', 'kuaidi100': 'configured',
                                                    'untrusted-provider': 'do not echo'}
        report = summarize(self.run, self.jobs, self.receipts)
        self.assertEqual(report['deployment'], 'verified')
        self.assertEqual(report['providers'], {'apify': 'pending_activation', 'kuaidi100': 'configured'})
        self.assertIn('尚未启用', markdown(report))
        self.receipts['result.json']['ok'] = False
        self.assertEqual(summarize(self.run, self.jobs, self.receipts)['providers'], {})
        self.receipts['result.json']['providers'] = ['invalid']
        self.assertEqual(summarize(self.run, self.jobs, self.receipts)['providers'], {})

    def test_failure_cancel_skip_and_missing_public_evidence(self):
        for conclusion in ('failure', 'cancelled', 'timed_out'):
            self.run['conclusion'] = conclusion
            self.jobs[0]['steps'][0]['conclusion'] = conclusion
            r = summarize(self.run, self.jobs, {})
            self.assertEqual(r['deployment'], 'unverified')
            self.assertEqual(r['workflowConclusion'], conclusion)
        self.jobs[0]['steps'][0]['conclusion'] = 'skipped'
        self.assertEqual(summarize(self.run,self.jobs,self.receipts)['deployment'], 'not_started')
        self.jobs[0]['steps'][0]['conclusion'] = 'success'
        for public in ([], [{'entry':1,'ok':True}], [{'entry':1,'ok':True}]*2,
                       [{'entry':1,'ok':True},{'entry':2,'ok':False}]):
            self.receipts['result.json']['public'] = public
            r = summarize(self.run,self.jobs,self.receipts)
            self.assertEqual(r['deployment'], 'unverified')
            self.assertEqual(r['sms'], 'unverified')
        self.jobs[0]['steps'][0] = dict(name='Deploy through restricted SSH command',
                                      status='in_progress', conclusion=None)
        self.assertEqual(summarize(self.run,self.jobs,{})['deployment'], 'unverified')

    def test_old_sha_or_host_mismatch_is_not_success(self):
        for field in ('revision', 'host'):
            receipts = copy.deepcopy(self.receipts)
            receipts['result.json'][field] = 'b'*40 if field=='revision' else {'revision':'b'*40}
            self.assertEqual(summarize(self.run,self.jobs,receipts)['deployment'], 'unverified')

    def test_recovery_uses_explicit_target_and_same_sha_never_implies_new_activation(self):
        self.run['path'] = '.github/workflows/retry-deployment.yml'
        self.run['head_sha'] = 'b'*40
        self.assertIsNone(summarize(self.run,self.jobs,self.receipts)['revision'])
        self.receipts['target.json'] = {'revision':SHA}
        self.receipts['upload.json'] = {'revision':SHA,'alreadyActive':True}
        self.receipts['result.json.sms.json'] = {'status':'already_attempted', 'previousStatus':'accepted'}
        r = summarize(self.run,self.jobs,self.receipts)
        self.assertEqual(r['deployment'], 'verified_existing')
        self.assertEqual(r['revision'], SHA)
        self.assertEqual(r['smsPreviousStatus'], 'accepted')
        self.assertIn('未重复激活', markdown(r))

    def test_archive_read_is_allowlisted_and_never_extracts_paths(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, 'w') as z:
            z.writestr('../untrusted.py', 'raise RuntimeError()')
            z.writestr('result.json', json.dumps(self.receipts['result.json']))
        self.assertEqual(set(read_receipts(data.getvalue())), {'result.json'})

    def test_invalid_receipt_object_and_host_do_not_claim_success(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, 'w') as z:
            z.writestr('result.json', '[]')
        with self.assertRaisesRegex(ValueError, 'Invalid receipt object'):
            read_receipts(data.getvalue())
        self.receipts['result.json']['host'] = None
        self.assertEqual(summarize(self.run,self.jobs,self.receipts)['deployment'], 'unverified')

    def test_unknown_jobs_never_implies_deployment_not_started(self):
        self.assertEqual(summarize(self.run,[],self.receipts,jobs_available=False)['deployment'],
                         'unverified')
        with tempfile.TemporaryDirectory() as d:
            root = Path(d); event = root / 'event.json'
            event.write_text(json.dumps({'workflow_run':self.run}))
            with patch.dict(os.environ, {'GITHUB_EVENT_PATH':str(event), 'GITHUB_REPOSITORY':'example/repo',
                                          'GITHUB_STEP_SUMMARY':str(root/'summary.md')}), \
                    patch('release_result.pages', side_effect=[subprocess.TimeoutExpired('gh',60), []]):
                previous = Path.cwd()
                try:
                    os.chdir(root); main()
                    report = json.loads((root/'release-result/result.json').read_text())
                    self.assertEqual(report['deployment'], 'unverified')
                    self.assertIn('JOBS_UNAVAILABLE', report['receiptIssue'])
                finally: os.chdir(previous)

    def test_completion_report_still_written_if_receipts_missing(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d); event = root / 'event.json'
            event.write_text(json.dumps({'workflow_run':self.run}))
            with patch.dict(os.environ, {'GITHUB_EVENT_PATH':str(event), 'GITHUB_REPOSITORY':'example/repo',
                                          'GITHUB_STEP_SUMMARY':str(root/'summary.md')}), \
                    patch('release_result.pages', side_effect=[self.jobs, []]):
                previous = Path.cwd()
                try:
                    os.chdir(root); main()
                    report = json.loads((root/'release-result/result.json').read_text())
                    self.assertEqual(report['deployment'], 'unverified')
                    self.assertEqual(report['receiptIssue'], 'RECEIPTS_UNAVAILABLE')
                finally: os.chdir(previous)


if __name__ == '__main__':
    unittest.main()
