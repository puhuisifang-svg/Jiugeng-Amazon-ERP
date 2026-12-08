# ERP-122/123/124/125 累计迭代发布交接

- 项目：九更亚马逊 ERP
- Owner：PJM；本地实施与检查：Codex
- 版本/状态：v1.0 / 本地统一验证完成，待 PJM 复核、提交及发布
- 更新时间：2026-12-07 22:22，Asia/Shanghai
- 审批：待 PJM 独立复核，不代表已合并、已上线或业务验收

## 授权与工作区

用户本轮明确要求“与项目经理交接，把修改内容提交远端main，并部署线上”。PJM 已确认 ERP-122/123/124/125 累计范围，并让 Codex 独占完成门禁/修复/文档后正式交接。PJM 专责提交、受保护 PR/main 合并、CI/CD、部署、双入口版本验证与短信最终回执；Codex 不独立提交发布、不在交接后轮询线上流程。

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`feature/ERP-122-shipment-supplier-ui`
- HEAD/实施基线：`2871502fea906b59d71ba9cee87737d9aaa142bc`
- 实施提交：**全部未提交、未暂存**。PJM 必须先核对本清单和完整差异，再提交并以最终提交 SHA 执行门禁/发布。
- 写槽：本记录写入期间仍由 Codex 持有；正式交接消息发出后释放给 PJM。PJM 提交并进入纯远程等待后应明确释放本地写槽；后续归档须重新协调。其他会话不得凭旧的干净状态自行开始写入。

## 已完成内容

| 任务 | 最终行为 | 主要文件 |
| --- | --- | --- |
| ERP-122 | 供应商/待发货管理按创建时间倒序且同时间稳定排序；首页今日发货绿色按钮保留图标，确认、防连点、原请求重试及成功反馈 | DashboardRepository、SupplierRepository、DashboardView、DashboardShipmentRow、dashboard API 与测试 |
| ERP-123 | 上传复用 SSH 连接，正常只查一次偏移；Production 缓存/独立门禁并行，按同 SHA/run/attempt 核对已测组件后组装；独立最终回执 | workflows、production 发布脚本及测试 |
| ERP-124 | 采购/首页点击运单号查看物流；首页物流列紧随备注，真实运单与采购单关联校验、权限、缓存、超时和错误反馈 | PurchaseTrackingController、Kuaidi100Tracking、PurchaseTrackingDialog、两处列表/API/CSS/测试 |
| ERP-125 | 上新/产品监控接入受限 Apify 来源，异步任务持久化及每日预算、部分观测保留旧值、跨来源去重 | CollectionService、ApifyAdapter、ApifyRuns、V115、watch/monitoring、状态组件与测试 |

