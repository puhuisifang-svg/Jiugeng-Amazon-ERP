# ERP-123 发布效率与最终结果闭环（本地实施记录）

日期：2026-12-07。状态：本地实现，未提交、未合并、未部署；不代表线上性能验收。

## 范围、基线与协调

用户授权优化上传、Production 依赖缓存/独立检查并行，以及 PJM 发布结束汇报。本轮没有发布授权。PJM 通过 `agent:jiugeng_pjm:main` 明确分配 ERP-123，并入 ERP-122 同轮，由 Codex 独占写槽；PJM 不并行编辑、测试或重启。分支仍为 `feature/ERP-122-shipment-supplier-ui`，HEAD/base 为 `2871502fea906b59d71ba9cee87737d9aaa142bc`。保留此前 ERP-122 的 11 个未提交文件，不切分支、不覆盖其实现和证据。

既有调查显示约 83 MB / 80 块的成功发布，正常路径每块查询与上传分别建 SSH 连接，是本次优化对象。无实际重试/锁冲突证据，不把模拟失败测试当作线上故障。新方案仍在 GitHub 构建，不在业务服务器构建，不进行发布包内容瘦身。

## 实施内容

| 文件 | 改动 |
| --- | --- |
| `scripts/production/release_control.py` | 私有 0700 临时目录内 SSH ControlMaster/ControlPersist；单次上传复用连接并在退出时关闭；严格主机校验和受限命令保持 |
| `scripts/production/upload_release.py` | 正常仅首次查偏移，按校验通过的块 ACK 前进；断线后重查，保留 5 次连续失败上限、整包校验及激活不可自动重放；输出上传指标 |
| `.github/workflows/production.yml` | 预检后，后端/前端/其他检查分三个运行器并行；Maven/pnpm 依赖缓存；全部原门禁仍需通过；最后组装、留存完整包、上传和线上校验 |
| `scripts/production/build_parts.py` | 并行产物必须同完整 SHA、同 run、同 attempt，逐文件哈希、额外文件/符号链接拒绝，两部分均通过才写入打包路径 |
| `.github/workflows/retry-deployment.yml` | 留存精确恢复目标 SHA，避免最终报告误用工作流代码 SHA |
| `.github/workflows/release-result.yml` / `scripts/production/release_result.py` | 成功、失败、取消均由独立工作流生成最终回执；只读作业和受限 JSON，无生产凭据、无部署/发短信权限；缺证据按未核验 |
| `scripts/production/test_staged_upload.py` / `test_release_efficiency.py` | 续传/丢 ACK/拒绝错误 ACK、连接清理、产物绑定与污染、取消/证据缺失/恢复 SHA/作业 API 失败回执覆盖 |
| `infra/production/README.md` | 最终结果模板要求、恢复规则及远程等待释放本地写槽流程 |

9 个主机工具均保持 HEAD 内容，不需管理员安装工具或修改服务器。预检、部署串行锁、停写备份、完整校验、健康/双入口版本验证和短信去重未取消。应用及本地持久服务未因 ERP-123 重启，数据库、附件、生产环境未修改。

## 定向验证

在仓库根目录执行：

- `python3 -m unittest discover -s scripts/production -p 'test_*.py'`：52 项通过。测试输出中的 `Transfer interrupted` 为主动注入的传输故障；未连接生产服务器。
- `actionlint .github/workflows/production.yml .github/workflows/retry-deployment.yml .github/workflows/release-result.yml`：通过（含可用 shellcheck 的内嵌 shell 检查）。
- `for script in scripts/production/*.sh; do bash -n "$script" || exit; done`：通过。
- Python 逐个比较 `deploy_contract.HOST_FILES` 当前内容与 `git show HEAD:scripts/production/<name>`：9/9 一致。
- `git diff --check`：通过；新增/更新文档链接和路径检查通过。

最终工作区仅 ERP-122 原有范围与本次 ERP-123 累计修改，全部未提交，无其他任务改动。当前不是用户要求正式交接的节点；ERP-122 完整 `pnpm quality` / `./mvnw clean verify` 和 UI 验收仍待该节点统一执行。本次发布脚本关键行为的定向验证已完成。

## PJM 收尾约定

PJM 已接受每次成功/失败/取消都补最终结果：完整应用 SHA、实际 deploy 结论、HTTPS/IP 两入口版本、短信状态、耗时和原始 run 链接；证据不足必须写未核验。独立回执提供证据，不会自动向 Codex 聊天发消息。GitHub 故障导致回执工作流自身失败时，PJM 仍需补人工结论。

远程发布观察不占本地写槽；提交并启动远程流程后，无本地动作时明确交还写槽。归档再向当前写者协调。不得因工作区干净自行认领；也不能在另一写者工作中归档或切分支。

## 待验证与限制

1. 未执行远端 CI、真实 SSH 吞吐基准或生产部署。首次授权发布需记录缓存命中、各检查时长、组装传输开销、上传重查/重试次数、总耗时及双入口 SHA，才能量化提速。不能保证网络或平台故障不再发生。
2. 并行 job 需要 GitHub 并发配额，并新增内部组件 artifact 上传/下载；首次缓存未命中仍需下载依赖。缓存不替代测试，也不缓存应用成品。
3. 本次只复用同一 Production run/attempt 已测试组件；PR/main CI/Production 跨工作流构建包复用暂缓，既有完整检查没有删除。
4. 已留存完整包的失败发布走 `Retry tested deployment`；没有完整包时重新运行全部 jobs。只重跑失败 job 会因 attempt 不一致被拒绝；同一 run 已有最终包时不覆盖旧 artifact。
5. 短信 accepted 仅表示受理；独立报告不重发短信。部署步骤失败但线上已核验成功时，分别呈现两种状态，避免误重放激活。

操作入口与详细说明见[生产流程](../../infra/production/README.md#erp-123-upload-efficiency-and-final-receipts)。
