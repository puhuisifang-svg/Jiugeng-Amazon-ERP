# ERP-129/130/131 发布交接

- 项目：九更亚马逊 ERP
- Owner：Codex 完成本地实施/验证，正式交接后 PJM 独占写槽
- 状态：In Review，用户已授权发布，待 PJM 复核/提交/合并/部署
- 日期：2026-12-08，Asia/Shanghai

## 授权与精确基线

用户本轮要求首页不定时刷新，今日/待发货（含首页）文件合并并默认打开打印，首页两类发货按创建时间排序；最新明确指令“发布到线上”。PJM 分配 ERP-129/130/131，授权同一迭代继续独占修改。

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`fix/ERP-129-homepage-periodic-refresh`
- HEAD/起始基线：`00e7238c30140ccdfc4d7f8965d965ad9f49f094`
- 实施提交：**全部未提交**。由 PJM 接手原子提交、受保护 PR 合并 main、CI/CD 与发布结果闭合；Codex 未推送/合并/触发发布。
- 下列文件均属本轮，保留前两项未提交修改；无其他人员改动、没有暂存文件。PJM 接手前仍须重新检查实际工作区。

## 已实现行为

1. ERP-129：删除首页60秒轮询，保留初始载入、手动刷新、原有窗口重新获得焦点刷新、采购页签筛选分页、业务操作成功后刷新。不修改后台调度。
2. ERP-130：首页及管理页共用 `ShipmentDocuments`，商品标签、外箱标签、说明书合并一列；今日发货管理的原上传权限/条件保留，其他入口只读。说明书精确绑定SKU；已停用产品已有档案可供历史记录读取，产品选择仍过滤停用项。
3. 文件名默认打开 `ShipmentDocumentPreview`，点击时才通过原鉴权下载端点读取 Blob。PDF/PNG/JPG/TXT 可预览打印，提供新窗口打开和下载；ZPL/Office 以下载后对应软件打印提示兜底。关闭中止请求、释放 URL、忽略迟到响应；加载失败可重试，未加载完成禁用打印。
4. ERP-131：首页两条 SQL 均 `ORDER BY created_at DESC,id LIMIT 10`，最新创建在前且先排序后截取，同时间稳定排序。日期/状态筛选及总数语义不变，管理页其他排序不改。
5. 视觉验收发现短文件名与长文件名左侧不齐，已仅在共享文件列补充 `display:block;width:100%` 修复；最终补跑静态检查及构建。

## 验证证据

| 工作目录 | 完整命令 | 结果 |
| --- | --- | --- |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw clean verify` | Exit0，BUILD SUCCESS，509项：508通过、1跳过、0失败/错误；91秒 |
| `frontend` | `pnpm quality` | Exit0，ESLint/测试/类型/构建通过；187个测试文件、906项通过 |
| `frontend` | `pnpm exec eslint src/components/ShipmentDocuments.vue --max-warnings=0 && pnpm build` | 最终CSS对齐修复后 Exit0；其他代码未变，复用前述906项结果 |
| 仓库根目录 | `git diff --check` | 通过 |

完整门禁日志分别 `/tmp/erp129-131-backend-verify.log`、`/tmp/erp129-131-frontend-quality.log`；最终构建日志 `/tmp/erp129-131-frontend-final-build.log`。本记录保存命令、数量及结果，不依赖临时日志作为唯一交接依据。

跳过项为既有 `OssConnectivityTest.privateV4UploadDownloadAndCleanup` 专用OSS探测，未提供该探测环境；本轮未修改OSS。前端有既有大块构建警告，无构建错误。不涉及导入契约，未运行其门禁。

Safari 原生界面验证：使用真实共享组件、完整应用主题和纯合成PDF/PNG，不写业务数据库。确认四入口单元格结构一致、长文件名换行，960/1280px容器可读，390px容器横向滚动后文件完整可达；实际打开PDF看到合成文本，PDF/PNG分别调起系统打印窗口（均显示1页）后取消。Safari 对连续打印曾出现浏览器确认，确认后正常打开打印窗口。临时浏览器标签已关闭，临时Vite入口已删除，纯合成验收页留在 Git 忽略的 `.local/qa/erp129-131/erp130-qa.html`。

边界：上述为容器尺寸验收，非完整设备模拟矩阵；未验证 Chrome 原生打印及物理打印机，不宣称纸张/驱动通用兼容。原生PDF插件差异保留“新窗口打开”入口。首页本地当前两类发货为空，文件展示使用合成组件样例；实际鉴权/权限和排序由完整自动回归覆盖，生产真实数据最终验收由PJM完成。

## 本地运行与部署要求

- 本地后端仍为已验证 `.local/releases/backend/erp131-home-created-sort-20261208/backend.jar`，`jiugeng-mvp`/MySQL8080 health UP，Vite5173 HTTP200。完整构建产生的target包不替换该已运行包，源实现相同。
- 无新增迁移、无主机脚本/CI/CD/依赖/环境变量变化。不要重配或关闭既有快递100、产品监控每日US$3、单次US$0.03、上新public来源配置；保持现有生产配置。
- 不清理业务数据、上传文件或本地卷。旧本地包和启动脚本备份保持；自动采集本地隔离保持。
- PJM 按现有预检、上传、部署锁、健康与版本校验流程发布；校验实际 deploy 步骤及预期线上两个入口 `/version.json` 均与目标应用SHA一致。发布失败需明确失败环节；成功后补发最终结论，不只报告“进行中”。短信仅按既有成功通知逻辑，区分受理与送达。
- 实现/本地验证完成；提交、合并、部署、业务验收均**未核实**。发布与回执归 PJM，本交接后 Codex 不跟踪线上发布。

## 文件清单

以下为交接时工作区清单，全部属于本轮；文档状态/总账随此记录同步。

```text
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardRepository.java
 M deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/dashboard/DashboardControllerTest.java
 M docs/04-engineering/PROJECT_HANDOVER.md
 M docs/08-project-management/STATUS_REPORT.md
 M docs/DELIVERABLE_REGISTER.md
 M frontend/src/api/catalog.ts
 M frontend/src/api/dashboard.ts
 M frontend/src/components/DashboardShipmentRow.test.ts
 M frontend/src/components/DashboardShipmentRow.vue
 M frontend/src/components/ShipmentFiles.test.ts
 M frontend/src/components/ShipmentFiles.vue
 M frontend/src/components/ShipmentManuals.vue
 M frontend/src/views/DashboardFormalView.test.ts
 M frontend/src/views/DashboardMaintenanceView.vue
 M frontend/src/views/DashboardView.vue
?? deliverables/pjm/ERP129_131_RELEASE_HANDOFF_2026-12-08.md
?? frontend/src/components/ShipmentDocumentPreview.test.ts
?? frontend/src/components/ShipmentDocumentPreview.vue
?? frontend/src/components/ShipmentDocuments.test.ts
?? frontend/src/components/ShipmentDocuments.vue
```
