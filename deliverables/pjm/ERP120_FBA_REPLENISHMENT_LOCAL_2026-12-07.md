# ERP-120 FBA 备货计划本地实施记录

- Owner / 当前写入者：Codex；PJM 协调任务范围。
- 状态：本地实现，定向验证完成，待迭代统一验证；未提交、未合并、未发布、未业务验收。
- 日期：2026-12-07，Asia/Shanghai。

## 追加：建议数量、实际备货及图片导出（2026-12-07）

- 用户本轮修改已在同一独占写槽完成；分支及HEAD不变，ERP117/118/119累计修改完整保留，无无关变更、无暂存或提交。本轮未发布。
- 月数快捷按钮仅3/6个月，与输入框等高对齐，手动输入仍支持1–120个月。计算列改为“建议数量”；新增实际“备货数量”和选填“箱数”。首次完整填写月销/库存时带入建议数量，此后重新计算不覆盖实际数量，手动清空须补填后才能保存。实际数量参与列表汇总、需备货过滤及导出；箱数不猜测换算。复制清空库存、备货数量及箱数。
- 后端同时保存建议值/实际值/箱数和客户标签编码快照，复算建议值、校验整数及边界；旧JSON可读取且保留原数量。无数据库迁移新增。Excel同步增加建议/实际/箱数/标签字段。
- 新增 `ReplenishmentImageExport.vue`、`ui/replenishmentImageExport.ts` 及测试，通过有export权限的 `GET /{id}/image-data` 获取已保存快照。详情及列表更多操作可预览/导出；每图最多3项，单图PNG、多图ZIP。黄底标签栏、产品大图、红色数量/箱数/标签编码/备注；图片经既有鉴权原图接口加载，超时或失败保留占位并提示重试。Excel继续仅使用服务器已有缓存，两种图片读取策略不同。
- 本地后端更新为 `.local/releases/backend/erp120-quantities-image-20261207/backend.jar`；旧整合JAR及新目录 `previous-run-backend.sh` 保留。比较新旧迁移资源一致后使用原tmux/config重启，健康UP；未改数据库迁移历史或清除业务数据。前端5173热更新；临时5174检查后已停止。

定向验证（非累计发布全门禁）：

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| 后端根目录 | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw package -Dtest=ReplenishmentControllerTest` | 7项通过，BUILD SUCCESS；覆盖手工数量、零值、箱数边界、权限、旧快照、幂等及Excel值；日志 `.local/erp120-adjust-backend.log` |
| frontend | `pnpm exec vitest run src/components/ReplenishmentEditor.test.ts src/utils/replenishment.test.ts` | 11项通过 |
| frontend | `pnpm exec vitest run src/ui/replenishmentImageExport.test.ts` | 2项通过 |
| frontend | `pnpm exec vue-tsc --noEmit` | 通过 |
| frontend | `pnpm exec eslint src/api/replenishment.ts src/utils/replenishment* src/ui/replenishmentImageExport* src/components/Replenishment*.vue src/components/ReplenishmentEditor.test.ts src/views/ReplenishmentPlansView.vue --max-warnings=0` | 通过；最终重试按钮模板追加后单独lint再次通过 |
| 仓库根 | `node .local/erp120-adjust-ui.mjs` | 1440×1000合成场景通过：月份对齐、首次计算/手动保留、图片预览翻页及ZIP下载，无pageerror；导出预览和编辑截图人工检查 |
| 仓库根 | Python `zipfile` 检查 `.local/erp120-export-test.zip` | 2份PNG，全部PNG签名正确 |
| 仓库根 | `curl -fsS http://127.0.0.1:8080/actuator/health`、`git diff --check` | UP；通过 |

后端用独立H2，浏览器用合成接口夹具，未写持久业务测试记录；真实持久库完整CRUD、真实业务图片导出、完整门禁及视口矩阵留迭代交接统一验证。PRD已更新至v1.1（保留原文件名），UI标准增加本轮约定。

## 追加：统一本地基线并更新持久服务（2026-12-07 14:12）

