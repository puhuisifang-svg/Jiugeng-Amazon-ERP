## ERP-127/128 已发布及配置验收完成（2026-12-08）

本节为最终状态；下方未提交、待发布、待配置及待验收文字均为阶段历史，不覆盖本节。

- 功能提交 `6c6682de80024efd6d523857d97f30baa5cb5059`，受保护 [PR #49](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/49) 已合入；应用 SHA `9026c2e0440f68dba93071c88eb770469d391721`。[Production 47991388701](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47991388701) 及实际 Deploy 步骤 success；postdeploy `ok:true, issues:[]`，两个公网 version.json 均HTTP200匹配。短信05:10:29 UTC accepted，仅代表受理，不代表手机送达，未重复发送。
- 精确候选新CLI预检通过；十工具已锁内备份安装，恢复目录 `/srv/jiugeng/recovery/erp127128-20261208T050246Z`。先暂存配置、保持旧进程不重启，再由新应用受控激活；无新增数据库迁移、未清除业务数据或预算台账。
- 独立云助手最终回执 `t-bj075fq9t1o7k74`，13:12:57 CST Exit0：SHA匹配、PID187860、HEALTH UP；文件及实际进程均为 Apify=true、daily=3、product=0.03、public=true。本地采集保持禁用，不自动充值。
- systemd单调时间换算激活时间为2026-12-08 05:09:53 UTC；最终SQL显式设置会话时区UTC。先前CST日期解析及本地MySQL时区混用的时间过滤统计无效，不用作新增付费证据，也不将显示的9条旧非PRODUCT运行当作新增。
- 来源迁移在首次调度tick完成，不是进程启动即刻完成：13:10:42尚未观察到迁移，13:11:55已完成；最终启用 PRODUCT/apify=9、STORE/public=30、WATCH_NOVELTY/public=430（店铺发现持续新增）。ENABLED_NONPRODUCT_APIFY=0；自激活起 NEW_NONPRODUCT_PAID_RUNS=0。
- 暂停计划数量保持：CANDIDATE/public=1，STORE/public=1，WATCH_NOVELTY/public=1539、apify=8。没有把暂停计划重新启用。当天预留US$0.9800保留，预留不等于供应商实际收费。
- 最终只读快照：激活后STORE/public成功3、重试1、运行1、排队25；WATCH/public排队430、CANDIDATE/public排队1。已验证来源切换和付费隔离，不宣称所有网页抓取成功；网页反爬、物流候选歧义及未执行生产OSS探针仍是既有边界。
- 主机配置与现场核验由授权协助会话在独占槽完成；PJM负责精确候选、受保护合并及发布闭环。本次仅追加脱敏文档，不因文档SHA变化重复应用部署或短信，不包含运单号码或凭据。

# ERP-127/128：物流识别与监控预算调整

- Owner / 当前写入者：Codex；PJM 已授予独占本地写槽，线上只读诊断已结束。
- 状态：正式发布交接，累计完整门禁通过；未提交／未合并／未发布。用户已授权PJM提交main并部署，配置须同步，见文末正式交接。
- 更新时间：2026-12-08，Asia/Shanghai；审批人：PJM 待复核。

## 授权、范围与基线

用户要求修复两家承运商查不到轨迹/反复选公司，管理运单按单号识别；上新监控恢复原网页采集，Apify 优先保障产品监控。用户已充值并明确批准每日 US$3、商品单次 US$0.03，不自动充值。实施阶段未修改生产；随后用户明确授权PJM提交main并部署，包括每日3美元及上新配置。

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`feature/ERP-127-128-tracking-monitoring`
- 基线：`878c1400ead7973d93e80d29d7f6c05bcaedba77`，开始时干净。
- 提交：全部未提交；当前文件均属于 ERP-127/128，无其他任务改动。下次进入必须重新确认写槽，不能把本记录当永久授权。
- 实施顺序：只读核实真实物流/账单 → 识别交互及监控来源分流 → 配置契约与回归 → 本地更新和记录。

## 调查结论

1. 快递100可以返回两条用户运单的轨迹，分别6条和4条；系统缺少“一米滴答/壹米滴答”“安能”别名，未知承运商被本地白名单提前拦截。第二条签名请求不传承运商也返回了安能的真实轨迹。原始单号、轨迹和联系信息不进入仓库。
2. 独立自动识别接口返回601，但同一配置的签名物流查询成功；不能据此断言所有密钥失效。新实现先识别候选，识别无结果/未开通时回退签名查询；独立识别单候选可带入并标注猜测；仅凭单号查出的轨迹仍可能撞号，只给候选待确认，不能当作已验证公司。多个猜测不替用户选择。
3. 2026-12-08 10:56只读快照：UTC当日预留 US$0.98，供应商运行累计实际计费约 US$0.3736。店铺及新品详情预留0.74、实际约0.3128；产品预留0.24、实际0.0608。主要拦截为共享日预算预留耗尽，不证明账户余额为零。正在运行的计费可继续变化，此为时间点快照，不是最终账单。
4. 生产网页来源开关为false，单换代码不足以恢复上新监控。未来发布必须同时供应public=true和daily=3，并在新进程核对；当前线上仍是原配置。
5. 只读云助手 `t-bj075fe4qh1cw00` Exit0（14秒），`t-bj075ff3di3h62o` Exit0（1秒）；前者只读库及供应商GET运行费用，后者只打印网页开关布尔值。无付费Apify启动、配置/库修改或生产重启。脱敏汇总仅留忽略目录 `.local/erp127128/diagnosis.txt`。

## 实现与文件

- `purchase/Kuaidi100Tracking.java`：别名补齐、未知公司按单号查询、显式auto纠正、供应商实际公司显示、猜测候选/签名回退、识别缓存及并发合并；号码/手机号/编码校验和脱敏失败保留。
- `purchase/PurchaseTrackingController.java`：新增有采购写权限及订单存在校验的识别端点；轨迹查询原订单归属及读权限保持。
- `frontend/src/components/ShipmentCarrierFields.vue`、`PurchaseShipmentsDialog.vue`、`PurchaseTrackingDialog.vue`、`api/purchaseManagement.ts`：输入运单离焦识别、手动识别/候选、手工值保护和过期响应丢弃；采购及首页继续共用物流详情。
- `collection/ApifyAdapter.java` / `CollectionService.java`：Apify只接受PRODUCT，禁止STORE/WATCH_NOVELTY付费调用；旧启用计划切回public并版本隔离旧任务，暂停计划不启用；新领任务优先产品。历史业务结果及付费运行台账保留。
- `collection/ApifyRuns.java`、`useCollectionStatus.ts`、`PublicCollectionStatus.vue`：明确“预算预留”而非账户余额，按来源支持的kind判断可用性。
- `scripts/production/provider_config.py`、`infra/production/provider-requirements.json` / `backend.env.example` / `README.md`：daily最大3、单次仍0.03，新增public开关文件/运行检查；policy要求Apify和public均启用，新工具兼容旧两供应商policy回滚。正式上线顺序见生产说明 ERP-127/128 节。
- 对应Java/Vitest/Python回归覆盖请求权限、识别/别名/候选/重复及过期请求、手工值、来源迁移/禁用/任务优先、预算边界、真实构造器环境绑定。

## 验证（2026-12-08）

后端目录 `deliverables/backend/sprint-0/jiugeng-erp-backend`：

- `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=Kuaidi100TrackingTest,PurchaseControllerTest,CollectionServiceTest,ApifyAdapterTest test`：退出0。
- 后续补充配置/缓存/调度回归：`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=Kuaidi100TrackingTest,CollectionServiceTest,ApifyAdapterTest,ProviderEnvironmentTest test`：退出0。
- 最终五类合计61项：Kuaidi100Tracking7、PurchaseController31、CollectionService17、ApifyAdapter5、ProviderEnvironment1，零失败/跳过。PurchaseController结果未被后续文件改动失效。
- `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -DskipTests package`：退出0，仅本地打包，不替代完整门禁。

前端目录 `frontend`：

- `pnpm exec vitest run src/components/ShipmentCarrierFields.test.ts src/components/PurchaseTrackingDialog.test.ts src/components/PurchaseShipmentsDialog.test.ts src/composables/useCollectionStatus.test.ts src/views/ProductMonitoringProgress.test.ts`：5文件28项通过。
- `pnpm exec vue-tsc --noEmit`：退出0。
- `pnpm exec eslint src/components/ShipmentCarrierFields.vue src/components/ShipmentCarrierFields.test.ts src/components/PurchaseTrackingDialog.vue src/components/PurchaseTrackingDialog.test.ts src/components/PurchaseShipmentsDialog.vue src/components/PublicCollectionStatus.vue src/composables/useCollectionStatus.ts src/composables/useCollectionStatus.test.ts src/views/ProductMonitoringProgress.test.ts src/api/purchaseManagement.ts --max-warnings=0`：退出0；格式自动修正仅触及本轮文件。

发布工具目录 `scripts/production`：

- `python3 -m unittest test_provider_config test_release_checks test_release_efficiency`：43项通过，包括3合法、3.001拒绝、单次0.031拒绝、public关闭/未加载拒绝和旧policy兼容。

补充真实页面联调发现：单号自动查询的返回公司可能与已知公司不同，因此补充 `autoFill` 区分独立识别和号码查询候选、英文承运商代码的中文显示，以及号码查询的核对提示。`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=Kuaidi100TrackingTest package` 最终7项通过并重新打包；前端5文件28项通过。Safari在本地采购管理打开登记运单，字段无重叠，手工测试输入未保存并已明确放弃。

## 本地运行与验收边界

本地使用 `.local/releases/backend/erp127128-tracking-monitoring-20261208-final/backend.jar`，原jar与启动脚本/私有配置备份保留。仍为 tmux `jiugeng-mvp`、MySQL/8080、Vite/5173；没有新增迁移，启动确认无需迁移，health=UP。仅本地私有daily配置改3，Apify和public自动采集仍禁用，防止复制的业务数据自动发起采集/多环境分别扣费。未清空任何数据或上传文件。

待用户要求交接：累计后端 `./mvnw clean verify`、前端 `pnpm quality`、完整发布工具门禁、相关浏览器验收；随后PJM接管提交/合并/部署。不得把定向通过写成已全量测试或已上线。

## 风险与后续

- 网页来源恢复不保证亚马逊不会限流或反爬；失败保留原基线，不回退付费上新。
- 独立识别属于猜测；需手机号/多候选/无轨迹时仍允许补充信息，不能保证所有物流只凭单号可查。
- 日预算是UTC窗口最大预留，不等于实际收费；不自动退回未知启动的预留，不删除台账“解额度”。
- 产品在下一次领任务时优先，不能打断已执行中的长店铺网页抓取。
- 正式发布先安装审定主机工具、供应新配置，再对精确候选预检/部署；不可先用旧程序重启加载US$3。应用回滚必须同步还原旧预算/开关，详见生产说明。
- 当前线上未改，尚未生产业务验收；后续必须以实际部署步骤、版本和新配置运行回执分别确认。


## 最终本地复核

Safari最终版本：管理运单填写用户指定安能单号，返回安能物流候选，未擅自填入；点击候选后填入中文公司。取消并确认放弃后，原订单仍未登记运单，未保存业务变更。一米滴答已按正确代码返回6条轨迹；纯单号匹配的歧义已通过候选确认和核对提示处理。此浏览器检查针对当前桌面布局，完整视口矩阵待统一验收。

最终 `git diff --check` 通过；本记录在状态、接手指南、交付总账中的链接均存在。`git status --short` 中29个文件全属本任务，未暂存他人文件。完整门禁仍待迭代交接；本地health UP不等于生产已变更。


## 正式发布交接（2026-12-08 11:29 CST）

用户已要求提交远端main并部署，特别指定每日US$3及上新监控配置同步。PJM已确认发布责任，Codex正式交接消息后释放本地写槽；PJM重新核对工作区并接管提交、受保护合并、生产发布和最终回执。Codex不轮询发布。前文“待授权／完整门禁待执行”均为阶段历史，以本节为准。

### 完整门禁与界面验收

- 后端目录：`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw clean verify`，退出0，BUILD SUCCESS，90秒；共508项，507通过、1跳过、0失败/错误。跳过项为`OssConnectivityTest.privateV4UploadDownloadAndCleanup`，缺少专用`ERP_OSS_PROBE`环境开关；本轮未改OSS，无真实上传探测。
- 前端目录：`pnpm quality`，退出0；全仓ESLint、185文件898测试、vue-tsc和Vite构建通过。保留已有PDF大chunk提示，不属于失败。
- 发布工具目录：`python3 -m unittest discover -p 'test_*.py'`，退出0，64项通过。
- Safari本地管理运单：1280×800、768×800、390×800检查。发现390宽度下fieldset最小宽度撑出识别按钮，已在本组件约束表单/fieldset/子项min-width=0，让表格独立滚动；390修复后识别、取消、保存完整可见，未保存任何业务修改，已退出响应式模式并回到原列表。
- 最后仅上述CSS变化，前端补跑`pnpm exec eslint src/components/PurchaseShipmentsDialog.vue --max-warnings=0 && pnpm build`退出0；业务逻辑和依赖未变，复用898项结果。后台和工具文件未再改，复用完整门禁。
- `git diff --check`通过；文档链接/路径检查通过。无导入契约修改，不运行导入门禁。

### 发布前置与上线验收（PJM负责）

1. 独立复核本分支、完整diff和29项文件归属。当前仍全部未提交，基线`878c1400ead7973d93e80d29d7f6c05bcaedba77`。下方清单是交接时状态，不能作为后续永久写槽授权。
2. 按[生产说明](../../infra/production/README.md#erp-127128-tracking-and-product-only-paid-collection)先在独占部署锁内备份并安装精确候选的完整10项主机工具，保留旧工具和env。旧主机工具无法检查新policy与3美元上限，不能跳过此步。
3. 同次发布供应`ERP_COLLECTION_APIFY_ENABLED=true`、`ERP_COLLECTION_APIFY_DAILY_LIMIT_USD=3`、`ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD=0.03`、`ERP_COLLECTION_AMAZON_ENABLED=true`；保留凭据及其他私有配置。禁止扩大预算后重启旧应用；随新应用一次受控激活。应用回滚须同步恢复旧daily=1/public=false配置，台账不清空。
4. 精确候选预检通过后按既有PR/main发布流程执行。新进程必须验证上述4个实际值（仅校验上限合法还不等于值已为3）、文件与进程一致；Apify仅PRODUCT，STORE/WATCH_NOVELTY使用public，原暂停计划保持暂停，新应用激活后不再产生非PRODUCT付费预留。本地采集继续禁用。
5. 发布完成向用户明确回报main/应用完整SHA、实际Deploy步骤、目标ERP入口`/version.json`一致、健康和上述配置验收结果；失败也须明确原因和下一步，不以工作流启动代替成功。短信按既有成功校验后一次发送规则，受理不等于送达。

实现/本地验证已完成；合并、部署、线上业务验收均待PJM实际确认。网页来源仍可能受亚马逊反爬影响，物流猜测不能保证唯一；这两项属于外部能力边界，不启用付费上新兜底。无新增数据库迁移，不清理业务数据。

### 交接文件状态

以下29项均属于ERP-127/128，无无关变更、暂存项或新提交：

```text
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyAdapter.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyRuns.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionService.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/purchase/Kuaidi100Tracking.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/purchase/PurchaseTrackingController.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/ApifyAdapterTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/CollectionServiceTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/collection/ProviderEnvironmentTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/purchase/Kuaidi100TrackingTest.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/purchase/PurchaseControllerTest.java
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M frontend/src/api/purchaseManagement.ts
 M frontend/src/components/PublicCollectionStatus.vue
 M frontend/src/components/PurchaseShipmentsDialog.vue
 M frontend/src/components/PurchaseTrackingDialog.test.ts
 M frontend/src/components/PurchaseTrackingDialog.vue
 M frontend/src/composables/useCollectionStatus.test.ts
 M frontend/src/composables/useCollectionStatus.ts
 M frontend/src/views/ProductMonitoringProgress.test.ts
 M infra/production/README.md
 M infra/production/backend.env.example
 M infra/production/provider-requirements.json
 M scripts/production/provider_config.py
 M scripts/production/test_provider_config.py
?? deliverables/pjm/ERP127_128_TRACKING_MONITORING_LOCAL_2026-12-08.md
?? frontend/src/components/ShipmentCarrierFields.test.ts
?? frontend/src/components/ShipmentCarrierFields.vue
```
