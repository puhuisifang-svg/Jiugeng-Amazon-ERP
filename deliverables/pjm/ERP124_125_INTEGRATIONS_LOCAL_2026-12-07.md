# ERP-124 / ERP-125 本地实施记录

- 项目：九更亚马逊 ERP
- Owner：PJM；本轮写入者：Codex
- 状态：本地已实现、定向验证及真实 API 联调通过；累计迭代全量门禁待执行
- 日期：2026-12-07，Asia/Shanghai
- 审批：待 PJM 独立复核；未提交、未合并、未部署、未业务验收

## 授权与工作区

用户要求采购列表点击运单查看物流，首页采购待接收在备注后增加物流列；上新监控和产品监控接入 Apify。PJM 指派 ERP-124 / ERP-125，明确与 ERP-122/123 同轮、由 Codex 独占写槽，保留原有 22 个改动文件。用户随后确认创建 90 天有效、限定两个采集器的专用令牌，允许 US$1 内真实联调，并确认本地后续自动采集每日最多 US$1、免费额度耗尽即停、不充值。没有本轮提交或发布指令。

仓库 `jiugeng-amazon-erp`，分支 `feature/ERP-122-shipment-supplier-ui`，HEAD/基线 `2871502fea906b59d71ba9cee87737d9aaa142bc`。当前所有修改未提交。原有 ERP-122/123 的应用、发布脚本、工作流及文档修改均保留；本任务未切分支或启动并行写入。后续会话须重新核实 PJM 写槽。

## ERP-124 物流

- 后端 `purchase/PurchaseTrackingController.java`、`Kuaidi100Tracking.java`：新增按采购单与运单双重关联查询的接口，要求 `purchases.read`；无数据库事务包裹外部网络请求。兼容未转为运单的历史采购物流，存在正式运单时拒绝历史入口。
- 仅服务端调用快递100实时查询 HTTPS API，密钥不下发前端。请求签名、超时、常见物流商映射、顺丰手机号校验、未知物流商选择、响应单号匹配、错误码分类均已实现。请求不自动重试，按运单/物流商/校验号码缓存 10 分钟，合并并发查询，限制缓存大小。
- 前端共用 `PurchaseTrackingDialog.vue` 展示物流状态、时间线、查询时间；查询失败可更正快递公司及手机号后重试。采购列表显示全部运单号，蓝色下划线点击查询；首页物流列在备注后，多商品行共享物流单元格。不触发收货或库存变更。
- 无运单号只有图片时不创建虚假的轨迹入口；未接入的专线物流可能无法查询。当前真实样本返回官方 `500`（暂无轨迹），页面正确显示暂无轨迹；不能称真实完整轨迹已验收。成功轨迹、错误响应和单号不符由合成单测覆盖。

## ERP-125 采集

- 新 `collection/ApifyAdapter.java`、`ApifyRuns.java`，接入 `jaybird/amazon-product-data-scraper`（产品/上新日期补采）和 `igview-owner/amazon-seller-products-scraper`（店铺最新商品）。Token 仅在服务端 Authorization header 中使用，固定官方 HTTPS 主机且不跟随重定向。没有修改选品候选采集来源。
- V115 `collection_external_run` 保存任务、远端运行号、预算预留和状态，不保存凭据/原始结果。启动前锁内预留额度，异步运行号持久化；轮询复用原运行，不重复创建付费任务。启动结果不确定时停止自动重试；轮询不消耗普通失败次数，最长运行有上限。外部请求不持有业务数据库事务。
- 默认功能关闭，需显式配置 token 和 enabled。启用后已有启用的旧来源计划切到 Apify，原暂停计划保持暂停；版本隔离阻止旧结果写回。商品仅更新真实观测字段，缺失字段保留旧值；币种兼容真实接口的 `$`；空评级/评论默认值不写入假零值。
- 店铺按最新商品窗口抓取，**不是全店商品清单**。覆盖标记 `inventoryComplete=false`，不会因未抓到商品判断下架。第一次观测建立基线，后续新增事件按既有规则去重；跨来源同一 ASIN 仅展示最新资料并保留最早发现日期。
- 补齐 WATCH_NOVELTY 状态查询权限及 Apify 来源识别。界面区分采集中、部分更新、失败和“今日额度已用完”，具体原因保留；抓取缺失首次可用日期时不编造上架日期。
- 每日预算按 UTC 日累计**最大预留金额**，已失败任务也保留当天预留，属于保守限额，不等于实际账单。默认每次产品 US$0.03、店铺 US$0.50；本地每日 US$1。供应商账户没有充值、升级套餐或开启超额付费。
- 当前 31 个监控店铺，US$1/日不能覆盖所有店铺每日更新；按当前计划队列执行，额度不足保留原数据并明确提示。完整店铺覆盖、预算分配/轮换优先级以及提高额度均未在本轮承诺。

## 文件归属

后端目录均相对 `deliverables/backend/sprint-0/jiugeng-erp-backend`：

