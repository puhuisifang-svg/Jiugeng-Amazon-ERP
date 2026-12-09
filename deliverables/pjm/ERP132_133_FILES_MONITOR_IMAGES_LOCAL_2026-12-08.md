# ERP-132 / ERP-133 本地修改记录

- PJM 独占写槽授权；分支 `fix/ERP-132-133-files-monitor-images`，基线 `85d13ba2422f36afaa8940e4050d2a90034a0147`。
- 状态：本地实现、未提交、未发布。本轮没有生产配置/数据修改，没有触发新的 Apify 付费任务。

## 范围与方案

1. ERP-132：共享 ShipmentDocuments 中已上传的商品标签、外箱标签、说明书文件名绿色 `#21834a`、700字重，悬停浅绿；覆盖首页及管理页今日/待发货。未上传、加载和错误文字不变；预览打印与权限不变。
2. ERP-133：先检查采集映射、页面请求和镜像缓存，定位后仅调整镜像首次调度时间及未启动记录恢复，补充回归测试。

## 只读调查证据

- 既有 Apify 联调结果含11个 imageUrls；适配器会保存主图字段。本次未重新抓取或扣费。
- 线上 Safari 产品监控可复现 external 缩略图接口连续503；resolve有返回，并非缺少图片地址或图片读取403。
- 2026-12-08 15:40 CST 云助手只读核验：12个监控目标均有亚马逊图片地址；6个镜像ready，6个无original/checked/content_sha且failure_count=0。抽查3个源站图片均HTTP200 JPEG，约0.3–0.5秒。
- 15:42 CST 只读时间核验：实际进程 JDBC serverTimezone=UTC；MySQL会话/全局时区SYSTEM，NOW比UTC_TIMESTAMP快8小时。248个未启动镜像按DB当前时间已到期，但按应用UTC参数尚未到期（剩余约182–464分钟）。监控6个未生成镜像符合相同情况。
- 原注册SQL依赖DB CURRENT_TIMESTAMP，refresh到期查询使用应用Instant，造成新图片最多约8小时的首次同步延迟。源站、Apify图片映射及本地7个已缓存监控图未复现内容缺失。
- 一次只读时间脚本因粘贴NUL导致empty separator退出；改为chr(0)后成功。未执行任何生产UPDATE、部署或重启。未输出凭据、完整配置或业务明细。

## 修复边界

- ExternalImageService.register 显式传入应用Instant用于next_check_at和last_accessed_at，与refresh到期判断同口径。
- 旧记录再次resolve/扫描注册时，仅恢复 original/checked为空、failure_count=0、未来到期且无有效租约的记录；原图、失败退避和活动租约保持。源权限检查和SSRF防护保持（此处仅调度修复）。
- 不更改数据库全局时区或历史业务时间；无迁移、无新依赖、不改监控来源/预算。

## 验证与待办

- 后端：`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -Dtest=ImageDeliveryTest,ApifyAdapterTest,ExternalImageFetcherTest test`：17项通过，0失败。覆盖8小时延后恢复、生成缩略图、成功缓存保留、失败退避和活动租约不被绕过，以及既有鉴权/SSRF测试。日志 `/tmp/erp132-133-image-tests.log`。
- 增加Apify主图映射断言后，`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -Dtest=ApifyAdapterTest test`：5项通过，日志 `/tmp/erp133-apify-image-check.log`。
- `git diff --check` 通过。纯颜色调整不新增镜像实现的测试；浏览器样式验收、完整前后端门禁在用户请求交接时统一执行。
- 尚未部署，不能宣称线上6个受影响镜像已恢复。发布后需PJM检查原失败目标缩略图200和大图可见；不需要重跑付费采集。

## 本地运行更新

- `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -DskipTests package`：BUILD SUCCESS，日志 `/tmp/erp133-package.log`。
- 新包 `.local/releases/backend/erp133-monitor-images-20261208/backend.jar` 已通过既有 `.local/runtime/run-backend.sh` 在 `jiugeng-mvp:0.0` 启动；旧包与旧启动脚本保留，无数据库迁移。
- `curl --fail --silent http://127.0.0.1:8080/actuator/health`：`{"status":"UP"}`；`http://127.0.0.1:5173/`：HTTP200。MySQL、上传文件、配置及本地采集禁用状态保持。


## ERP-134 / ERP-135 同轮追加（2026-12-09）

PJM确认两项并入本轮，Codex继续独占写槽，分支/基线不变；全部未提交、未发布，未切分支。

### 实施方案及结果

