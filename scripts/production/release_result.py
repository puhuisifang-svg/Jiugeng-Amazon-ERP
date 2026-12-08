"""Read a completed workflow and publish an evidence-based, non-secret receipt.

Runs independently of deployment, including when the source run was cancelled.
No SSH, activation, notification sending, or execution of downloaded artifacts.
"""
from datetime import datetime
import io
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

WORKFLOWS = {'.github/workflows/production.yml', '.github/workflows/retry-deployment.yml'}
DEPLOY_STEPS = {'Deploy through restricted SSH command', 'Resume transfer and activate verified release'}
RECEIPTS = {'result.json', 'result.json.sms.json', 'upload.json', 'target.json'}


def seconds(start, end):
    if not start or not end:
        return None
    return max(0, int((datetime.fromisoformat(end.replace('Z', '+00:00')) -
                       datetime.fromisoformat(start.replace('Z', '+00:00'))).total_seconds()))


def read_receipts(data):
    if len(data) > 2 * 1024**2:
        raise ValueError('Oversized receipt archive')
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        names = archive.namelist()
        result = {}
        for name in RECEIPTS:
            if names.count(name) > 1:
                raise ValueError('Duplicate receipt')
            if name in names:
                if archive.getinfo(name).file_size > 1024**2:
                    raise ValueError('Oversized receipt')
                result[name] = json.loads(archive.read(name))
                if not isinstance(result[name], dict):
                    raise ValueError('Invalid receipt object')
        return result


def summarize(run, jobs, receipts, *, jobs_available=True):
    proof = receipts.get('result.json', {})
    upload = receipts.get('upload.json', {})
    if run['path'] == '.github/workflows/production.yml':
        revision = run['head_sha']
    else:
        # Recovery may deploy an older tested application, not workflow head_sha.
        revision = receipts.get('target.json', {}).get('revision')
    if not isinstance(revision, str) or not re.fullmatch('[0-9a-f]{40}', revision):
        revision = None
    public = proof.get('public', [])
    public_ok = (isinstance(public, list) and len(public) == 2 and
                 {item.get('entry') for item in public if isinstance(item, dict)} == {1, 2} and
                 all(isinstance(item, dict) and item.get('ok') is True for item in public))
    host = proof.get('host', {})
    verified = bool(revision and proof.get('revision') == revision and
                    proof.get('stage') == 'postdeploy' and proof.get('ok') is True and
                    isinstance(host, dict) and host.get('revision') == revision and public_ok)
    deploy_steps = [step for job in jobs for step in job.get('steps', [])
                    if step.get('name') in DEPLOY_STEPS]
    deployed_step_ran = any(step.get('conclusion') != 'skipped' and
                           (step.get('conclusion') is not None or step.get('started_at') or
                            step.get('status') == 'in_progress') for step in deploy_steps)
    verified = verified and deployed_step_ran
    same_upload = upload.get('revision') == revision
    if verified:
        deployment = 'verified_existing' if same_upload and upload.get('alreadyActive') else 'verified'
    elif jobs_available and not deployed_step_ran:
        deployment = 'not_started'
    else:
        deployment = 'unverified'  # Never infer rollback/failure of live site from CI failure.
    sms = receipts.get('result.json.sms.json', {}) if verified else {}
    provider_states = proof.get('providers', {})
    if not isinstance(provider_states, dict):
        provider_states = {}
    return dict(schema=1, revision=revision, runId=run['id'], attempt=run['run_attempt'],
                workflow=run['name'], workflowConclusion=run['conclusion'],
                deployment=deployment, publicVerified=public_ok and verified,
                providers={name: state for name, state in provider_states.items()
                           if verified and name in ('kuaidi100', 'apify')
                           and state in ('configured', 'pending_activation', 'blocked')},
                sms=sms.get('status', 'unverified'), smsPreviousStatus=sms.get('previousStatus'),
                elapsedSeconds=seconds(run.get('run_started_at'), run.get('updated_at')),
                runUrl=run['html_url'],
                upload={key: upload[key] for key in ('chunks', 'statusQueries', 'retries',
                        'transferSeconds', 'elapsedSeconds', 'activationAttempted', 'activationAcknowledged')
                        if same_upload and key in upload},
                jobs=[{'name': job['name'], 'conclusion': job.get('conclusion'),
                       'seconds': seconds(job.get('started_at'), job.get('completed_at')),
                       'failedSteps': [s['name'] for s in job.get('steps', [])
                                       if s.get('conclusion') in ('failure', 'timed_out', 'cancelled')]}
                      for job in jobs])


