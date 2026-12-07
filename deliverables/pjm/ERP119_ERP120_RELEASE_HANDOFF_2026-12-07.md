# ERP-119 / ERP-120 累计发布交接（保留 ERP-117 / ERP-118）

- Owner：PJM；本地检查与交接：Codex。
- 日期：2026-12-07，Asia/Shanghai。
- 状态：本地完整门禁通过；用户已授权提交远端 main 并部署；提交、合并、部署、业务验收尚未核实。
- 正式交接消息送达后，Codex释放独占写槽，由PJM独占后续提交/合并/CI/CD、生产部署及结果核验。Codex不轮询发布。本文件不是上线成功记录。

## 授权与工作区

用户本轮明确要求“与项目经理交接，把修改内容提交远端main，并部署线上”。

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`。
- 分支：`fix/ERP-119-auth-pool-exhaustion`。
- HEAD：`d352a902667f2970bb9e50668075ab02322d734e`。
- 本轮代码：**未提交、未暂存**。完整树已包含源提交 `d28181314cb33963d69041639bd99ace775e7c8b` 的ERP117/118应用差异及ERP119/120累计修改；不要重复应用该提交，也不要直接以HEAD替换当前工作树。
- PJM此前已确认沿用当前分支、Codex独占，并将采购多商品完整展示归属ERP120同轮。工作区无无关改动；115项变更/新增文件（含本交接），全部属于上述累计范围。`.local/` 的日志、截图、备份、私密配置均忽略，不得暂存。

## 已完成范围

1. ERP117新品开发视觉化与ERP118客户商品父子体、批量下单、创建即确认订单/地址选填/菜单移动完整保留；详细行为及既有验收见[前轮交接](ERP117_ERP118_RELEASE_HANDOFF_2026-12-02.md)。
2. ERP119鉴权连接池根因修复：会话RowMapper释放查询连接后再读取权限，不在占用连接期间嵌套借连接；没有权限缓存。单连接池、并发及实时撤权测试纳入本次全门禁。见[排障记录](ERP119_AUTH_POOL_RECOVERY_LOCAL_2026-12-04.md)。
3. ERP120新增FBA备货计划：客户商品选择、按批次保存、默认6个月、建议数量实时计算；可编辑实际备货数量和箱数，首次带入建议，此后保留人工值。列表汇总与导出使用实际数量；复制清库存/实际数量/箱数；权限、乐观锁、幂等、无变化不记历史保留。
4. 备货图片导出：列表更多操作及详情入口；黄色标签栏、产品大图、红色实际数量/箱数/客户标签编码/备注。每张3项、PNG/多图ZIP，失败图片保留占位并提示；Excel同步建议/实际/箱数/标签字段。新后端image-data接口校验export权限。
5. 采购管理及首页采购待接收默认完整显示全部商品，取消2项截断/展开提示，合并单元格覆盖全部商品行；商品/数量/备注分隔线延续，首页整单备注留在末项。

ERP120需求与实施：[PRD v1.1（文件名保留）](../../docs/01-product/FBA_REPLENISHMENT_PLAN_PRD_v1.0.md)、[实施及本地运行记录](ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。

## 统一验证结果

所有检查针对同一累计源树，应用代码在检查后未变化，后续仅维护交接文档。

| 工作目录 | 完整命令/检查 | 结果及证据 |
| --- | --- | --- |
| `frontend` | `pnpm quality` | lint、183文件879项测试、类型检查、Vite生产构建全部通过；`.local/erp120-release-frontend.log`。现有PDF分包大于500kB提示保留，用户要求暂不修改打包策略 |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw clean verify` | BUILD SUCCESS，484项：483通过、1跳过、0失败/错误；1分28秒，18:28:49结束；`.local/erp120-release-backend.log` |
| `frontend` | `pnpm exec playwright test` | 20场景全部通过，23.1秒；覆盖1280/800/360宽度的既有商品、采购辅料、PDF、报关等回归；`.local/erp120-release-e2e.log` |
| 仓库根 | `node .local/erp120-release-ui.mjs` | 1280×800、800×600、360×780分别检查备货列表/编辑、采购管理、首页待接收；9组通过，页面无横向溢出、保存按钮可达、5项商品全显及正确rowspan/逐项备注、末项整单备注；无pageerror，代表截图人工检查 |
| 仓库根 | `node .local/erp120-adjust-ui.mjs` | PNG三列及分页、4项ZIP、月份控件对齐、手工备货值保留，通过；`.local/erp120-release-image.log` |
| 仓库根 | Python `zipfile` 打开 `.local/erp120-export-test.zip` 并检查签名 | 两份PNG、均有正确PNG签名 |
| 仓库根 | `curl -fsS --max-time 5 http://127.0.0.1:8080/actuator/health` | UP，保留现有持久服务 |
| 仓库根 | `git diff --check`、本交接及索引相对链接检查 | 通过，无无关暂存内容 |

