## ERP-132～137 已发布：最终回执（2026-12-09，PJM）

本节为当前结论；下方“未提交／待部署／本地未发布”均为保留的历史阶段记录。

- 50 项累计文件原子提交 `c6f2ed0cd163d24f5a1b07b78c9717be13fe59f1`，44 项应用指纹与交接一致。受保护 [PR #53](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/53) 五项检查通过并合入。应用 SHA `4ad33e019a70028e093c7582b1f2aaa71196d12a`。
- 精确候选 [Release preflight 48238055656](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48238055656) 成功，回执 SHA 匹配、`ok:true, issues:[]`。可信 main 读取候选契约，无候选代码执行。
- [Production 48238529793](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48238529793) completed/success；实际 `Deploy through restricted SSH command` success，05:49:36–05:51:45 UTC（13:49:36–13:51:45 CST），非 skipped。05:51:35 UTC 日志记录 Database backup completed 和 Deployment verified。
- 工作流创建至结束 5分40秒，deploy 步骤 2分09秒；客户端 elapsed118.802秒、transfer79.809秒，83,077,653字节、80chunks、statusQueries1、retries0。Maven/pnpm缓存均实际恢复，不混用不同计时口径。
- Production 后端517项（516通过、1既有外部OSS条件跳过、0失败/错误）；前端191文件928项及lint/type/build通过，浏览器20项通过。未执行额外付费采集或OSS专用写探针。
- 发布后 `result.json` 为 `ok:true, issues:[]`，11项host检查全部true，115项迁移集合匹配（本轮没有迁移）。两个受控公网校验通过，PJM另外使用随机查询参数、no-cache独立读取 HTTPS 域名及IP8081 `/version.json`，均HTTP200且等于应用SHA。
- 快递100、Apify、amazon_public均configured，所有受控供应商字段file/runtime匹配；本轮未改生产env/主机工具/凭据，保留已有Apify每日US$3、商品单次US$0.03、public来源及暂停语义。该回执不替代新的管理员精确数值／任务台账直查，本轮未额外变更任务或触发历史回填。
- 成功短信 `accepted`，只代表供应商受理，不代表手机送达；未人工重发。脱敏发布回执位于Git忽略的 `.local/erp132137-rollout/receipts/`，候选回执位于同目录的 `preflight/`。
- 生产健康及版本核验通过，不扩大为登录后真实业务写入／打印验收。Safari合成组件三尺寸与系统打印取消验收沿用交接证据；Chrome、实物打印、生产真实订单生成未另验。旧图库等待正常采集，旧标签历史不自动回填。本地持久服务、数据和采集隔离未动。
- 本次归档只改文档，不为文档SHA另触发Production，不重复短信；线上版本以本节应用SHA为准。

# 任务交接：ERP-132～137 累计修改与发布

- 项目：九更亚马逊 ERP
- Owner：Codex 完成本地实施与统一验证；正式交接后 PJM 独占写槽并负责提交、合并、发布
- 版本 / 状态：v1.0 / In Review
- 更新时间：2026-12-09 13:38，Asia/Shanghai
- 审批人：待 PJM 独立复核

## 授权与目标

用户已明确要求“与项目经理交接，把本轮修改统一测试通过后，提交远端main，并部署线上”。PJM已确认接管提交、受保护合并、实际部署、双入口版本与短信结果核验；正式交接前不并行操作。本次不需要再次询问发布授权。

累计范围是ERP-132～137：发货附件已上传状态、监控图片首次镜像、多图保存和展示、首页同订单日期合并、客户地址、外箱标自动字段和生成后文件关联。详细实施记录见[本地记录](ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md)。

## 精确工作区状态

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`fix/ERP-132-133-files-monitor-images`
- 基线完整SHA：`85d13ba2422f36afaa8940e4050d2a90034a0147`
- 实施提交：**全部未提交**；Codex未暂存、提交、推送、合并或触发生产发布。
- 应用修改44项。按路径排序，对每个文件依次输入UTF-8路径、NUL、原文件字节、NUL计算SHA256：`223194e7f0dee1aa6f936eed3435d8f8a72ed826fdecb63969f0faa1129a1597`。用于确认门禁覆盖的应用内容；文档不计入。
- `git status --short`全部属于本轮应用、测试和交接文档，无其他任务修改；清单见末节。正式交接消息发送后Codex释放写槽，PJM须重新检查分支、HEAD、清单和内容，不沿用历史授权。

## 已完成与决策

|任务|结果与主要文件|
|---|---|
|ERP-132|`ShipmentDocuments.vue`将已上传商品标签、外箱标签、说明书文件名设为绿色加粗，未上传/失败状态保持原语义；四个入口共用组件。|
|ERP-133|`ExternalImageService`首次调度显式写应用时间，恢复旧的尚未开始镜像；不突破失败退避、活动租约，不替换成功图片。根因是DB默认时区与JDBC UTC时间不一致。|
|ERP-134|`homeShipmentGroups`按订单、发货/计划日期、最晚日期分组；`DashboardView`与`DashboardShipmentRow`只合并日期单元格，逐项勾选/文件/操作保留；未绑定订单和不同日期不混并。|
|ERP-135|`ApifyAdapter`、`MonitoringService`保存有序去重图库；`JsonExternalImageSource`把副图及历史图纳入受控图片权限；`MonitorImageGallery`供列表、详情、历史预览使用，支持张数、上一张/下一张。|
|ERP-136|客户移除地址按钮白底红字；`CustomerOrderEditor`内可新增地址，`CustomerAddressDialog`保存后自动选用；新增后端追加地址端点独立行锁、权限检查、默认地址规则及重复请求保护，不覆盖整份客户。|
|ERP-137|外箱标从发货绑定订单快照带出收货人、地点简称、合同号/订单号，无订单取客户默认地址。`LabelPdf.split`分拆每条发货对应页，公开模块边界`ShipmentGeneratedDocuments`在同一事务保存附件记录；前端生成成功立即刷新对应附件，下载失败不掩盖已成功生成，未知结果保留原请求重试防重。|

## 统一验证与发布状态

2026-12-09本次交接边界执行；以下两个完整门禁完成后未再修改应用文件：

|工作目录|完整命令|结果|
|---|---|---|
|`deliverables/backend/sprint-0/jiugeng-erp-backend`|`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw clean verify`|退出0，BUILD SUCCESS；517项，516通过、0失败、0错误、1跳过；总耗时1分30秒。|
|`frontend`|`pnpm quality`|退出0；ESLint、vue-tsc、Vitest、Vite构建通过；191个测试文件，928项通过。既有PDF相关大chunk警告不阻断构建。|
|仓库根目录|`git diff --check`|通过。|
|仓库根目录|本次变更Markdown相对链接/本地文件检查（Python pathlib，忽略HTTP和锚点）|通过：6份变更Markdown、227个本地链接、0缺失；不验证外站和锚点。|

后端唯一跳过为已有`OssConnectivityTest`专用真实OSS探测，未启用专用探测凭据；不能将其称为已做生产OSS连通测试。Import contract没有修改，无需其独立门禁。发布工具/工作流没有修改，不额外重复工具全套。

本地完整日志保留在Git忽略目录`.local/qa/erp132-137/backend-verify.log`与`frontend-quality.log`，原始日志也在`/tmp/erp132-137-backend-verify.log`与`/tmp/erp132-137-frontend-quality.log`；本记录保存命令和结论，不以临时日志作为唯一交接依据。

### 界面验收证据及边界

- Safari + CUA，本地Vite真实组件/共享样式，合成API内存数据；iframe实际内容视口1280×800、800×600、360×800。不是修改业务数据后再清理。
- `CustomerAddressDialog`三尺寸表单、关闭/保存操作可达，短视口内容区滚动；空地址保存禁用，填写后成功关闭并返回保存结果。订单保留商品行、自动选用及权限/失败行为由本轮组件/后端测试覆盖；此前本地真实订单嵌套弹窗及移除地址按钮桌面检查复用。
- `MonitorImageGallery`展示3张合成图，窄屏预览从1/3切换到2/3，图片和上一张/下一张/关闭均可见；上传文件名绿色加粗，未上传灰色。
- `CartonLabelExport`三尺寸布局检查，窄屏可滚动至生成操作；收货人及广东东莞自动填入。合成预览→确认生成→成功提示→关闭后外箱标立即出现且绿色加粗→点击PDF预览→打印打开Safari系统打印窗口，随后取消。合同号自动带出使用自动测试证据；合成UI夹具未使用该字段正确API名，未将UI空值误报为应用缺陷。
- 浏览器生成/下载使用合成PDF；真实后端分拆页数、中文内容/字体、私有附件读取及跨记录隔离已由`LabelControllerTest`验证。未知结果重试与下载失败反馈、地址权限/重复请求、图库权限与首次镜像恢复都有自动回归覆盖。
- 首页分组合并的两类入口、勾选、日期边界与未绑定记录由自动测试覆盖；本次未重新完成首页整页三尺寸截图矩阵。Chrome原生打印、物理打印机、生产真实数据的生成/下载需PJM/业务最终验收，不能从Safari合成验收推定。
- 临时`frontend/iteration-qa.html`和`frontend/viewport-qa.html`已删除，测试标签页与系统打印窗口已关闭；合成脚本仅保留在Git忽略的`.local/qa/erp132-137/`。不随发布包提交。没有生产写入、真实短信或付费采集。

实现：完成；本地完整应用门禁：通过；PJM复核/合并：待进行；生产部署：未核实；业务验收：待用户。

## 本地服务与风险

- 本地持久服务继续使用`jiugeng-mvp`；后端ERP137包`.local/releases/backend/erp137-address-carton-label-20261209/backend.jar`、8080，Vite5173；旧包及启动脚本保留。本轮交接未重启，不改变MySQL/上传文件/私有配置；13:39再次检查后端health HTTP200/UP、Vite HTTP200。
- 无新增数据库迁移，无新生产环境变量或云权限。保留现有Apify每日US$3、产品单次US$0.03、上新监控amazon_public来源；本地采集隔离不变，不自动充值。
- 历史监控记录此前只存首图，不能恢复已丢弃副图，等待下一次正常采集；不要为验收批量启动付费抓取。旧外箱标导出历史不自动回填附件，后续新生成才关联。
- 外部对象存储与数据库不是分布式事务；存储成功而DB回滚可能留下不可见孤立对象，附件/历史记录整体回滚、相同请求键可重试；沿用现有存储机制，不对外暴露孤立对象。
- 首页原每类10条展示上限保持，本次没有扩展分页或改变后台创建时间排序。

## PJM下一步（用户已授权）

1. 正式接收写槽，独立复核累计diff、权限/数据边界、应用内容指纹和门禁。不得把临时QA页、私有配置、真实数据加入提交。
2. 原分支原子提交，推送功能分支，受保护PR合入远端main。应用内容不变可复用本次本地门禁；若复核修改应用，补跑受影响检查。
3. 运行既有候选预检/发布流程，确认实际deploy步骤success，不能仅依据CI或workflow结论；线上健康和域名/IP8081两入口`version.json`都匹配预期应用SHA。
4. 核实文件和进程配置继续匹配既有预算与来源；镜像恢复通过正常图片访问/调度观察，不以手动付费抓取代替修复验收。
5. 核实最终短信供应商回执，accepted仅表示受理，不代表手机送达。文档归档不额外部署或重发短信。向用户补全明确的最终发布结果和失败原因（如有）。

依据仓库2026-11-21发布职责，Codex在正式交接后不轮询、等待或跟踪线上发布；PJM负责最终闭环。

## 完整改动清单

下列均属于本轮，前端/后端源码与测试44项；其余为本轮实施、规范及交接记录。全部未提交：

```text
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelPdf.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelTypes.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/ExternalImageService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/JsonExternalImageSource.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyAdapter.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerController.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/monitoring/MonitoringService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/cartonlabel/LabelControllerTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/catalogmedia/ImageDeliveryTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/ApifyAdapterTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerControllerTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/monitoring/MonitoringControllerTest.java
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M docs/ui/UI_STANDARD.md
 M frontend/src/api/cartonLabels.ts
 M frontend/src/api/customers.ts
 M frontend/src/api/monitoring.ts
 M frontend/src/components/CartonLabelExport.test.ts
 M frontend/src/components/CartonLabelExport.vue
 M frontend/src/components/CustomerOrderEditor.test.ts
 M frontend/src/components/CustomerOrderEditor.vue
 M frontend/src/components/DashboardShipmentRow.test.ts
 M frontend/src/components/DashboardShipmentRow.vue
 M frontend/src/components/ProductMonitorDetail.test.ts
 M frontend/src/components/ProductMonitorDetail.vue
 M frontend/src/components/ShipmentDocuments.vue
 M frontend/src/components/ShipmentFiles.test.ts
 M frontend/src/components/ShipmentFiles.vue
 M frontend/src/views/CustomerManagementView.vue
 M frontend/src/views/DashboardFormalView.test.ts
 M frontend/src/views/DashboardView.vue
 M frontend/src/views/ProductMonitoringView.vue
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerShippingAddressLookup.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentGeneratedDocuments.java
?? deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md
?? deliverables/pjm/ERP132_137_RELEASE_HANDOFF_2026-12-09.md
?? frontend/src/components/CustomerAddressDialog.test.ts
?? frontend/src/components/CustomerAddressDialog.vue
?? frontend/src/components/MonitorImageGallery.test.ts
?? frontend/src/components/MonitorImageGallery.vue
?? frontend/src/utils/homeShipmentGroups.test.ts
?? frontend/src/utils/homeShipmentGroups.ts
?? frontend/src/utils/monitorImages.ts
?? frontend/src/utils/shipmentDocuments.ts
?? frontend/src/utils/shortDestination.test.ts
?? frontend/src/utils/shortDestination.ts
```