def markdown(report):
    labels = {'verified': '上线版本已核验', 'verified_existing': '目标版本已在线，本次未重复激活',
              'not_started': '未进入部署步骤', 'unverified': '部署结果未核验，不能宣称上线成功或自动重发'}
    text = ['# 发布最终回执', '', f"目标 SHA：`{report['revision'] or '未取得'}`",
            f"流程结果：`{report['workflowConclusion']}`",
            f"实际部署：{labels[report['deployment']]}",
            f"双入口版本：{'均匹配' if report['publicVerified'] else '未完成联合核验'}",
            f"短信状态：`{report['sms']}`（accepted 仅表示服务商受理，不代表手机送达）",
            f"流程耗时：{report['elapsedSeconds']} 秒（包含运行器排队/审批等待，不等于停机时间）",
            f"[原始发布记录]({report['runUrl']})", '', '| 环节 | 结果 | 秒 | 异常步骤 |', '| --- | --- | --- | --- |']
    text += [f"| {j['name']} | {j['conclusion']} | {j['seconds']} | {'、'.join(j['failedSteps']) or '—'} |"
             for j in report['jobs']]
    if report['upload']:
        text += ['', '上传统计：`' + json.dumps(report['upload'], ensure_ascii=False) + '`']
    for name, state in report.get('providers', {}).items():
        label = {'configured': '配置已校验，真实接口业务验收另记',
                 'pending_activation': '配置齐全但尚未启用，需完成迁移及预算切换',
                 'blocked': '配置检查未通过'}[state]
        text += ['', f'供应商 {name}：{label}。']
    if report.get('smsPreviousStatus'):
        text += ['', f"短信上次状态：`{report['smsPreviousStatus']}`（本次遵循去重记录）"]
    if report.get('receiptIssue'):
        text += ['', '部分回执无法读取；缺失结果按未核验处理。']
    text += ['', 'PJM 须向用户补发最终结论；远程等待不占用本地开发写槽。', '']
    return '\n'.join(text)


def api(path):
    return subprocess.check_output(['gh', 'api', path], timeout=60)


def pages(path, key):
    data = subprocess.check_output(['gh', 'api', '--paginate', '--slurp', path], timeout=60)
    return [item for page in json.loads(data) for item in page[key]]


def main():
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    run = event['workflow_run']
    repository = os.environ['GITHUB_REPOSITORY']
    if (run.get('path') not in WORKFLOWS or run.get('head_branch') != 'main' or
            run.get('event') not in ('push', 'workflow_dispatch') or
            run.get('repository', {}).get('full_name') != repository or run.get('status') != 'completed'):
        raise ValueError('Untrusted or incomplete source run')
    prefix = f"repos/{repository}/actions/runs/{int(run['id'])}"
    jobs, jobs_available, receipts, issues = [], True, {}, []
    try:
        jobs = pages(prefix + f"/attempts/{int(run['run_attempt'])}/jobs?per_page=100", 'jobs')
    except (ValueError, OSError, subprocess.SubprocessError):
        jobs_available = False
        issues.append('JOBS_UNAVAILABLE')
    try:
        artifacts = pages(prefix + '/artifacts?per_page=100', 'artifacts')
        expected = f"release-checks-{run['id']}-{run['run_attempt']}"
        matches = [a for a in artifacts if a['name'] == expected and not a.get('expired')]
        if len(matches) != 1:
            raise ValueError('Missing or ambiguous release receipts')
        receipts = read_receipts(api(f"repos/{repository}/actions/artifacts/{int(matches[0]['id'])}/zip"))
    except (ValueError, OSError, subprocess.SubprocessError, zipfile.BadZipFile):
        issues.append('RECEIPTS_UNAVAILABLE')
    report = summarize(run, jobs, receipts, jobs_available=jobs_available)
    if issues:
        report['receiptIssue'] = ','.join(issues)
    root = Path('release-result'); root.mkdir(exist_ok=True)
    (root / 'result.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n')
    rendered = markdown(report)
    (root / 'result.md').write_text(rendered)
    with open(os.environ['GITHUB_STEP_SUMMARY'], 'a') as out:
        out.write(rendered)
    print(f"Release result: {report['deployment']}; workflow: {report['workflowConclusion']}")


if __name__ == '__main__':
    main()