用户明确要求与PJM协调统一基线并更新本地服务供测试。PJM确认Codex独占写槽，批准将应用提交 `d28181314cb33963d69041639bd99ace775e7c8b`（直接父提交为当前HEAD）完整83项差异三方整合到现工作树。分支/HEAD未变，没有提交、暂存、推送或生产操作。ERP117/118、119鉴权修复及120备货计划目前在同一份本地源树与运行包中。

- 整合前32个脏文件（含未跟踪）完整归档并逐文件SHA256复核，存于忽略目录 `.local/integration/erp120-20261207/`。三处冲突为角色权限测试、文档索引、交付总账，逐段保留双方内容；菜单/权限自动三方合并后复核。83个源提交文件全部存在，只有8个共享文件包含119/120累计差异，其他文件逐字节匹配源提交；原119/120独有文件保留。
- 迁移前完整MySQL gzip备份通过解压校验；旧JAR、启动脚本及运行配置保存在 `.local/backups/before-erp120-integrated-20261207/`（私密忽略目录，不得提交）。既有迁移SQL与旧JAR的100份SQL逐字节相同；数据库V112/V113已成功，未重跑旧开发清理脚本，未repair或改迁移历史。
- 干净构建后更新 `.local/releases/backend/erp120-integrated-20261207/backend.jar`，在原 `jiugeng-mvp:backend` 使用原 `.local/runtime/run-backend.sh` 启动。仅替换该脚本JAR路径，保留MySQL、附件、本地存储及禁用采集/清理的隔离配置；前端仍是原 `jiugeng-mvp:frontend` /5173 Vite，使用统一源树热更新。旧包及previous-run-backend.sh留存。
- `curl -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`；前端 `/fba/replenishment-plans` HTTP200。Flyway仅新增V114，V112/V113/V114成功值均1；ADMIN具备四个新权限。迁移前后36张客户/产品/辅料/采购/开发相关业务表按主键稳定导出SHA256一致。
- Safari既有本地管理员会话刷新后可直接打开备货计划，无需新建账号。真实接口列表、新建、客户商品读取及图片显示正常；填写合成数量100、120、80，默认6个月即时显示400；随后取消并放弃未保存测试输入，列表仍0条。此次持久库UI检查未写入测试计划；保存/重复提交/编辑/删除等行为覆盖于集成测试，不能表述为持久库完整CRUD验收。
- 可测试入口：`http://127.0.0.1:5173/fba/replenishment-plans`；菜单 FBA → 备货计划。浏览器保留在该列表。