- ERP-134：首页待发货/今日发货按订单ID、发货日、显示的最晚日期分组，每组日期单元格rowspan，日期下只显示一次订单链接。今日发货新增日期列；无绑定订单的历史明细不合并，不同订单即使日期相同也不合并，同订单不同发货日期/最晚日期分组显示。组按服务端结果首次出现排序（最新明细所在组在前），组内保留原顺序；保留前10条截断提示、每项勾选/发货/转入及文件预览。使用独立tbody及组间边界，不修改服务端数量和业务记录。
- ERP-135：Apify产品结果保存去重且有序的有效HTTPS图片数组，首图字段保留兼容；监控校验、JSON快照、次图变更对比、受控图片扫描/授权均支持imageUrls。单次最多100张，超出明确拒绝，不静默截断。部分观测缺少图片时保留原图库；无效快照/乱序观测不覆盖基线。
- 列表保留原64×72封面尺寸，加图片张数，点击可上一张/下一张；详情展示全部112×112缩略图，历史多图变化也可查看。复用鉴权图片加载、缓存/并发、失败重试及统一预览弹窗；只打开的图片加载原图，缩略图沿用懒加载。单图历史/无图兼容。
- 历史数据库仅存首图，旧版本丢弃的副图不会自动出现；等待下次正常采集，不伪造历史图库。本轮未触发额外付费采集，未修改每日预算/来源/私有配置，无新增迁移。

### 验证

- 前端修改文件执行 `pnpm exec eslint src/components/MonitorImageGallery.vue src/components/MonitorImageGallery.test.ts src/components/ProductMonitorDetail.vue src/components/DashboardShipmentRow.vue src/components/DashboardShipmentRow.test.ts src/views/DashboardView.vue src/views/ProductMonitoringView.vue src/views/DashboardFormalView.test.ts src/utils/homeShipmentGroups.ts src/utils/homeShipmentGroups.test.ts src/utils/monitorImages.ts src/api/monitoring.ts --fix`（补测试后追加 `pnpm exec eslint src/components/MonitorImageGallery.vue src/components/MonitorImageGallery.test.ts src/components/DashboardShipmentRow.test.ts src/components/ProductMonitorDetail.test.ts --fix`）：通过；`pnpm exec vue-tsc --noEmit`：通过。首次类型检查指出测试夹具字段缺失及可空数组索引，补全类型后通过。
- 前端目录：`pnpm exec vitest run src/utils/homeShipmentGroups.test.ts src/components/DashboardShipmentRow.test.ts src/views/DashboardFormalView.test.ts src/components/MonitorImageGallery.test.ts src/components/ProductMonitorDetail.test.ts src/views/ProductMonitoringView.test.ts`：6文件25项通过，日志 `/tmp/erp134135-front.log`。
- 后端目录：`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -Dtest=ApifyAdapterTest,MonitoringControllerTest,ImageDeliveryTest test`：28项通过、0失败，日志 `/tmp/erp134135-back.log`。测试覆盖有效副图入库/去重、缺图部分观测保留、次图变化历史、无效及乱序保护、图库URL授权与非相关权限拒绝；含ERP-133调度回归。
- `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -DskipTests package`：BUILD SUCCESS，日志 `/tmp/erp135-package.log`。
- 待本轮用户请求交接时统一执行完整前后端门禁及桌面/窄屏/手机UI验收；本次定向检查不等于完整门禁或浏览器验收。没有线上发布操作。

- 本地 `jiugeng-mvp:0.0` 已启动新包，进程路径核实为ERP-135；`curl --fail --silent http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`，Vite5173 HTTP200。无迁移，旧包/脚本保留；仅本地服务重启。


## ERP-136 / ERP-137 同轮追加（2026-12-09）

PJM已分配ERP-136客户地址、ERP-137外箱标签；两项并入ERP-132–135本地迭代，Codex独占写槽，PJM不并行编辑/测试/重启。分支 `fix/ERP-132-133-files-monitor-images`、基线 `85d13ba2422f36afaa8940e4050d2a90034a0147` 不变；全部未提交，无发布授权。

### 方案与实施

- ERP-136：客户地址移除按钮采用白底红字边框、固定紧凑高度，地址操作区允许换行。客户订单收货区新增“新增收货地址”，复用AddressRecognition与AccessDialog；保存到当前客户地址簿并立即选用，保留订单商品/数量。无customers.write权限不展示按钮，停用客户不可添加；关闭未保存表单有保护。
- 新增 `POST /api/v1/customers/{id}/addresses`，仅追加地址，不用整份客户资料覆盖旧版本；客户行锁保护，首项默认/显式切换默认，长度/电话/数量上限校验。相同联系人、电话、地址重试不重复追加、不重复审计；更新客户版本，旧编辑表单仍受乐观锁保护。审计action为CUSTOMER_ADDRESS_ADD。
- ERP-137：外箱标草稿读取OrderFulfillment发货安排快照的收货人、地址、合同/客户订单号；无外部引用时回退内部订单号。无订单绑定的手工发货读取客户默认地址。前端历史非空人工值优先，空历史不会挡住新默认；识别省市/直辖市为简写地点，不能识别则使用模板地点或留空供用户补充，不把整段街道写入简称。切模板不覆盖已有手工/订单地点。
- `LabelService.generate` 同一事务保存整批历史及各发货记录的外箱标签附件。`LabelPdf.split` 从已生成PDF按各记录实际页数拆分；`ShipmentGeneratedDocuments` 公开模块边界校验商品身份并写入既有附件表和私有存储，文件ID由exportId+shipmentId确定，原requestKey防重保留。跨客户批量导出不会把整批PDF关联给每个订单。
- 前端确认成功立即通知对应ShipmentFiles刷新，无整页刷新/轮询。列表复用现有鉴权预览与打印。下载失败与生成失败分开提示；结果未知时冻结原请求并按原requestKey重试，防止重复导出。新行为只用于之后确认生成的标签；旧导出历史仍可下载，不自动回填旧附件。
- 无数据库迁移、无新生产配置、无付费采集。本地持久业务数据未清理；对象存储写入沿用现有机制，数据库事务回滚时可能留下未关联对象（不会展示），未扩展为分布式事务或对象回收项目。

