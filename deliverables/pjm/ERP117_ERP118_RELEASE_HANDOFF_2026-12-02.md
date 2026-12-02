# ERP-117 / ERP-118 累计修改发布交接

- 日期：2026-12-02，Asia/Shanghai
- 交接：Codex → 项目经理 PJM；DEL-062，In Review
- 用户授权：本轮全部修改交接、提交远端 main、部署线上。
- 状态：本地实现与统一门禁完成；**全部未提交，尚未合并/部署，业务验收待用户/PJM**。

## 工作区与接管

仓库 `/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`；分支 `feature/ERP-117-visual-development`；完整基线 SHA `d352a902667f2970bb9e50668075ab02322d734e`。实施 SHA 尚不存在，不得把基线或本地JAR摘要当作发布SHA。

PJM已确认发布授权预告；收到本文件与正式释放通知后接管唯一写槽，复核完整diff并自行提交、受保护PR合并、CI/CD、部署和线上版本核验。Codex不提交/推送/合并，不轮询或跟踪发布。工作区中全部变更归属ERP-117/118；没有暂存或夹带其他任务。请重新检查实际分支、状态和远端main，不把历史状态当作永久写锁。

本轮应用源码/测试/脚本指纹（不含文档）：`38a6d8d196d784c8ebcb68a9530aa2250ad736cbaaeb33fd07f01251bc343b21`，清单在忽略目录 `.local/erp117-118-source-manifest.json`，供PJM接管时比对；正式提交后的发布以完整commit SHA为准。

## 交付行为

1. **ERP-117 新品开发**：图片工作台和独立详情，多图/设计源稿、分块续传、预览、设计版本、样品按款验收/复核、SKU映射、冻结交接与异步ZIP；候选、首页、生产清单切换新模型。旧后端接口返回410，旧监听停用。需求与实现地图见[PRD / DEL-060](../../docs/01-product/AMAZON_PRODUCT_DEVELOPMENT_VISUAL_PRD_v2.0_DRAFT.md)、[本地实施 / DEL-061](ERP117_VISUAL_DEVELOPMENT_LOCAL_2026-11-29.md)。
2. **ERP-118 客户商品**：当前客户内按父体分页、父子体80px图片及24px缩进；组/页/单项勾选、半选、同客户跨页，切换客户/搜索清空，最多100项。批量下单先只读核对最新商品资料与归属，再带入共享订单编辑器；客户锁定，缺价待填，保留失败输入/原请求重试和防重复提交。
3. **客户订单简化**：创建即CONFIRMED；收货信息选填，安排发货时仍校验完整资料；需要开票时抬头必选。删除草稿筛选/确认/删除草稿入口，旧CONFIRM/DELETE命令关闭；取消/关闭保留原因、版本与履约约束。两种创建入口均明确提示已创建并确认。
4. **菜单**：客户信息 → 客户商品 → 客户订单 → 发票管理；去掉独立订单主菜单，列表/详情面包屑与高亮归客户，原路径及权限保留。

## 统一验证

以下均为本地结果；未用生产数据库或真实业务新增验证。

| 工作目录 | 命令 | 最终结果 |
| --- | --- | --- |
| `frontend` | `pnpm quality` | 180文件/864测试通过，ESLint、类型检查、Vite生产构建通过；既有PDF大chunk提示为非失败警告 |
| 后端根目录 | `./mvnw clean verify` | 472项，471通过、1条件跳过，0失败/错误；含Modulith、迁移、权限及并发回归，BUILD SUCCESS |
| `frontend` | `pnpm exec playwright test` | 20场景中17通过，3个旧报关fixture待适配；修正后的结果见下一行，不隐去首跑失败 |
| `frontend` | `pnpm exec playwright test e2e/customs-history.smoke.ts` | 3/3通过，1280/800/360px，累计20场景全部通过 |
| 仓库根目录 | `for width in 1440 1280 800 390; do UI_WIDTH="$width" node .local/erp117-release-ui.cjs || exit 1; done` | 新品卡片/方案/图库/编辑4尺寸通过，无页面溢出/脚本错误/真实写入，未修改保存禁用 |
| 仓库根目录 | `for width in 1280 800 390 360; do UI_WIDTH="$width" node .local/erp118-release-ui.mjs || exit 1; done` | 父子体图片/缩进/勾选对齐，两项商品带入、空收货信息、单次创建及成功反馈通过 |
| 仓库根目录 | `for width in 1280 360; do UI_WIDTH="$width" node .local/erp118-menu-ui.mjs || exit 1; done` | 菜单顺序、移除订单主菜单、原路径跳转、客户菜单高亮与面包屑通过 |
| 仓库根目录 | `UI_WIDTH=1280 node .local/erp117-capacity-ui.cjs` | 合成100项目、分页20卡、详情200文件；首屏154ms，过程中24次缩略图请求、0原件请求，无错误（拦截接口，非后端性能结论） |
| `frontend` | `pnpm exec eslint e2e/customs-history.smoke.ts --max-warnings=0` | 修改后的E2E夹具lint通过；应用源码未变化，前端完整结果继续有效 |
| 仓库根目录 | `bash -n scripts/production/backup.sh`、`git diff --check`、本轮新增文档相对链接检查 | 通过；生产备份脚本未在生产执行 |