跳过：`OssConnectivityTest.privateV4UploadDownloadAndCleanup` 因未设置 `ERP_OSS_PROBE`，不能据本轮宣称生产OSS连通/大文件上传已验收。

日志已知项：仅验证mysql密码configtree的 `MysqlProfileSecretConfigurationTest` 明确关闭Flyway、使用空H2库，启动全应用时开发上传过期定时任务记录一次缺少 `development_file` 的SQL异常；该测试与全门禁均通过，正常运行库已迁移V112/V114。此为隔离配置测试中的调度噪声，未修改应用代码或隐藏日志；生产发布仍必须确认迁移成功后健康。

之前ERP117/118的未受此次代码影响的专用UI/大数据合成验证可复用DEL-062记录；本次20场景已在最终累计构建重跑。导入契约未变化，不运行其独立门禁。

## 本地服务与数据边界

- 保留 `tmux jiugeng-mvp` 的8080后端、5173前端；后端运行 `.local/releases/backend/erp120-quantities-image-20261207/backend.jar`，前端热更新当前源树。本轮门禁使用独立H2/合成浏览器接口，没有清空或写入持久业务数据。
- 先前统一本地基线时已备份完整MySQL/旧JAR/配置，并仅应用V114；36张既有业务表摘要一致，详情见ERP120记录。最近数量/图片调整没有新迁移。
- 临时5174 Vite和Playwright4188检查服务已停止后交接。保留 `.local/` 证据，不含在发布包中。

## PJM发布执行要求

1. 接管前复核上述分支、HEAD、完整未提交树和最新远端，按受保护分支/PR流程提交合入main；独立记录最终完整SHA。ERP117/118已在树内，不重复覆盖合并。提交全量业务源文件与文档，排除`.local/`、运行配置、业务数据和上传原件。
2. 先确认生产实际已有迁移与当前版本，备份数据库及文件存储，保留上一运行包。V112/V113/V114必须与累计代码匹配；不可repair、删除迁移历史或复制本地库覆盖线上。V113创建即确认转换和新品历史清理边界沿用DEL-062；旧开发清理是独立维护脚本，不随应用启动执行，不扩大删除范围。
3. 核查新增开发原件存储目录/权限、既有OSS配置及备份脚本同步（脚本不随应用包自动更新），避免发布后图片/文件缺失。图片缓存与业务原件不是Git发布内容。
4. ERP119上线后仍保留已确认的线上连接池配置，不同时调整池大小或打包/热部署策略；核验鉴权、首页图片及文件接口，不能只看静态首页200。
5. 按既有部署锁串行发布；若锁被占用，查持有进程与活动部署，不盲删锁或重复并发触发。确认Production实际deploy步骤成功，再核对ERP站点 `/version.json` 与最终main SHA一致，登录检查FBA菜单/备货计算与保存、导出、采购全项显示。官网路由保持原配置。
6. 由PJM直接向用户报告合并、部署与站点核验结果。Codex不把本地通过/打包成功表述为已上线，不跟踪线上发布。

## 尚未完成的业务验收与风险