- 新增：上述四个 Java 类、V115、`Kuaidi100TrackingTest`、`ApifyAdapterTest`。
- 修改：`collection/CollectionAdapter`、`CollectionService`、`CollectionController`，`monitoring/MonitoringService`，`purchase/PurchaseExceptionHandler`，`watch/WatchNoveltyController`、`WatchNoveltyTarget`、`WatchWorkbench`；测试 `CollectionServiceTest`、`PurchaseControllerTest`、`WatchControllerTest`。
- 前端：`api/purchaseManagement.ts`，新增物流弹窗及测试，修改 `DashboardPurchaseReceipts.vue` 及测试、`PurchasesView.vue`、`purchaseManagement.css`、`ProductMonitorDetail.vue`、`PublicCollectionStatus.vue`、`useCollectionStatus.ts` 及测试。
- 文档：本记录、状态报告、接手指南、交付物总账。

上述之外的脏文件归 ERP-122/123，未覆盖、恢复、暂存或提交。工作区含累计迭代文件，不能声称是仅 ERP-124/125 的干净差异。

## 验证

后端工作目录 `deliverables/backend/sprint-0/jiugeng-erp-backend`：

```bash
./mvnw -q '-Dtest=Kuaidi100TrackingTest,ApifyAdapterTest,CollectionServiceTest,PurchaseControllerTest#trackingRequiresReadPermissionAndMatchingOrder,WatchControllerTest#providerSwitchShowsOneLatestProductAndKeepsFirstDiscovery' package
```

最终 22/22 通过，JAR 打包成功；分别 3、4、13、1、1 项。覆盖签名/缓存、未知物流商及手机号、无轨迹与故障、权限及跨单号关联、Apify 字段缺失/错 ASIN/货币符号、非全量覆盖、预算预留及复用、异步等待与跨来源去重。早期缺少物流异常处理器、测试 JSON 字段大小写错误已修正，最终均通过。

前端工作目录 `frontend`：

```bash
pnpm exec vitest run src/components/PurchaseTrackingDialog.test.ts src/components/DashboardPurchaseReceipts.test.ts src/views/PurchasesView.test.ts src/composables/useCollectionStatus.test.ts
pnpm exec eslint src/composables/useCollectionStatus.ts src/composables/useCollectionStatus.test.ts --max-warnings=0
pnpm exec vue-tsc --noEmit
```

最终 27/27、eslint 和类型检查通过。此前全部本轮前端改动已执行定向 eslint，后续变化仅上述 composable/test，已复查。`git diff --check` 通过。

Safari 本地实际验证：首页物流列在备注后、采购列表运单号点击弹窗、真实暂无轨迹反馈；上新监控有实际更新记录、产品监控真实采集后显示“部分更新”并保留未观测字段。本轮未跑完整视口矩阵。用户尚未要求正式交接，本轮累计 `pnpm quality` / `./mvnw clean verify` 留待迭代交接统一执行。

真实 Apify 联调：专用受限 Token 创建成功，两个运行均成功；商品返回 1 项（US$0.009），店铺 22 项（US$0.50）。随后本地队列另有 1 次店铺成功入库、4 次产品部分更新成功；最终预算台账 7 个运行均 SUCCEEDED，合计预留 US$1.0000（并非实际账单），达到当日上限后不再创建新运行；真实字段差异 `$` 和 `aboutProduct` 结构据此修正并补单测。直接联调的两次预留也已记入本地预算台账，防止漏算本日额度。未将业务目标、运行 ID、原始结果或令牌写入本记录。

## 本地运行与安全配置

- 数据库迁移前备份 `.local/backups/before-erp124-125-20261207/database.sql.gz`，gzip 校验及建表内容检查通过；旧运行脚本和 ERP-122 JAR 保留。未删除数据库或附件。
- tmux 仍为 `jiugeng-mvp`，后端 8080/mysql，前端 Vite 5173。新 JAR `.local/releases/backend/erp124-125-integrations-20261207/backend.jar`，SHA-256 `35c444551fe664f2158d36030dff2ac0fcabe682f2f53d3e10ac90feadafbc71`。
- 原 `.local/runtime/run-backend.sh` 增加外部配置文件读取；快递100及 Apify 受保护配置在 `.local/integrations.properties`，权限 0600、git ignored。Apify 专用 Token 有效至 2027-03-08 00:00 UTC；需到期前按授权更新，不能把过期错误伪装为空数据。
- 配置项：`erp.logistics.kuaidi100.customer` / `.key`；`erp.collection.apify.token` / `.enabled` / `.daily-limit-usd` / `.product-limit-usd` / `.store-limit-usd` / `.store-pages`。默认 Apify disabled，缺省日限额1、单商品0.03、单店铺0.50、最新3页。不要复制本地凭据到仓库或日志；未来发布由 PJM 另行安全配置生产运行环境。
- `curl --noproxy '*' --max-time 3 -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`；V115 本地应用成功，原业务数据保留。
- `.local/erp125-smoke/` 保存受保护联调诊断资料，仅供本机复核，不进入发布包。没有额外长期测试进程；正常本地采集服务继续运行。

## 后续交接

用户测试后如要求发布：先核实累计 ERP-122/123/124/125 工作区归属，集中执行受影响全量门禁；PJM 独立复核 exact SHA、部署配置/迁移备份和目标站点版本。不得以本地已启用或供应商接口成功代替线上已部署。待验：真实完整物流时间线、顺丰真实号码校验、不同视口与权限组合、Apify 长期稳定性/额度安排。生产端未配置、未发布。