完整日志：`.local/erp117-118-frontend-quality.log`、`erp117-118-backend-verify.log`、`erp117-118-browser-smoke.log`、`erp117-118-customs-smoke-recheck.log`，以及`erp117-release-ui.log`、`erp118-release-ui.log`、`erp118-menu-ui.log`、`erp117-capacity-ui.log`。多尺寸截图同前缀留存；已查看390px新品编辑与360px订单弹窗，主要操作可见、内部可滚动。

本次收尾修正：首页DevelopmentImage格式警告；MySQL配置测试显式使用临时开发文件目录，避免Mac测试写Linux `/srv`；角色迁移断言加入V112显式下载/导出权限；旧报关E2E改为父子体接口夹具并展开父体。均未削弱断言或跳过失败用例。

唯一跳过项：`OssConnectivityTest.privateV4UploadDownloadAndCleanup`，未提供外部OSS探测条件。导入契约未修改，不重复该门禁。

## 迁移、存储与部署检查

- **V112** 新开发模型、候选关联和权限；**V113** 新订单默认已确认，仅将未删除DRAFT保留内容转CONFIRMED并递增版本。前后端与两项迁移同批发布；已删除/终态订单不改，不生成发货或发票。旧订单缺开票抬头时需补齐才能开票。
- 用户已授权旧新品开发历史不保留，但清理不随Flyway自动执行。PJM先备份、验证V112已生效、检查脚本限定表和外部引用，再按[维护脚本](../../scripts/maintenance/erp117-retire-legacy-development.sql)执行；不清理候选、产品、采购、库存、成本、客户样品或共享附件。不能直接套用本地业务数量作为线上预期。
- 默认新品文件目录 `/srv/jiugeng/data/development`，可由`ERP_DEVELOPMENT_STORAGE_DIR`覆盖；核对服务用户可写、私有存储配置和备份。既有systemd允许写`/srv/jiugeng/data`，无需改变业务端口/域名。生产OSS下载/导出必须由PJM在实际环境做鉴权与小文件冒烟。
- `scripts/production/backup.sh`新增开发原件归档，排除分块/临时拉取/可重建ZIP。**发布包只含JAR、前端及导入模板，不会自动更新主机备份脚本**；PJM须按既有运维流程核对/同步该脚本，确保实际文件目录（含自定义目录和OSS）纳入备份。不要将运行期附件或本地业务库打进发布包。
- 本地V112/V113已备份并应用；V113转换3张本地草稿，订单内容和124张其他表摘要未变。证据目录`.local/backups/before-erp118-confirm-20261202/`；V112与限定清理证据见DEL-061。备份/运行配置不进Git。
- 本地继续保留`jiugeng-mvp`，后端8080健康UP、前端5173。当前运行JAR `.local/releases/backend/erp118-confirm-orders-20261202/backend.jar`，摘要`1322297ad891194f2410bcca89246cb1ce8730b24dafd4aa4a06a232b6c5d896`；旧JAR/启动器/数据保留。本次收尾仅格式与测试更新，无再次本地数据库迁移。
- 发布依既有受保护流程，核对最终main完整SHA、实际deploy步骤和目标站点`/version.json`；由PJM向用户报告最终结果。遇部署锁先核实持有进程/活动发布，不能把打包通过当作上线成功。

## 验证边界与回退

- 已有完整门禁和上述自动化覆盖，不代表PRD A01–A24全部业务验收完成。未完成真实网络中断/权限撤销压力、200MB源稿与2GB容量上限、100项目真实后端P95、生产OSS/备份恢复演练；PJM发布复核与后续验收明确这些边界，不以合成首屏154ms替代接口P95。
- PSD等源稿通过关联预览表达，不自动渲染源稿；PDF使用浏览器预览。保留现有限额和失败重试提示。
- 回退需保留新模型已写数据和原件，不可直接恢复整库覆盖新业务；V113已确认订单不能无差别改回草稿。PJM制定与实际发布点匹配的数据回退方案。

## 本轮改动文件清单

以下实现/测试/文档均属已批准ERP-117/118；本交接文档另计。路径相对仓库根目录。