- 完整持久MySQL CRUD和真实商品原图导出尚未做业务验收；集成测试覆盖保存/更新/删除/幂等/并发/权限/Excel数值，浏览器用合成夹具。发布验收应使用获授权测试计划，不更改实际业务订单/库存。
- 备货仅为计划，不写FBA/AWD实际库存，不自动生成客户订单或采购单；人工数量不会被月销/库存变更覆盖。
- 旧计划没有标签编码快照时导出“—”，新计划捕获客户商品编码；旧实际数量保留，不自动覆盖为重新计算建议。
- 页面分页仍按采购单，一张超长订单显示全部商品时行高增加，需在列表容器滚动；此次5项在三视口核验，未做极端数量性能基准。
- 新品开发大源稿、生产OSS与备份恢复、真实后端P95等边界沿用DEL-062，不以此次合成UI检查替代。

## 完整改动清单（相对仓库根）

本交接文件另计；以下114项均已核对归属，未包含私密/忽略文件。

```text
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerOrderService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerOrderTypes.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentWorkbench.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentWorklist.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/IamRepository.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/PermissionCatalog.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/launch/LaunchAttachments.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/objectstorage/PrivateObjectStorage.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductLookup.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductLookupService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateWorkbench.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/application-mysql.yml
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/application-test.yml
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/architecture/MysqlProfileSecretConfigurationTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderConcurrencyTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderMigrationTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/dashboard/DashboardControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/DevelopmentControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/RoleControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/launch/LaunchWorkbenchTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/selection/SelectionResearchTest.java
docs/04-engineering/PROJECT_HANDOVER.md
docs/08-project-management/STATUS_REPORT.md
docs/DELIVERABLE_REGISTER.md
docs/INDEX.md
docs/ui/UI_STANDARD.md
frontend/e2e/customs-history.smoke.ts
frontend/src/api/customers.ts
frontend/src/components/CustomerOrderEditor.test.ts
frontend/src/components/CustomerOrderEditor.vue
frontend/src/components/DashboardPurchaseReceipts.test.ts
frontend/src/components/DashboardPurchaseReceipts.vue
frontend/src/components/OrderShipmentDialog.test.ts
frontend/src/components/OrderShipmentDialog.vue
frontend/src/components/PurchaseLineRemarkEditor.vue
frontend/src/components/launch/CandidateAssessmentDialog.vue
frontend/src/config/navigation.ts
frontend/src/router/index.test.ts
frontend/src/router/index.ts
frontend/src/router/meta.d.ts
frontend/src/views/CandidateDetailView.vue
frontend/src/views/CandidateDevelopmentLink.test.ts
frontend/src/views/CandidateWorkbenchView.vue
frontend/src/views/CandidatesView.vue
frontend/src/views/CustomerManagementView.test.ts
frontend/src/views/CustomerManagementView.vue
frontend/src/views/CustomerOrdersView.test.ts
frontend/src/views/CustomerOrdersView.vue
frontend/src/views/DashboardFormalView.test.ts
frontend/src/views/DashboardView.vue
frontend/src/views/DevelopmentWorkbenchView.test.ts
frontend/src/views/DevelopmentWorkbenchView.vue
frontend/src/views/ProductionDevelopmentView.test.ts
frontend/src/views/ProductionDevelopmentView.vue
frontend/src/views/PurchasesView.test.ts
frontend/src/views/PurchasesView.vue
scripts/production/backup.sh
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/CatalogExportImageService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/CatalogExportImages.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerProductGroups.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentExport.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ReplenishmentTypes.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentExports.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentFiles.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/RetiredDevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/VisualDevelopment.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/VisualDevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/EmployeeDirectory.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateDevelopmentReference.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/DevelopmentLinked.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V112__visual_development.sql
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V113__customer_orders_confirm_on_create.sql
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V114__fba_replenishment_plans.sql
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/ReplenishmentControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/VisualDevelopmentTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/IamSessionPoolTest.java
deliverables/pjm/ERP117_ERP118_RELEASE_HANDOFF_2026-12-02.md
deliverables/pjm/ERP117_VISUAL_DEVELOPMENT_LOCAL_2026-11-29.md
deliverables/pjm/ERP119_AUTH_POOL_RECOVERY_LOCAL_2026-12-04.md
deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md
docs/01-product/AMAZON_PRODUCT_DEVELOPMENT_VISUAL_PRD_v2.0_DRAFT.md
docs/01-product/FBA_REPLENISHMENT_PLAN_PRD_v1.0.md
frontend/src/api/replenishment.ts
frontend/src/api/visualDevelopment.ts
frontend/src/components/CustomerProductGroupTable.test.ts
frontend/src/components/CustomerProductGroupTable.vue
frontend/src/components/ReplenishmentDetail.vue
frontend/src/components/ReplenishmentEditor.test.ts
frontend/src/components/ReplenishmentEditor.vue
frontend/src/components/ReplenishmentImageExport.vue
frontend/src/components/ReplenishmentProductImage.vue
frontend/src/components/ReplenishmentProductPicker.vue
frontend/src/components/development/DevelopmentEditor.vue
frontend/src/components/development/DevelopmentFilePicker.vue
frontend/src/components/development/DevelopmentImage.vue
frontend/src/components/development/DevelopmentUpload.vue
frontend/src/styles/replenishment.css
frontend/src/styles/visualDevelopment.css
frontend/src/ui/replenishmentImageExport.test.ts
frontend/src/ui/replenishmentImageExport.ts
frontend/src/utils/replenishment.test.ts
frontend/src/utils/replenishment.ts
frontend/src/views/ReplenishmentPlansView.vue
frontend/src/views/VisualDevelopmentView.test.ts
scripts/maintenance/erp117-retire-legacy-development.sql
```