细节见 [ERP-122 状态](../../docs/08-project-management/STATUS_REPORT.md#erp-122-local)、[ERP-123 实施](ERP123_RELEASE_EFFICIENCY_LOCAL_2026-12-07.md)、[ERP-124/125 实施](ERP124_125_INTEGRATIONS_LOCAL_2026-12-07.md)。这些早期记录的“未获发布授权/全量门禁待执行/本地自动采集继续”已被本次交接覆盖。

本次收尾只修正 DashboardView SVG 的四项 lint 格式告警，补充物流弹窗三个视口回归和生产配置/预算切换说明，未扩展业务范围。

## 统一验证结果

2026-12-07 在对应目录执行：

| 目录 | 完整命令 | 结果 |
| --- | --- | --- |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `./mvnw clean verify` | BUILD SUCCESS；497 项，496 通过、0 失败/错误、1 跳过；约 1 分 26 秒 |
| `frontend` | `pnpm quality` | lint、184 个文件/887 项 Vitest、vue-tsc、Vite 构建通过 |
| `frontend` | `pnpm exec eslint src/views/DashboardView.vue --fix` | 首次 quality 的四项 SVG 换行告警修复，随后完整 quality 重跑通过 |
| `frontend` | `pnpm exec eslint e2e/operations-closeout.smoke.ts --max-warnings=0` | 新增浏览器测试的 lint 通过；在 quality 后仅增加测试，不改变应用产物 |
| `frontend` | `pnpm exec playwright test` | 20/20 通过，25 秒；1280/800/360 视口，新增物流点击、时间线、关闭按钮可见及弹窗边界验证 |
| 根目录 | `git diff --check` | 通过 |

- 后端唯一跳过是既有 `OssConnectivityTest.privateV4UploadDownloadAndCleanup`，需要显式设置 `ERP_OSS_PROBE`；本次没有请求真实 OSS 写入探针，不把它记为通过。
- Vite 保留既有 PDF 大分块提示；构建成功，本轮未做打包瘦身。
- 浏览器使用合成业务数据及 mocked API，不消耗真实 Apify 额度；桌面与手机物流截图人工查看无裁切/重叠。Safari 先前已验证两处真实物流入口与暂无轨迹反馈、上新/产品监控实际更新，详见实施记录。
- 复用 ERP-123 未变化脚本的本轮已有结果：根目录 `python3 -m unittest discover -s scripts/production -p 'test_*.py'` 52/52；`actionlint .github/workflows/production.yml .github/workflows/retry-deployment.yml .github/workflows/release-result.yml` 通过；`for script in scripts/production/*.sh; do bash -n "$script" || exit; done` 通过。9 个主机工具与基线一致。本次仅追加运维文档，不使上述结果失效。
- Import contract 文件未改，本地不重复执行；Production 保留该门禁。远端 CI、真实传输耗时及线上验收尚未执行。
- 对所有累计修改/新增文件逐字节扫描受保护集成凭据，命中 0；私有配置及备份均 git ignored / 0600。未安装本地 gitleaks，远端既有 gitleaks 门禁保留。凭据、原始抓取结果、业务标识不进入交付物。

## 本地运行与生产前置条件

本地 tmux `jiugeng-mvp` 后端 mysql/8080、前端5173。后端仍用已联调包 `.local/releases/backend/erp124-125-integrations-20261207/backend.jar`；摘要和 V115 前备份见实施记录。本次未改后端源码，未清理数据/附件。2026-12-07 22:20 左右已将 `.local/integrations.properties` 的 `erp.collection.apify.enabled=false`，保留受保护备份 `.local/backups/erp122-125-release-cutover-20261207/integrations.properties`，仅重启现有后端进程；`curl --noproxy '*' --max-time 3 -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。原监控结果可查看，但本地不再继续创建付费运行，直到以后单独协调预算。

生产配置、V115 备份、同供应商账户预算切换按 [production README](../../infra/production/README.md#erp-124125-external-provider-configuration-and-cutover) 执行，不能仅上线代码而遗漏配置：

1. 受限凭据目前只在本机 ignored 私有配置。PJM 私下安全配置生产文件，禁止通过普通聊天/日志/PR 传输明文。保留原 OSS/MySQL/短信配置，不创建长期云密钥。
2. 先以 Apify disabled 部署并核实 V115，再切换预算和启用。**2026-12-07 UTC 已预留 US$1.0000**；若同日启用生产，先按 README 幂等记录本地预算结转，避免生产空账重新获得 US$1。跨到 2026-12-08 00:00 UTC（北京时间08:00）后这笔旧日预算不需结转，前提是本地持续关闭。不得本地/线上各自同时启用 US$1。
3. 保持每日 US$1、产品每次最多 US$0.03、店铺 US$0.50、免费额度耗尽停止、不充值/升级。生产真实验证也必须通过应用预算台账，不能直接调用付费 API 绕过限额。
4. Token 到期为 2027-03-08 00:00 UTC；两个 actor 最小权限已配置。快递100需 customer/key。环境变量示例只含注释与路径，没有秘密。

## 发布与最终回执责任

PJM 独立审阅下方完整文件清单及门禁证据后，提交分支、通过保护规则合入远端 main，发布最终目标 SHA。保留预检、停写备份、部署锁、健康检查、双入口 `/version.json` 精确 SHA 联合验证、成功短信去重。SMS accepted 只代表服务商受理，不代表手机送达。

所有终态均须主动向用户给最终结论：完整 SHA、实际 deploy 步骤结果、双入口版本、短信状态、总耗时/上传耗时、原始 run 链接。不要停在“进行中”后转任务。记录 SSH 上传 statusQueries/retries/吞吐及缓存命中，第一次真实发布才能评估提速。

构建失败没有完整包则重跑全部 jobs；已有同提交已测完整包优先 `Retry tested deployment`，不能混用不同 run/attempt 组件。激活结果不确定先查线上版本，禁止盲目重复激活/短信。

## 剩余限制与下一步

- 真实有效物流单的完整时间线、顺丰真实手机号校验仍待业务样本验收；合成测试通过不替代第三方实际覆盖。
- 店铺抓取是最新商品窗口，非全量库存；US$1/日无法保证现有全部店铺每天更新。预算公平轮换未实现，提高预算不在授权内。
- Apify 长期稳定性、线上配置及发布性能待 PJM 首次发布核验；本地通过不代表线上已配置或上线成功。
- 本文发布时未提交/未合并/未部署。PJM 接管后核对最终 SHA 并更新真实发布状态；Codex 释放写槽后不跟踪在线发布。
- Playwright 临时4188服务随测试退出；持久5173/8080保留，没有额外长期测试进程。

## 完整累计文件清单

以下文件全部属于本轮 ERP-122/123/124/125 或本次统一交接，无无关改动；状态码 M 为修改、?? 为新增未跟踪，均未暂存。

```text
 M .github/workflows/production.yml
 M .github/workflows/retry-deployment.yml
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionAdapter.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionController.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardRepository.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/monitoring/MonitoringService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/purchase/PurchaseExceptionHandler.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/supplier/SupplierRepository.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchNoveltyController.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchNoveltyTarget.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchWorkbench.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/CollectionServiceTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/dashboard/DashboardControllerTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/purchase/PurchaseControllerTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/supplier/SupplierControllerTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/watch/WatchControllerTest.java
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M frontend/e2e/operations-closeout.smoke.ts
 M frontend/src/api/dashboard.ts
 M frontend/src/api/purchaseManagement.ts
 M frontend/src/components/DashboardPurchaseReceipts.test.ts
 M frontend/src/components/DashboardPurchaseReceipts.vue
 M frontend/src/components/DashboardShipmentRow.vue
 M frontend/src/components/ProductMonitorDetail.vue
 M frontend/src/components/PublicCollectionStatus.vue
 M frontend/src/composables/useCollectionStatus.test.ts
 M frontend/src/composables/useCollectionStatus.ts
 M frontend/src/styles/purchaseManagement.css
 M frontend/src/views/DashboardView.vue
 M frontend/src/views/PurchasesView.vue
 M frontend/src/views/ShipmentDispatch.test.ts
 M infra/production/README.md
 M infra/production/backend.env.example
 M scripts/production/release_control.py
 M scripts/production/test_staged_upload.py
 M scripts/production/upload_release.py
?? .github/workflows/release-result.yml
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyAdapter.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyRuns.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/purchase/Kuaidi100Tracking.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/purchase/PurchaseTrackingController.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V115__apify_collection_runs.sql
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/ApifyAdapterTest.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/purchase/Kuaidi100TrackingTest.java
?? deliverables/pjm/ERP122_125_RELEASE_HANDOFF_2026-12-07.md
?? deliverables/pjm/ERP123_RELEASE_EFFICIENCY_LOCAL_2026-12-07.md
?? deliverables/pjm/ERP124_125_INTEGRATIONS_LOCAL_2026-12-07.md
?? frontend/src/components/PurchaseTrackingDialog.test.ts
?? frontend/src/components/PurchaseTrackingDialog.vue
?? scripts/production/build_parts.py
?? scripts/production/release_result.py
?? scripts/production/test_release_efficiency.py
```