```text
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerOrderService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerOrderTypes.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerProductGroups.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentExports.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentFiles.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentWorkbench.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/DevelopmentWorklist.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/RetiredDevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/VisualDevelopment.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/VisualDevelopmentController.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/EmployeeDirectory.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/PermissionCatalog.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/launch/LaunchAttachments.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/objectstorage/PrivateObjectStorage.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductLookup.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductLookupService.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateDevelopmentReference.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateWorkbench.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/DevelopmentLinked.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/application-mysql.yml
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/application-test.yml
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V112__visual_development.sql
deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V113__customer_orders_confirm_on_create.sql
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/architecture/MysqlProfileSecretConfigurationTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderConcurrencyTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/customer/CustomerOrderMigrationTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/dashboard/DashboardControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/DevelopmentControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/development/VisualDevelopmentTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/RoleControllerTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/launch/LaunchWorkbenchTest.java
deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/selection/SelectionResearchTest.java
deliverables/pjm/ERP117_VISUAL_DEVELOPMENT_LOCAL_2026-11-29.md
docs/01-product/AMAZON_PRODUCT_DEVELOPMENT_VISUAL_PRD_v2.0_DRAFT.md
docs/04-engineering/PROJECT_HANDOVER.md
docs/08-project-management/STATUS_REPORT.md
docs/DELIVERABLE_REGISTER.md
docs/INDEX.md
docs/ui/UI_STANDARD.md
frontend/e2e/customs-history.smoke.ts
frontend/src/api/customers.ts
frontend/src/api/visualDevelopment.ts
frontend/src/components/CustomerOrderEditor.test.ts
frontend/src/components/CustomerOrderEditor.vue
frontend/src/components/CustomerProductGroupTable.test.ts
frontend/src/components/CustomerProductGroupTable.vue
frontend/src/components/OrderShipmentDialog.test.ts
frontend/src/components/OrderShipmentDialog.vue
frontend/src/components/development/DevelopmentEditor.vue
frontend/src/components/development/DevelopmentFilePicker.vue
frontend/src/components/development/DevelopmentImage.vue
frontend/src/components/development/DevelopmentUpload.vue
frontend/src/components/launch/CandidateAssessmentDialog.vue
frontend/src/config/navigation.ts
frontend/src/router/index.test.ts
frontend/src/router/index.ts
frontend/src/router/meta.d.ts
frontend/src/styles/visualDevelopment.css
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
frontend/src/views/VisualDevelopmentView.test.ts
scripts/maintenance/erp117-retire-legacy-development.sql
scripts/production/backup.sh
```

## PJM 接管复核与生产前置清单（2026-12-02）

已核对75项指纹及统一日志，累计83文件提交为 `d28181314cb33963d69041639bd99ace775e7c8b`，见[PR #41](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/41)。当前仍未合并或部署；下述现场操作未执行，不能当作已完成证据。

### 现场操作前置（已有发布授权，不新增授权请求）

1. 由具有现有云助手/管理能力的操作方先只读确认无活动发布、实际接收进程/锁持有者、当前应用版本及服务健康；若有锁，先查持有者，禁止unlink锁或盲目重发。PJM须先交接独占服务器操作槽，避免并行。
2. 不输出私有配置或业务数据；只核对服务的实际 `ERP_DEVELOPMENT_STORAGE_DIR`（默认 `/srv/jiugeng/data/development`）、文件存储provider及该目录权限。确认相关私有OSS原件与数据库有可恢复的备份策略和证据；本地缓存备份不能代替OSS备份。
3. 备份当前 `/usr/local/lib/jiugeng/backup.sh`，从上述精确提交获取 `scripts/production/backup.sh`，校验 SHA-256 `0963efa569a3203de4c86780563d9eb11064cbc1b0b8cf653b60ec547d878fc6`。原子安装至原目标、root拥有及可执行权限，执行 `bash -n` 并复核目标摘要。**该脚本仅归档默认本地新品目录，不自动读取自定义目录或备份OSS；若生产使用自定义目录/OSS，先补齐匹配方案，不以安装此文件代替备份覆盖核验。**保留脚本备份位置及回退方法。
4. 验证数据库与适用原件备份存在、压缩/哈希有效，保留不包含业务内容的证据。部署仍使用原receiver停写备份、迁移和健康/version流程，不改Caddy、SSH/sudo、端口或其他业务配置。
5. 前置闭合且五项检查通过后由PJM受保护合并，实际发布V112/V113及前后端。旧开发清理在新模型激活后另行核验外部引用和限定范围，使用 `scripts/maintenance/erp117-retire-legacy-development.sql`（SHA-256 `1ec5c3ce20a124f6f47c4931d6df8e3739559cda8e1830fe2ce8bc725c9fd8cf`）；清理前保留独立可恢复备份，不删除共享附件/其他业务表，不将本地数量套入生产。
6. 现场回执只需时间、脚本摘要、备份校验结论、目录/provider覆盖结论、锁/健康/current状态；不得回传凭据、配置全文或业务记录。完成后明确释放服务器操作槽。生产鉴权/小文件冒烟与V112/V113验证仍由PJM负责闭环。

当前PJM只有受限发布通道，无原生CUA管理工具；本机辅助访问未启用，秘密存储无管理身份。已提出恢复现有管理通道请求。在该前置完成前保留PR不合并，不自动部署或清理。
