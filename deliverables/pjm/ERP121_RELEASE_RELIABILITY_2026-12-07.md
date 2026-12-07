# 任务交接：ERP-121 发布预检、结果校验与短信通知

- 项目：九更亚马逊 ERP
- Owner：PJM；当前实施写入者：Codex，正式交接消息后释放给 PJM
- 版本 / 状态：v1.0 / In Review
- 更新时间：2026-12-07 20:35，Asia/Shanghai
- 审批：主机方案及混合迁移修正已获 PJM 只读复核；最终提交发布由 PJM 独立验收

## 授权与目标

用户授权实施自动预检及发布结果校验，测试后交 PJM 合入 main 并部署，并配置发布成功短信。用户已明确短信接收者、确认最小权限角色及完成账号安全验证。真实号码、签名/模板标识、云账号/实例标识和临时凭据均不入库。

## 精确工作区状态

- 权威共享仓库：`jiugeng-amazon-erp`；分支 `feature/ERP-121-release-preflight-notification`。
- 基线完整 SHA：`f5fcb59ed9276b25cfa4758d6955671c77a43f0b`。
- 实施提交：**未提交**。用户已授权发布，PJM 按保护分支流程提交/合并。
- 本次仅发布基础设施、测试和文档；不改应用代码、数据库、业务配置、Caddy 或本地服务。
- 所有当前改动属于 ERP-121；正式交接前重新检查状态。下一写入者必须重查所有权。

## 已完成与决策