### 主要文件

- 前端：CustomerManagementView.vue、CustomerOrderEditor.vue、新CustomerAddressDialog.vue、CartonLabelExport.vue、ShipmentFiles.vue、api/customers.ts、api/cartonLabels.ts、新utils/shortDestination.ts与shipmentDocuments.ts及相关测试。
- 后端：CustomerController/CustomerService、新CustomerShippingAddressLookup、LabelTypes/LabelService/LabelPdf、新dashboard/ShipmentGeneratedDocuments及CustomerControllerTest/LabelControllerTest。

### 本次定向验证

- 前端目录：`pnpm exec eslint src/components/CustomerAddressDialog.vue src/components/CustomerOrderEditor.vue src/components/CartonLabelExport.vue src/components/ShipmentFiles.vue src/views/CustomerManagementView.vue src/utils/shortDestination.ts src/utils/shipmentDocuments.ts src/api/customers.ts src/api/cartonLabels.ts --fix` 通过；补测试后 `pnpm exec eslint src/components/CustomerAddressDialog.test.ts src/components/CustomerOrderEditor.test.ts src/components/CartonLabelExport.test.ts src/components/ShipmentFiles.test.ts src/utils/shortDestination.test.ts --fix` 通过。
- `pnpm exec vue-tsc --noEmit` 通过。
- `pnpm exec vitest run src/components/CustomerAddressDialog.test.ts src/components/CustomerOrderEditor.test.ts src/components/CartonLabelExport.test.ts src/components/ShipmentFiles.test.ts src/utils/shortDestination.test.ts`：5文件29项通过，日志 `/tmp/erp136-137-frontend-tests.log`。覆盖订单商品保留、地址保存失败/双击、空历史自动带出、切模板不覆盖、未知结果原请求重试、下载失败仍通知文件列表刷新、地区简称。
- 后端目录：`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q '-Dtest=CustomerControllerTest#appendAddressPreservesCustomerFieldsDefaultsAndIsRetrySafe+addressBookPreservesLegacyAndValidatesDefaultsAndVersions,LabelControllerTest,ApplicationModulesTest' test`：11项通过（客户2、标签8、模块1），日志 `/tmp/erp136-137-backend-tests.log`。首次模块检查指出新增字段注入，改为构造器后同命令重跑通过。覆盖权限、默认地址/重复请求、发货安排优先、每发货PDF页数/内容/嵌入字体/越权下载、单页与按箱混合、历史不可变。
- `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -DskipTests package` 成功，日志 `/tmp/erp137-package.log`。
- Safari本地界面针对已报告样式问题检查：客户地址移除按钮无拉伸、红字白底；订单可打开独立地址弹窗，底部操作完整可见，Esc只关闭子弹窗。未保存测试表单，未新增客户/地址/订单。此项不是全尺寸验收或物理打印验收。
- `git diff --check` 通过；当前变更均为PJM确认的ERP-132–137同轮修改，未暂存无关文件。
- 待用户请求交接时执行累计前后端完整门禁、多尺寸UI验收、生成后实际浏览器打印链路检查；不把本次定向检查描述为完整门禁通过。

### 本地服务更新结果

- 新包 `.local/releases/backend/erp137-address-carton-label-20261209/backend.jar`；同目录保留previous-run-backend.sh，ERP-135旧包保留。启动脚本仅替换jar路径，原配置/数据库/上传文件与采集禁用状态不变。
- `tmux send-keys -t jiugeng-mvp:0.0 C-c` 后确认旧进程退出、8080无监听，再 `tmux respawn-pane -t jiugeng-mvp:0.0 .local/runtime/run-backend.sh`。
- `curl --fail --silent --max-time 5 http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`，Vite5173 HTTP200；通过8080监听PID的命令核实运行ERP-137新jar。无迁移；仅本地重启，未提交/推送/部署。
