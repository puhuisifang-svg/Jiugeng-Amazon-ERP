# ERP-116 产品成本及产品编辑修复发布交接

- 项目：九更亚马逊 ERP
- Owner：Codex → PJM；状态：In Review，待 PJM 复核及发布
- 日期：2026-11-29，Asia/Shanghai
- 用户明确授权：“与项目经理交接，把修改内容提交远端main，并部署线上”。
- 提交、受保护 PR 合入 main、CI/CD、部署和线上版本核验由 PJM 独占执行。正式交接消息接受后 Codex 停止写入、测试及服务重启，不轮询线上发布。

## 精确工作区与范围

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`feature/ERP-116-product-cost-summary`
- 当前 HEAD：`4d7b5f1ec65e8234905e7341c20aeabc87f210f5`（上一轮发布的文档归档提交）。早期应用基线 `c6438152c48fe57214d11dc8cd1046d4d44b90ee`。
- **本轮实施全部未提交、未暂存、未推送**；无本轮实施提交 SHA。最终文件均属于 ERP-116 及用户追加的产品编辑标题重叠修复，无无关/他人修改。
- 最终内容指纹见忽略目录 `.local/erp116-release-manifest.sha256`；正式交接消息提供清单摘要。接棒时重新检查 branch/status/HEAD/指纹，不沿用历史写槽。

## 累计交付行为

1. 产品成本列表按父体分页、子体展开，直接显示材料费、人工费、成本合计；新增 `/product-costs/groups`、`/parents`，保留旧 SKU API 用于复制选择。草稿筛选显示草稿金额，不混用当前生效金额。
2. 默认按1套产品；金额统一3位小数，按行舍入后汇总。编辑中选择材料/加工项目、输入用量或人工单价直接本地计算，不逐按键请求服务器；保存仍由后端校验。新增自动带入当前产品关联辅料，去掉手动读取、计算设置和手动计算按钮。
3. 版本以独立卡片行展示，当前生效版本默认展开；材料/人工左右排布，窄屏上下排布。取消生效原因输入，时间列直接标生效时间，草稿为“—”。当前已生效绿色，替换的历史版本灰色“已过期”（内部仍HISTORICAL，不是日期到期）。
4. 用户选择的 QA 项1、3、4、5、6、7、8、9、10、11、13、15完成：未改草稿禁保存、同值后端不增revision/审计；同步防双击；成功状态与刷新失败分开且仅刷新重试；生效前展示关联增删/用量等差异并重查来源；复制全部同父体分页版本；缺价/停用等行内提示；具名变更历史；简化CSV与可读文件名；模态焦点、Esc、未保存路由恢复。
5. 产品管理新增/整品编辑/添加SKU的分组标题取消覆盖内容的sticky；单SKU页签吸顶偏移归零，修复标题/页签重叠和裁字。仅修改两处产品CSS。
6. 无新增数据库迁移，无历史数据删除，无官网、Caddy、发布工具/工作流变更。导入契约未改。

## 文件清单

- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/materialinventory/CostController.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/materialinventory/CostGroupService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/materialinventory/CostService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/materialinventory/CostTypes.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/materialinventory/CostControllerTest.java`
- `deliverables/pjm/ERP116_RELEASE_HANDOFF_2026-11-29.md`
- `docs/04-engineering/PROJECT_HANDOVER.md`
- `docs/08-project-management/STATUS_REPORT.md`
- `docs/DELIVERABLE_REGISTER.md`
- `docs/ui/UI_STANDARD.md`
- `frontend/src/api/costs.ts`
- `frontend/src/components/CostPriceInput.vue`
- `frontend/src/components/CostVersionPanel.test.ts`
- `frontend/src/components/CostVersionPanel.vue`
- `frontend/src/directives/costDialog.ts`
- `frontend/src/styles/productCosts.css`
- `frontend/src/styles/productManagement.css`
- `frontend/src/styles/productOrderTheme.css`
- `frontend/src/utils/costReview.test.ts`
- `frontend/src/utils/costReview.ts`
- `frontend/src/utils/productCost.test.ts`
- `frontend/src/utils/productCost.ts`
- `frontend/src/views/ProductCostsView.test.ts`
- `frontend/src/views/ProductCostsView.vue`

## 统一验证（2026-11-29）

- `frontend/`：`pnpm quality`，exit 0；eslint、178个测试文件/858项测试、vue-tsc及Vite构建均通过。既有PDF分包大于500kB提示，不是构建失败；本轮未做发布包瘦身。日志 `.local/erp116-release-frontend-quality.log`。
- 后端目录：`./mvnw clean verify`，exit 0，BUILD SUCCESS；472项测试，失败0、错误0、跳过1（既有OssConnectivityTest依赖外部配置），471项通过。日志 `.local/erp116-release-backend-verify.log`。
- `frontend/`：`pnpm exec playwright test e2e/products.smoke.ts e2e/catalog-closeout.smoke.ts`，6项通过；覆盖目录关联及产品图在1440/1280/800/360px的可用性。日志 `.local/erp116-release-browser-smoke.log`。
- 根目录：分别以 `QA_WIDTH=1440`、`QA_WIDTH=1280`、`QA_WIDTH=800` 执行 `node .local/erp116-release-dialog-ui.cjs` 与 `node .local/erp116-release-editor-ui.cjs`，6次均通过。验证当前版本默认展开、生效差异、焦点循环/恢复、嵌套Esc、未保存保护、无修改禁保存、实时合计且无计算API写入；页面无横向溢出/pageerror。800px宽表在内部横向滚动，操作可达；1440/1280编辑表无横向溢出。已目视核对1440/800详情与编辑截图；截图 `.local/erp116-release-{detail,editor,labor,publish}-{width}.png`。
- 复用未受后续更改影响的产品编辑CSS验证：`QA_FIXED=1 node .local/erp116-product-overlap.cjs`（2026-11-28），添加SKU、单SKU编辑、整品编辑在1280/800px无标题重叠/页面溢出/pageerror；截图已经目视检查，本次两处CSS未再变化。
- `git diff --check`通过；交接新增链接/路径已核对；最终diff/status检查无无关文件。
- `curl -fsS --max-time 5 http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。持久服务仍用 `jiugeng-mvp`，未因全门禁重启或清空业务数据。
- 导入契约无改动，未重跑；本轮不是线上业务验收，不声称已合并或已上线。

## 限制、运行环境与接棒步骤

- 本地运行包仍是 `.local/releases/backend/erp116-cost-qa-20261128/backend.jar`；本轮未再改后端。保留旧包、MySQL、上传文件及本地隔离配置。构建target不是生产投递依据，PJM应使用精确提交SHA的CI产物。
- 前后端应同批发布（新列表API与三位小数口径）。沿用当前生产备份、分块续传、部署锁、健康和版本核验机制，不更换官网分流、不上传本地数据库或业务图片。
- 历史快照未重算，旧金额仅格式化3位；编辑并保存后才进入新每套口径。大型数据性能专项、真实生产业务验收仍不在本次证明范围。
- 未实施用户未选的额外价格确认、专项性能和完整业务QA矩阵；现有权限/并发/来源校验保留。没有宣称网络传输失败永不发生。
- PJM核对清单、提交本分支、按保护流程合入远端main，执行部署并核实实际deploy步骤及ERP域名/IP8081的 `/version.json`。文档归档SHA可与应用SHA不同，不为文档SHA强行重部署。
- 项目经理负责报告最终提交/PR/CI/部署及线上核验结果；Codex交接后不跟踪发布。验证临时浏览器已关闭、4188预览已退出，保留持久服务。