本次必要集成验证（非发布全门禁）：

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| 后端根目录 | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw clean package -Dtest=ReplenishmentControllerTest,RoleControllerTest,IamSessionPoolTest,ApplicationModulesTest,CustomerOrderControllerTest,CustomerOrderMigrationTest,VisualDevelopmentTest` | 40通过，0失败/错误/跳过，BUILD SUCCESS；日志 `.local/erp120-integrated-backend.log` |
| frontend | `pnpm exec vue-tsc --noEmit` | 通过 |
| frontend | `pnpm exec vitest run src/components/ReplenishmentEditor.test.ts src/utils/replenishment.test.ts src/router/index.test.ts src/components/CustomerProductGroupTable.test.ts src/components/CustomerOrderEditor.test.ts src/views/VisualDevelopmentView.test.ts` | 6文件35项通过 |
| frontend | `pnpm build` | 通过；既有大于500kB分包提示仍在，本轮未调整打包策略 |
| 仓库根 | `git diff --check` | 通过 |

上述内容覆盖下方“持久服务未切换/等待统一基线”的早期状态。完整累计发布门禁、多视口及持久库完整CRUD/Excel实图验证仍留后续交接；当前只完成本地测试环境准备，未宣称合并、上线或业务验收。当前写槽仍属Codex，所有改动归属已授权ERP117/118/119/120累计本地整合。

## 授权与工作区

用户明确要求“直接在119版本生成PRD文档，并立马进行开发”。PJM 确认无并发写入者，分配 ERP-120，允许沿用 ERP-119 分支，保留原六项鉴权修复文件。未授权本轮发布。

- 路径：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`fix/ERP-119-auth-pool-exhaustion`
- 基线 / HEAD：`d352a902667f2970bb9e50668075ab02322d734e`
- 本轮提交：**未提交**；原 ERP-119 鉴权修复和恢复记录完整保留。
- 需求：[FBA 备货计划 PRD](../../docs/01-product/FBA_REPLENISHMENT_PLAN_PRD_v1.0.md)。
- Codex 保持工作区写入锁；下次会话必须重新检查工作区与所有权。本记录不是发布交接授权。

## 实现及文件归属

1. 前端 `frontend/src/views/ReplenishmentPlansView.vue`、`components/Replenishment{Editor,Detail,ProductPicker,ProductImage}.vue`、`api/replenishment.ts`、`utils/replenishment.ts`、`styles/replenishment.css`：FBA 新菜单、紧凑列表、客户/日期搜索、父体分组跨页多选、固定头尾编辑、实时计算、蓝色行备注、详情、历史分页、复制、删除、Excel 导出。列表仅返回首图与数量摘要，避免加载所有商品。
2. `frontend/src/router/{index.ts,meta.d.ts}`：入口和权限类型；`PurchaseLineRemarkEditor.vue` 只新增可选 placeholder，原采购默认文案不变。
3. 后端 customer 包 `Replenishment{Types,Service,Controller,Export}.java`：`/api/v1/fba/replenishment-plans` 的 CRUD、商品选择、重复批次提醒、分页历史、导出。商品批量展示通过公开 `ProductLookup` 边界，未依赖产品模块内部类。
4. catalogmedia 包 `CatalogExportImages` / `CatalogExportImageService`：只读取服务器快照引用的已存缩略图/已缓存外链图片；不请求外部源 URL。失败图片在 Excel 标明不可用。
5. `V114__fba_replenishment_plans.sql`：独立计划及商品索引表；仅 ADMIN 默认获得四个新权限。`PermissionCatalog.java`、`RoleControllerTest.java` 同步权限定义和精确授权回归。
6. 回归文件：`ReplenishmentControllerTest.java`、`frontend/src/utils/replenishment.test.ts`、`frontend/src/components/ReplenishmentEditor.test.ts`。
7. PRD、本记录、状态报告、接手指南、索引及交付物总账为 ERP-120 文档。原 `IamRepository.java`、`IamSessionPoolTest.java`、ERP119 恢复记录属于已授权累计迭代，不混作本次新增代码。

## 关键规则

- 数量 `max(0, 月销×月数−FBA−AWD)`；默认6个月；空值不当0；非负整数，范围和上限见 PRD。
- 前端立即计算，保存由后端复算；选择/输入不逐键调用计算接口。
- 复制保留月销和商品、清空两种库存；新建/复制验证客户和商品有效性；原计划名称、SKU、单位及输入快照保留。
- 无修改禁用保存；后端无实际差异不更新版本、不写变更历史。数据库客户锁及唯一请求标识控制重复新建；前端结果不确定时冻结输入并重用请求标识重试。
- 修改/删除检测版本，防止覆盖；删除软删除、保留新建幂等标识和审计。
- 不写实际库存，不自动建客户订单或采购单；不同单位合计分开展示。
- 界面复用 AccessDialog、统一未保存提示、DatePicker、CustomerSearchSelect、ListPagination、TableViewport 和备注编辑器。沿用32/40/36px密度变量；局部覆盖旧筛选规则对组合控件内部 `width:0` 的影响，不改变其他页面。

## 验证证据

本轮不是用户要求发布交接的节点，未重复执行完整门禁。以下均为本地定向检查，非生产或业务验收。

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| 后端根目录 | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw clean test -Dtest=ReplenishmentControllerTest` | 初次 clean 清除旧分支构建残留；首次权限用例使用不存在的 VIEWER 角色失败，已改为真实 SELECTION 角色，随后通过 |
| 后端根目录 | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw test -Dtest=ReplenishmentControllerTest,RoleControllerTest,ApplicationModulesTest` | 当时17项通过（功能4、角色12、模块边界1）；后续增加并发用例与摘要/历史断言 |
| 后端根目录 | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw test -Dtest=ReplenishmentControllerTest` | 最终5项通过，0失败；包含两线程同请求并发创建仅一条计划/审计，整数/空值/负数/混客户/重复/权限/快照/乐观锁/无变化/Excel数值与字符串/轻量列表/历史分页 |
| frontend | `pnpm exec vitest run src/components/ReplenishmentEditor.test.ts src/utils/replenishment.test.ts` | 2文件9项通过；自动计算、边界、复制清库存、分单位汇总、无修改禁用、双击防重、未知结果同key重试、未填库存拦截 |
| frontend | `pnpm exec vue-tsc --noEmit` | 通过 |
| frontend | `pnpm exec eslint src/api/replenishment.ts src/utils/replenishment.ts src/utils/replenishment.test.ts src/components/Replenishment*.vue src/components/ReplenishmentEditor.test.ts src/components/PurchaseLineRemarkEditor.vue src/views/ReplenishmentPlansView.vue src/router/meta.d.ts --max-warnings=0` | 通过；开发期间发现的模板属性顺序警告已修正 |
| 仓库根 | `node .local/erp120-ui-smoke.mjs` | 1440×1000合成数据浏览器场景通过：列表/详情/历史/选择商品/编辑/未填库存/双击/断网同key重试；无页面脚本错误 |
| 仓库根 | `LAYOUT_ONLY=1 node .local/erp120-ui-smoke.mjs` | 客户筛选输入宽度171px，修复旧规则导致47px压缩；截图人工核查 |
| 仓库根 | `git diff --check`、新增文档相对路径检查 | 通过 |