## PJM接管复核（2026-12-07）

已核对实际分支与HEAD，远端main仍为d352a902667f2970bb9e50668075ab02322d734e；112个git状态项展开未跟踪目录后正好115文件，与本交接清单完全一致。统一门禁日志核对后复用，未重复本地全套测试。当前无活动Production；只读复核鉴权连接释放顺序、补货权限/版本/幂等及迁移范围，未改业务代码。

发布前置尚待现场闭合：主机backup.sh单独安装、实际新品目录权限与私有OSS备份覆盖、生产迁移基线、后续登录业务验收。PJM当前无原生CUA工具，本机辅助访问false，凭据库无可用管理身份；既有受限SSH只能发布，不能任意安装/查库。已请求恢复既有管理通道或一次性现场协助，不是再次请求发布授权。在前置证据收到前不合并触发Production，不操作线上池上限、不执行清理。

待安装文件为scripts/production/backup.sh，SHA-256为0963efa569a3203de4c86780563d9eb11064cbc1b0b8cf653b60ec547d878fc6；安装前备份主机原文件，核对原属主/权限、bash语法和安装后摘要。它仅覆盖默认本地development目录，不自动覆盖自定义目录或OSS；必须按实际存储补齐备份覆盖。任何现场协助须先明确独占服务器操作槽，保留官网/Caddy/端口及池20配置。旧开发清理在备份及新模型激活后另行限定执行。