- `production.yml`：构建前只读检查；实际部署后主机、两公网入口 SHA 联合校验，再调用短信。
- `retry-deployment.yml`：保留原包来源/测试证明，复用预检及结果校验；同 SHA 跳过激活，激活回执不明确时先查真实结果，不盲目重放。
- `release-preflight.yml` / `candidate_contract.py`：可信 main 读取候选 Git 对象生成要求，不执行候选代码；PJM 合并前必须保留候选完整 SHA 的通过回执。首次引入工作流前用审定本地 CLI 完成同等只读检查。
- `deploy_contract.py` / `host_checks.py`：9 项工具 SHA、root 权限、锁、服务/版本、空间、备份完整性/时效、有效存储配置及迁移集合。支持 SQL 与 Java Flyway；发布后要求全部目标成功应用。
- `receive.sh` / `ssh-entry.sh`：仅增加固定 `stage-preflight` / `stage-notify SHA`；停服前锁内复查。保留原受限 SSH / sudo 边界。
- `release.py` / `upload_release.py` / `release_control.py`：测试包携带要求；预检/最终结果/SMS 分离回执，保留30天。
- `release_sms.py`：IMDSv2 临时凭据、最小权限、固定官方发送端点、按 SHA 先落 pending 后发送；不自动重发不确定结果；短信失败不改变已核实的发布结果。
- `install_host_tools.py`：管理员审定哈希安装，锁内备份、语法验证、原子替换和失败恢复；不进入强制 SSH 白名单。
- 细节与运维步骤见[生产说明](../../infra/production/README.md#erp-121-preflight-verification-and-notification)。

## 主机与云配置现场证据

2026-12-07 20:27:59 CST 首次安装备份 `/srv/jiugeng/recovery/erp121-tools-20261207T122759Z`。实际预检抓到 Java 迁移未被初版识别；未改变数据库或跳过检查。经 PJM 复核修正，20:32:46–48 再次安装，备份 `/srv/jiugeng/recovery/erp121-tools-20261207T123246Z`。两次均确认没有活动部署/暂存进程，原审定 installer 获取全局锁；root 工具安装/摘要验证成功，未重启业务服务。

实际受限 SSH `stage-preflight` 和 `release_control.py preflight` 通过：11项检查 true、9个工具 SHA 与工作树一致，101 SQL＋13 Java＝114 项迁移与源码完整匹配；current 仍为 `1fb378ccf4d7deecb7111f09420d407931e5bb86`，backend/frontend、health、services均通过。该版本是原线上应用，**不是 ERP-121 已部署证明**。

专用 ECS 短信角色已绑定，只授予 `dysms:SendSms` 且限制当前主机 SourceIp；安全验证由用户完成。受保护配置已发送到 `/etc/jiugeng/release-sms.json`，root:root 0600，配置校验和 IMDSv2 临时凭据读取成功；未读取/输出凭据值，**未发送短信**。GitHub production 环境的 `PRODUCTION_PUBLIC_URLS` 已配置两个实际入口，SSH secret 未改。

## 验证与发布

在仓库根目录，2026-12-07 20:34–35：

```bash
python3 -m unittest discover -s scripts/production -p 'test_*.py'
actionlint .github/workflows/production.yml .github/workflows/retry-deployment.yml .github/workflows/release-preflight.yml
shellcheck scripts/production/check-host.sh scripts/production/receive.sh scripts/production/ssh-entry.sh
for script in scripts/production/*.sh; do bash -n "$script" || exit; done
git diff --check
```

36 项测试通过（0.538s）；actionlint、shellcheck、全部 shell 语法和 diff 检查通过。测试覆盖漂移/锁/缺失备份/配置覆盖、混合迁移、同 SHA 不激活、双公网错版本、短信一次尝试/不确定状态/异常隔离、安装失败回退。测试输出的 Transfer interrupted 为模拟，不是本次真实断网。

只读现场命令（身份/主机环境来自受保护配置）：

```bash
python3 scripts/production/release_control.py preflight f5fcb59ed9276b25cfa4758d6955671c77a43f0b --report .local/erp121/preflight-final.json
```

结果 `ok:true, issues:[]`。此处 SHA 是未提交工作树基线标签，要求取自当前工作树，不可冒称最终提交验证；PJM 提交后必须用完整候选 SHA 重跑并保留回执。`.local/erp121/` 是忽略目录，私有配置不可归档；本节保存不含秘密的结果摘要。

应用代码未变化，未在本地重复 Java/Vue 全量门禁；Production 仍强制后端 clean verify、前端 quality/Playwright、导入契约、秘密扫描及发布工具测试。实现/定向验证已完成；提交、合并、新版本部署、短信发送/送达：**待 PJM 执行与核实**。

## 下一步及限制

1. PJM 复核最终 diff，提交本分支，重跑精确 SHA 只读预检，受保护 PR 合入 main。
2. 验证真实 Production deploy 步骤、主机及双公网 SHA、result.json 与 SMS 回执；失败按具体检查修复，禁止跳过预检或重复激活。
3. 新版本实际校验成功才发送一次短信；`accepted` 只是供应商受理，送达需短信控制台回执。未知/拒绝结果不得自动重发。
4. 主机工具或应用配置源变更需要先审查/安装；旧包没有 requirements 时必须经测试重建。36h备份时效需要正常日备份。预合并检查是 PJM 流程要求，未新增 GitHub 必需检查规则。
5. 保留恢复目录与忽略目录现场回执；业务数据/上传文件/已有本地服务保持原状。未来云故障、网络、权限/模板政策等仍可能导致发布或通知失败，不承诺永不失败。

## 交接文件清单

以下全部归属ERP-121，无无关改动：

```text
 M .github/workflows/production.yml
 M .github/workflows/retry-deployment.yml
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/07-operations/DEPLOYMENT_RUNBOOK.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M docs/INDEX.md
 M infra/production/README.md
 M scripts/production/receive.sh
 M scripts/production/release.py
 M scripts/production/ssh-entry.sh
 M scripts/production/upload_release.py
?? .github/workflows/release-preflight.yml
?? deliverables/pjm/ERP121_RELEASE_RELIABILITY_2026-12-07.md
?? scripts/production/candidate_contract.py
?? scripts/production/check-host.sh
?? scripts/production/deploy_contract.py
?? scripts/production/host_checks.py
?? scripts/production/install_host_tools.py
?? scripts/production/release_control.py
?? scripts/production/release_sms.py
?? scripts/production/test_release_checks.py
```