开发中输出留在 `.local/erp120-*`（忽略目录）；长期回归以已加入源树的测试为准，不把临时脚本/截图作为唯一证据。浏览器请求全部拦截到合成夹具，后端集成测试使用独立 H2 内存库，不代表与持久业务数据库联调通过。

## 未完成的集成与发布检查

- PJM 本轮只读协调确认 ERP-117/118 未合并/未发布；禁止将其直接混入当前脏分支。现有持久本地服务的历史记录包含 ERP-118 构建及 V112/V113，本次未替换它。
- 新增 V114 避开另一轮 V112/V113。**正式集成/发布前必须统一源代码和迁移顺序**；不能在旧源码上忽略缺失迁移、Flyway repair、删除迁移记录或直接覆盖现有持久库。
- 现有本地数据与线上服务未修改；未进行持久库迁移、服务重启或数据清理。
- 后续集成持久环境前由 PJM 确认完整基线，备份数据库并保留原运行产物，然后验证真实 MySQL 迁移及接口。
- 用户明确要求交接时集中执行累计 ERP-119/120 后端 `./mvnw clean verify`、前端 `pnpm quality`，以及宽/窄屏、长名称/图片加载、权限角色、实际 Excel 图片和持久环境端到端验证。
- 临时5174 Vite仅用于本轮合成浏览器检查，检查完成后停止；不占用原5173/8080服务。没有部署或发布等待任务。

## 收尾工作区核对

`git status --short`（2026-12-07）：原 ERP-119 + 本轮 ERP-120，无未归属改动，无已暂存文件。

```text
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/IamRepository.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/PermissionCatalog.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/RoleControllerTest.java
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M docs/INDEX.md
 M frontend/src/components/PurchaseLineRemarkEditor.vue
 M frontend/src/router/index.ts
 M frontend/src/router/meta.d.ts
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/CatalogExportImageService.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/CatalogExportImages.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentController.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentExport.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentService.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentTypes.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V114__fba_replenishment_plans.sql
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/ReplenishmentControllerTest.java
?? deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/IamSessionPoolTest.java
?? deliverables/pjm/ERP119_AUTH_POOL_RECOVERY_LOCAL_2026-12-04.md
?? deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md
?? docs/01-product/FBA_REPLENISHMENT_PLAN_PRD_v1.0.md
?? frontend/src/api/replenishment.ts
?? frontend/src/components/ReplenishmentDetail.vue
?? frontend/src/components/ReplenishmentEditor.test.ts
?? frontend/src/components/ReplenishmentEditor.vue
?? frontend/src/components/ReplenishmentProductImage.vue
?? frontend/src/components/ReplenishmentProductPicker.vue
?? frontend/src/styles/replenishment.css
?? frontend/src/utils/replenishment.test.ts
?? frontend/src/utils/replenishment.ts
?? frontend/src/views/ReplenishmentPlansView.vue
```
