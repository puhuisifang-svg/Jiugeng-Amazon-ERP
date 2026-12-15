# ERP-141～149 统一验证与发布交接

- 项目：九更亚马逊 ERP
- Owner：PJM；本轮应用已部署，当前仅归档。
- 版本 / 状态：v1.1 / Released
- 更新时间：2026-12-15 20:22，Asia/Shanghai
- 复核：PJM 已完成受保护合并及发布核验

## ERP-141～149 发布完成（2026-12-15，PJM 最终回执）

本节为当前状态，覆盖下方交接时“未提交／待上线”的历史描述。

- 累计提交 `243a2e40f419fb57d9498d249a506d77f21c9c1c`，受保护 [PR #58](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/58) 已合并；线上应用 SHA：`b68aeb5aab04179c7dcafbc4e0727d25bef1475b`。
- [Production 49544331081 attempt 1](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/49544331081/attempts/1) 失败：12:52:47 UTC Maven Wrapper 下载 Maven 3.9.16 ZIP 失败，Maven 测试未开始，release skipped；不是应用测试、部署锁或迁移失败。源地址随后 GET200（9,395,475字节），quiet wget 日志不足以确认当时底层网络原因。
- 不修改业务代码、不绕过门禁，完整重跑全部 jobs，避免跨 attempt 混用组件。[attempt 2](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/49544331081/attempts/2) success；13:51:14–13:57:21 UTC，总6分07秒。实际 Deploy through restricted SSH command 为 success（非 skipped），13:55:02–13:57:18 UTC／北京时间21:55:02–21:57:18，耗时2分16秒。
- `release-checks-49544331081-2` 的 result.json：postdeploy `ok:true、issues:[]`，主机 revision 匹配，全部主机检查 true，含 backup_sql、backup_files、health、migrations；实际迁移清单包含 `V116__fba_shipment_batches.sql`，与目标集合匹配。这是远端部署后检查回执，不冒称另行人工 SQL 审计。
- 独立 no-cache 查询 HTTPS `erp.jiugengerp.cn/version.json` 与 IP `101.201.105.14:8081/version.json` 均 HTTP200、revision 等于上述完整应用 SHA；回执两个公网检查亦通过。
- 上传80块、状态查询1次、传输重试0；transfer 84.926秒、客户端 elapsed 124.326秒，activationAttempted/activationAcknowledged 均 true。短信 accepted 仅为供应商受理，未确认手机送达，不重复发送。
- 现有配置、本地持久服务与数据未改；不额外付费采集、不批量回填历史。保留正式交接的外部OSS专用探针、Safari/Windows实机、物理打印及生产真实业务写入验收边界。
- 本次后续仅文档归档，不为文档 main SHA 重复部署。原始发布回执已核读，脱敏本地副本位于 `.local/qa/erp141149/release-checks-49544331081-2/`。

## 授权与精确工作区（交接时历史快照）

- 用户本日明确授权：“可以，把这轮修改统一测试一下，确认没问题后交给项目经理发布线上”。本轮已到累计改动的统一验证和正式发布交接节点。PJM已确认接收此条件授权，等待“验证通过并释放写槽”的正式消息。
- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`fix/ERP-141-development-ui`
- 基线 / HEAD：`d0c4ca3d873996d517ad1fe985acbe1476085356`
- 实施提交：**全部未提交、未暂存**。最终75项工作区变更均属于ERP-141～149、本轮补充回归修复及交接文档，没有无关文件；完整状态保存在 `.local/qa/erp141149/git-status-final.txt`。
- 70项应用/测试/迁移文件完整指纹：`.local/qa/erp141149/application-sha256.txt`；清单自身SHA256：`a920ad8e0419770b53a96ac8384f94d35cdbcf74297ebd6edccf3890fcef94ca`。PJM接管时重新核对分支、HEAD、状态、文件指纹，不能把历史记录当作写槽授权。
- 由PJM独占负责提交、受保护合并、CI/CD、生产部署、目标入口版本核验及最终回执。Codex没有提交、推送、合并或触发生产部署，交接后不追踪线上发布。

## 本轮完成内容

| 任务 | 最终行为和主要入口 |
| --- | --- |
| ERP-141 | 新品开发紧凑工作台、卡片/列表、设计图和文件区；新建首屏移除开发目标。全部生命周期支持项目逻辑删除，保留历史文件/产品/审计，版本与幂等保护保持。入口 `DevelopmentWorkbenchView.vue`、`VisualDevelopment.java`。 |
| ERP-142 | 候选默认简化评估，详细信息可选补充；已有未解决风险仍阻断，审核权限与自审记录保留。通过后关联新品开发，带入规格、要求、来源快照并可跳转；删除项目后解除关联可重新生成。入口 `CandidateAssessmentDialog.vue`、`LaunchRules.java`、`VisualDevelopment.java`、`DevelopmentSource.vue`。 |
| ERP-143 | 客户卡片；发票抬头与收货地址改摘要卡片及嵌套编辑，子层取消不污染父草稿，默认地址唯一、未展示的历史字段保留。入口 `CustomerManagementView.vue`、`CustomerInfoCard.vue`、`CustomerEntryEditor.vue`。 |
| ERP-144 | 供应商卡片，保留查询、多选、导出、编辑、状态影响提示和删除约束。入口 `SuppliersView.vue`、`SupplierInfoCard.vue`。 |
| ERP-145 | 国内/FBA在现有今日/待发货管理维护，首页桌面左右50%，国内逐行、国外两商品卡一行，取消客户/批次分组与批次/站点字段。客户资料仅国内显示，说明书仅有文件时显示；数量/箱数强调、最晚日期红色加粗、每箱装量带括号；附件分行、恢复车辆转入及一键发货，紧凑头尾和固定表头；国内备注位于桌面中间空白，末行边界及剩余灰底清晰。600px以下纵向、360px国外单列以保可用。入口 `DashboardView.vue`、`DashboardMaintenanceView.vue`、`HomeShipmentBoard.vue`、`HomeShipmentCard.vue`、`FbaShipmentBatchEditor.vue`、dashboard后端。 |
| ERP-146 | 新外箱标名为 `MMdd-数量单位-产品名-外箱标.pdf`，去日期横杠及 `_100x100`；文件名冻结在新快照，旧快照/附件/重试保留原名和内容。入口 `LabelFileName.java`、`LabelService.java`、`LabelTypes.java`。 |
| ERP-147 | PDF实心矩形用矢量只填充、无意外黑边，空心保留指定描边；旋转、裁剪框和图层顺序保持，原PDF不栅格化。入口 `pdfTools.ts`、`PdfToolsView.vue`。 |
| ERP-148 | 首页采购图片运单可打开鉴权原图弹窗，懒加载、错误重试、关闭释放；兼容历史只有图片的运单。入口 `DashboardPurchaseReceipts.vue`、`PurchaseItemImage.vue`、`purchaseManagement.ts`。 |
| ERP-149 | 国内导图保持；国外按参考黄底字段列/商品矩阵，每组最多5件、超出向下续组，长文本换行、图片完整。国内/国外标题各自全选并互斥；预览等比适配视口，单商品竖图不溢出，下载仍原始尺寸。入口 `shipmentExport.ts`、`DashboardView.vue`、`HomeShipmentBoard.vue`。 |

统一检查发现并修复的后端问题：开发交接包遇到缺失文件时，事务被标记回滚，原同事务的FAILED更新也回滚，作业停留QUEUED并可能阻塞后续任务。`DevelopmentExports.java` 将生成与失败落库分离，回滚后条件更新FAILED，不覆盖其他worker已完成结果；排队项目被删除时也明确失败，历史HANDOVER保留。新增 `DevelopmentExportsTest.java` 使用真实Spring事务代理和调度入口，验证缺文件失败后下一项正常成功、已删项目不会导出。`VisualDevelopmentTest` 使用独立H2库，避免不同测试上下文的后台worker争抢共享测试数据。

## 统一验证证据

执行日期均为2026-12-15；日志、脚本、合成截图/文件、指纹归档在Git忽略目录 `.local/qa/erp141149/`。没有真实业务写入，没有用生产数据作测试。后续仅更新交接文档和本地运行包，应用源文件未再变，以下结果覆盖最终应用指纹。

| 工作目录 | 完整命令 | 最终结果 / 证据 |
| --- | --- | --- |
| `frontend` | `pnpm quality` | 退出0；lint、195文件993项测试、vue-tsc、Vite生产构建通过；`frontend-quality.log`。 |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `./mvnw -Dtest=DevelopmentExportsTest,VisualDevelopmentTest test` | 退出0，11项通过；`export-fixed.log`。 |
| 同上 | `./mvnw clean verify` | 20:13:45完成，BUILD SUCCESS；539项中538通过、1条件跳过，0失败/错误，含模块边界；`backend-verify-final.log`。日志无UnexpectedRollbackException及后台线程异常。 |
| `frontend` | `pnpm exec playwright test` | 退出0，生产构建20项通过，1280×800 / 800×600 / 360×800；`playwright-smoke.log`。涵盖既有商品、采购、库存、报关、登录和PDF入口。 |
| 仓库根 | `node .local/qa/erp141149/run-matrix.cjs` | 五组模块×三尺寸，13项初次通过；两项窄屏脚本等待未滚入视口的懒加载图片超时。脚本先滚到图片再等待后复验通过，非应用修改。原记录 `browser-matrix.log`、各尺寸脚本日志保留。 |
| 仓库根 | `node .local/qa/erp141149/800/erp141-ui.cjs` 与 `node .local/qa/erp141149/360/erp141-ui.cjs` | 两项修正脚本后退出0；`800/erp141-ui-rerun.log`、`360/erp141-ui-rerun.log`。最终15组全部通过。 |
| 仓库根 | `node .local/qa/erp141149/shipping-matrix.cjs 1280`、`node .local/qa/erp141149/shipping-matrix.cjs 800`、`node .local/qa/erp141149/shipping-matrix.cjs 360` | 三项均退出0，各尺寸800px高；今日/待发货、互斥选择、说明书条件、固定表头、长备注、200记录完整呈现、空栏和管理新增国外发货通过；各目录 `shipping.log`。 |
| 仓库根 | `git diff --check` | 通过；最终差异、状态、应用指纹和文档引用检查通过，无暂存或无关变更。 |

模块浏览器矩阵覆盖新品开发卡片/列表/图册/编辑/键盘页签与取消删除，候选简化保存/提交/审核/关联开发及来源，客户卡片/嵌套抬头地址草稿保护/默认地址/历史字段，供应商选择/详情/编辑/停用影响/删除约束。18组定制检查均在真实Vue页面上截获API，所有提交仅记录合成请求；无页面异常，无页面横向溢出，弹窗/按钮可达。200条检查仅证明界面无截断与基本渲染可用，不代表生产负载基准。

初次后端完整门禁虽exit0，但发现两条后台 `UnexpectedRollbackException`，不能作为有效完成依据。新增测试最初有代理字段访问夹具错误，修正为读取代理目标后，两个回归准确复现QUEUED不转FAILED；修复实现后11项定向和最终完整门禁均通过。初次日志、复现及最终日志分别保留，最终无待处理失败。

复用未受后续应用改动影响的定向证据：

- `node .local/erp148149-ui.cjs`：实际下载国外11件PNG为5+5+1分组（2322×2438），国内1600×400保持；图片运单注入500后重试成功，桌面/390px互斥勾选有效。日志 `erp148149-browser.log`、实际PNG/运单截图在 `reused-evidence/`。
- `node .local/erp149-export-preview-ui.cjs`：国外1/11件、国内1件以及390px单件预览完整，下载单件仍642×834；`erp149-preview-browser.log` 与预览截图。
- `node .local/erp145-remark-space-ui.cjs`：最新布局1440/1024/390px今日与待发货对齐、国内中间备注/窄屏回落、灰色空白和末行边界、短列表填满可用区；`erp145-remark-space-browser.log` 与截图。
- PDF实际文件验证：`node .local/erp147-pdf/check.cjs after`、`node .local/erp147-pdf/vector-check.cjs`，`pdftoppm -r 144 -png -singlefile .local/erp147-pdf/after.pdf .local/erp147-pdf/after`，`pdftoppm -cropbox -r 144 .local/erp147-pdf/rotated-layer-order.pdf .local/erp147-pdf/rotated`。白底样例原214个灰黑边缘像素修复后0；0/90/180/270度与非零裁剪框及图层采样正确。合成PDF、截图、脚本复制到 `reused-evidence/`，本次完整前端门禁及PDF浏览器冒烟继续覆盖这些未再修改的源文件。

条件跳过仅既有 `OssConnectivityTest`：未设置 `ERP_OSS_PROBE`，未执行外部OSS写探针。import-contract没有改动，未运行其独立门禁。构建保留既有PDF分块大于500kB的非阻断提示；本轮未做Safari/Windows实机和实物打印验证。无未解决的本轮测试失败。

## 本地运行与生产发布注意事项

- 本地已切换最终验证包 `.local/releases/backend/erp141149-verified-20261215/backend.jar`，SHA256 `98d72490cdac108adf6a5c1c79e84f56726740021e24a9fc1c68a94d983e5d61`。仅替换启动脚本JAR路径，在原 `jiugeng-mvp:0.0` 停止旧监听后重启，未创建竞争实例；frontend仍使用 `jiugeng-mvp:1.0` / Vite5173当前源码。
- 与此前本地ERP-146/147包逐项比对116个SQL/Java迁移资源，名称和内容完全一致；此次重启无新增本地迁移。旧包及新目录 `previous-run-backend.sh` 保留，原MySQL配置、数据库和上传文件保持。20:21:27直接访问localhost确认8080健康UP、5173 `/home` HTTP200、实际进程使用新JAR及mysql profile，见 `local-runtime.json`。最初Python探测继承系统HTTP代理而失败，禁用代理直连复验正常，非服务故障。
- **相对线上基线本轮有V116迁移**：新增FBA关联表和发货类型/资料字段，历史行默认DOMESTIC；并非“无迁移发布”。PJM按既有发布流程先备份生产数据库、保留旧制品和配置，再核对迁移执行与版本。没有修改生产配置、依赖清单、CI/CD、凭据或历史附件。
- 临时Playwright preview4188已退出；没有遗留测试监听，持久本地8080/5173继续保留供用户查看。`.local/qa/erp141149/`是可复验本地证据，不应作为业务数据或配置上传。
- 实现/本地验证：完成。提交/合并/生产发布：待PJM，不能据此声称已上线；业务验收仍由用户确认。
- PJM接管后复核70项应用指纹及75项总差异，提交并走现有受保护合并与发布流程；核验实际deploy步骤及目标入口 `/version.json` 的预期应用SHA，按既有发布回执机制通知用户。无需再次索要本轮发布授权。

## 完整应用文件清单

- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelFileName.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelTypes.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardController.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardExceptionHandler.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardRepository.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardTypes.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentBatchController.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentBatchService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentDispatchService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentExports.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/VisualDevelopment.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/launch/LaunchRules.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/launch/LaunchWorkspace.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateWorkbench.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V116__fba_shipment_batches.sql`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/cartonlabel/LabelControllerTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/cartonlabel/LabelFileNameTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/dashboard/DashboardControllerTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/DevelopmentControllerTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/DevelopmentExportsTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/VisualDevelopmentTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/launch/LaunchWorkbenchTest.java`
- `frontend/src/api/dashboard.ts`
- `frontend/src/api/purchaseManagement.ts`
- `frontend/src/api/visualDevelopment.ts`
- `frontend/src/components/CustomerEntryEditor.vue`
- `frontend/src/components/CustomerInfoCard.vue`
- `frontend/src/components/DashboardPurchaseReceipts.test.ts`
- `frontend/src/components/DashboardPurchaseReceipts.vue`
- `frontend/src/components/FbaShipmentBatchEditor.test.ts`
- `frontend/src/components/FbaShipmentBatchEditor.vue`
- `frontend/src/components/HomeShipmentBoard.test.ts`
- `frontend/src/components/HomeShipmentBoard.vue`
- `frontend/src/components/HomeShipmentCard.vue`
- `frontend/src/components/PurchaseItemImage.vue`
- `frontend/src/components/ShipmentDocuments.test.ts`
- `frontend/src/components/ShipmentDocuments.vue`
- `frontend/src/components/ShipmentManuals.vue`
- `frontend/src/components/SupplierInfoCard.vue`
- `frontend/src/components/development/DevelopmentEditor.vue`
- `frontend/src/components/development/DevelopmentSource.test.ts`
- `frontend/src/components/development/DevelopmentSource.vue`
- `frontend/src/components/development/DevelopmentUpload.vue`
- `frontend/src/components/launch/CandidateAssessmentDialog.test.ts`
- `frontend/src/components/launch/CandidateAssessmentDialog.vue`
- `frontend/src/components/launch/schema.ts`
- `frontend/src/styles/candidateWorkbench.css`
- `frontend/src/styles/main.css`
- `frontend/src/styles/visualDevelopment.css`
- `frontend/src/ui/shipmentExport.test.ts`
- `frontend/src/ui/shipmentExport.ts`
- `frontend/src/utils/pdfTools.test.ts`
- `frontend/src/utils/pdfTools.ts`
- `frontend/src/views/CandidateWorkbenchView.test.ts`
- `frontend/src/views/CandidateWorkbenchView.vue`
- `frontend/src/views/CustomerManagementView.test.ts`
- `frontend/src/views/CustomerManagementView.vue`
- `frontend/src/views/DashboardFormalView.test.ts`
- `frontend/src/views/DashboardMaintenanceFormal.test.ts`
- `frontend/src/views/DashboardMaintenanceView.vue`
- `frontend/src/views/DashboardView.vue`
- `frontend/src/views/DevelopmentWorkbenchView.test.ts`
- `frontend/src/views/DevelopmentWorkbenchView.vue`
- `frontend/src/views/PdfToolsView.vue`
- `frontend/src/views/ShipmentDispatch.test.ts`
- `frontend/src/views/SuppliersView.test.ts`
- `frontend/src/views/SuppliersView.vue`
- `frontend/src/views/VisualDevelopmentView.test.ts`

文档5项：`docs/ui/UI_STANDARD.md`、`docs/04-engineering/PROJECT_HANDOVER.md`、`docs/08-project-management/STATUS_REPORT.md`、`docs/DELIVERABLE_REGISTER.md`及本交接文件。UI规范本轮约定已经记录；本次统一验证未新增UI例外。