PJM提交结果：115项已原子提交为 `2d5a1f7bcf44864e0e04a289a5e8590aa5ae974a`，[PR #42](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/42) 承接全部累计范围。首次CI密钥扫描命中ReplenishmentControllerTest第103行隔离test profile临时账号的合成密码，已核实非生产凭据；仅在.gitleaksignore添加该历史提交/文件/规则/行号精确指纹，无整文件/规则豁免，无应用或测试行为修改，交由新CI复核。前置管理通道尚未闭合，未合并或部署。

## DEL-063 主机前置与发布启动记录（历史阶段，2026-12-07）

累计115文件已提交，PR #42五项必需检查通过并受保护合入；应用目标main为 `1fb378ccf4d7deecb7111f09420d407931e5bb86`。Production [47803853062](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853062) 已启动，尚未确认实际部署成功。下方未提交、待管理通道等描述为历史阶段，不代表当前状态。

现场协助回执：2026-12-07 18:47:50–53 CST，云助手命令 `erp119120-install-verified-backup` 退出0，全局flock内备份并安装主机backup.sh。原文件留存 `/srv/jiugeng/recovery/erp119120-prerequisites-20261207T104750Z/backup.sh.previous`；新SHA-256 `0963efa569a3203de4c86780563d9eb11064cbc1b0b8cf653b60ec547d878fc6`，root:root 0755，语法及摘要通过。默认新品目录 `/srv/jiugeng/data/development` 已创建为jiugeng:jiugeng 0750，服务身份写入探针通过。

实际provider=oss，但新版finish保留默认目录的UUID.bin原件及.jpg缩略图，expire不删除这些文件，因此本地目录备份覆盖新版新品文件；不宣称覆盖整个OSS。当前尚无新品文件。备份 `/srv/jiugeng/backups/mysql-20261207T104750Z.sql.gz`（4,643,843字节）及 `development-20261207T104752Z.tar.gz`（128字节空目录），gzip完整性及SHA-256检查通过。在线演练不替代正式receiver停写后的备份。

现场迁移基线111 success=1，无112–114；jiugeng/caddy/mysql active、health UP、旧版本d352a9；磁盘33GB可用，无部署锁。Caddy摘要前后一致，池20和业务数据/config未改。以上为协助会话现场回执，PJM不冒称亲自数据库直查。服务及共享工作区槽已明确交回PJM。

发布前固定检查：PJM必须核对主机备份脚本与待发提交hash一致、实际目录/provider与原件覆盖、目录权限、备份完整性及恢复位置、迁移基线、磁盘、部署进程和锁。缺管理工具时立即协调具备现有阿里云Safari CUA的Codex执行限定前置，并明确独占槽和回执；不得仅停留“无管理通道”，也不得扩展受限SSH权限。当前采用人工证据检查，未宣称自动预检已实现。正式部署仍保留停写备份、串行锁及健康/版本校验。

## DEL-063 实际应用发布成功（2026-12-07）

[PR #42](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/42) 已受保护合入，应用main及线上版本均为 `1fb378ccf4d7deecb7111f09420d407931e5bb86`；[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853037) 和 [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853062) success。实际Deploy through restricted SSH command成功非skipped，10:54:42–11:04:13 UTC（18:54:42–19:04:13 CST）。83,018,256字节于11:03:33 UTC提交完成；11:04:13 UTC日志返回Database backup completed及Deployment verified。该时间为CI收到缓冲日志的时间，不冒称数据库备份独立现场精确时间。

PJM独立无缓存参数读取ERP HTTPS及IP8081/version.json，均HTTP200且匹配应用SHA，ERP首页200。接收器成功条件包括后端health UP及4173版本匹配。协助会话已独立确认同一Production实际deploy成功、完整上传及数据库备份完成日志，并复核HTTPS/IP8081版本均匹配。随后原生CUA读取返回cgWindowNotFound，已请求恢复窗口但尚无回执；因此上线后Flyway112–114、备份timer和主机错误计数尚无独立直查，不得写成已验证。登录后的图片/文件及FBA/采购业务验收亦未补齐。当前迁移仅具备精确构建和服务启动校验间接证据，未执行真实业务CRUD、生产OSS大文件压测。此边界不否定已完成的实际发布与双入口验证。旧开发清理脚本未执行，不能称历史已清空。

原包artifact `16052907921`（30天），SHA-256 `3e2f4969e49b7c14dc241dec45e6337003fc1dc9b50d0afd58ea45d5b3c73d12`。已下载至忽略目录 `.local/recovery/del063-47803853062/`，provenance、外层及全部内层哈希、安全解包版本均通过；日志 `/tmp/del063-production-47803853062.log`。生产工具测试中的模拟Transfer interrupted不是实际传输重试证据。主机与本地配置、官网分流未由PJM修改；本地持久服务和数据保留。

下方记录保留实施和前置历史，当前事实以本节为准。后续仅文档归档不触发额外应用部署。
