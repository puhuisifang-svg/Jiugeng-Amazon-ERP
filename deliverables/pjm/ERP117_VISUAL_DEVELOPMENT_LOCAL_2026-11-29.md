# ERP-117 新品开发视觉化：本地实施记录

- 项目：九更亚马逊 ERP
- Owner / 当前写入者：Codex；PJM负责正式交接后的提交与发布
- 状态：本地实现，未提交，待迭代统一验收
- 日期：2026-11-29，Asia/Shanghai
- 需求：[DEL-060 新品开发视觉化 PRD](../../docs/01-product/AMAZON_PRODUCT_DEVELOPMENT_VISUAL_PRD_v2.0_DRAFT.md)

## 授权与工作区

用户明确“开始开发”，历史开发数据不保留。PJM通过OpenClaw确认ERP-117独占实施槽，允许原地重命名分支；不是发布授权。

- 分支：`feature/ERP-117-visual-development`
- 基线：`d352a902667f2970bb9e50668075ab02322d734e`
- 实施提交：未提交。当前工作区包含本轮PRD及应用、测试、运行维护文档改动；无无关修改。
- 本地运行服务继续使用 `jiugeng-mvp`。未提交、推送、合并或部署生产；没有清理生产数据。
- 下一位接手人须重新核对实际分支、工作区与写入者，不能把本记录当作永久写入授权。

## 已实现

| 范围 | 实现与入口 |
| --- | --- |
| 工作台 | `frontend/src/views/DevelopmentWorkbenchView.vue`：图片卡片/紧凑列表，搜索、负责人、站点、阶段、状态、计划日排序，独立详情页及阶段导航；卡片仅加载缩略图 |
| 图片与文件 | `components/development/DevelopmentUpload.vue`、`DevelopmentImage.vue`、`DevelopmentFilePicker.vue`：批量/粘贴/拖放、分块续传、逐项重试、分类/款式、封面/排序、图片与PDF预览、源稿配预览、双图比较及坐标标记 |
| 项目与方案 | `development/VisualDevelopment.java`：独立项目UUID、负责人、草稿/开发/暂停/终止/完成；设计草稿、提交确认、撤回、确认快照及历史版本；规格与验收要求跟随方案冻结 |
| 样品 | 按轮次、款式登记实拍和收样；逐项核对要求、合格/需改进/不合格、最终样品；复核复用另建记录、不覆盖旧结论；新方案清除最终样品选择；免打样需审核权限与证据 |
| 交接 | 每款映射启用产品的启用SKU，全部款式通过且无阻断项才可完成；生成冻结快照及异步ZIP，包含PDF摘要、具名SKU映射、验收及原文件；失败或派生ZIP丢失可重建 |
| 保存反馈 | 同步锁、请求指纹/幂等、乐观修订、无变化不增记录；网络未知保留原请求重试，编辑/上传中保护离页；失败在当前编辑层显示 |
| 跨模块 | 候选通过事件生成独立草稿，保存来源研究快照；候选旧链接经resolver进入新ID；已通过旧候选可显式重新发起，不改变审核结论；首页及生产清单读取新投影 |
| 权限 | 后端读/写/审核/原件下载/资料包导出分权；文件按项目匹配；缩略图、原图、PDF、下载全部鉴权且private/no-store |
| 旧入口 | 原`/product-development/**`与`/development/workbench/**`后端入口返回410；旧创建监听停用；新接口 `/api/v1/development/projects/**` |

界面沿用共享密度和AccessDialog：主操作绿色，次操作白底蓝字，危险动作红色，未修改保存置灰。未改动全局TableViewport、采购、成本或订单行为。

附件原件存受控文件目录/私有对象存储，数据库只存元数据和引用。图片20MB、PDF50MB、源稿200MB、项目2GB；未完成上传24小时后过期。源稿不自动渲染，可关联图片/PDF预览。图片原图与PDF仅显式打开时读取。PDF首屏缩略图在上传完成阶段生成，资料包由单独后台线程生成。

## 本地数据与运行包

1. 在应用V112前备份本地MySQL，压缩完整性及摘要检查成功；备份位于忽略目录 `.local/backups/before-erp117-20261129/`。保留旧JAR、启动脚本和既有存储隔离配置。
2. V112创建四张新表及候选关联列，增加下载/导出权限；迁移本身不删旧数据。
3. 本地执行 [限定旧开发清理脚本](../../scripts/maintenance/erp117-retire-legacy-development.sql)。旧项目、开发工作区、开发修订各5条清至0；旧附件0条。仅删除旧开发专属业务审计，不删除共用安全审计。
4. 清理前后39张保留业务表的内容摘要一致。证据保存在上述备份目录的 `reset-evidence.json`。未重置编号、未删除产品/候选/样品/采购/库存；未物理删除共用附件。
5. 最终本地JAR：`.local/releases/backend/erp117-visual-development-final-20261129/backend.jar`。与首轮ERP-117运行包的全部迁移资源逐字节一致，不产生二次迁移。启动器保留MySQL持久数据、禁用采集任务、`ERP_STORAGE_PROVIDER=local`和生产OSS隔离；开发资料目录为 `.local/runtime/development-files`。
6. `tmux send-keys -t jiugeng-mvp:backend C-c`，确认旧进程退出后，以现有启动器 `tmux respawn-pane` 重启；`curl -fsS http://127.0.0.1:8080/actuator/health` 返回UP。前端继续使用5173 Vite。

## 定向验证

尚未到用户要求交接的统一门禁节点。以下是关键风险定向检查，不代表全量验收。

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| 后端根目录 | `./mvnw -q -Dtest=VisualDevelopmentTest,DevelopmentControllerTest,LaunchWorkbenchTest,SelectionResearchTest,DashboardControllerTest test` | 29通过；覆盖新开发、旧入口关闭、候选独立ID/重建、来源快照、首页及已有首页业务 |
| 后端根目录 | `./mvnw -q -Dtest=VisualDevelopmentTest package` | 最终代码4项通过并打包成功；覆盖图片分块重复/隔离、方案不可变、逐项验收、完整交接与ZIP、重复命令、无修改和冲突 |
| 仓库根目录 | `pnpm --dir frontend exec vitest run src/views/VisualDevelopmentView.test.ts src/views/DevelopmentWorkbenchView.test.ts src/views/CandidateDevelopmentLink.test.ts src/views/DashboardFormalView.test.ts src/views/ProductionDevelopmentView.test.ts` | 15通过；只读、双击、未知结果原请求重试、卡片/筛选、候选链接与首页 |
| 前端目录 | `pnpm exec vue-tsc --noEmit` | 通过 |
| 前端目录 | `pnpm exec eslint src/api/visualDevelopment.ts src/components/development/*.vue src/views/DevelopmentWorkbenchView.vue src/views/VisualDevelopmentView.test.ts src/views/DevelopmentWorkbenchView.test.ts src/views/ProductionDevelopmentView.vue --fix` | 通过；定向格式检查 |
| 仓库根目录 | `node .local/erp117-visual-ui.cjs` | 1440×1000合成数据：卡片、设计、图库、编辑；无横向溢出、无pageerror、无业务写入；未修改保存disabled=true，截图已查看 |
| 仓库根目录 | `bash -n scripts/production/backup.sh` | 通过；生产备份脚本未执行 |
| 仓库根目录 | `git diff --check`、本文及新增索引相对路径检查 | 通过 |

旧开发专属测试按替代模型重写，候选/首页测试保留其业务断言并改用新关联模型，没有将失败用例标记跳过。调查期间发现并修正Spring代理字段访问、历史样品参与当前方案验收、旧fixture污染首页、测试环境无IntersectionObserver等问题。

日志在 `.local/erp117-*-test.log`、`.local/erp117-package.log`；浏览器证据为 `.local/erp117-{cards,designs,gallery,editor}.png`。这些本地文件不进入发布包。

## 统一验收与发布待办

- 用户要求交接后统一运行 `pnpm quality`、`./mvnw clean verify`，检查Modulith边界及完整旧模块回归；本轮没有修改导入契约。
- 按PRD A01–A24做完整验收，重点包括100项目/200文件性能、10MB原图按需加载、并发/断网/权限撤销、源稿容量和损坏文件、1440/1280/800/390多尺寸及焦点/滚动矩阵。当前仅有上述定向证据，不能宣称全部24项已验收。
- PDF采用浏览器原生预览，不承诺设计源稿自动渲染。上传完成时生成缩略图，需在批量大图容量验收中观察耗时；不把上传进度100%当作保存已成功。
- 生产正式发布前PJM核对V112、权限、可写存储目录、私有OSS配置、文件备份与回退演练。MySQL配置默认目录 `/srv/jiugeng/data/development`；[备份脚本](../../scripts/production/backup.sh)增加开发原件归档，排除暂存及可重建ZIP，不将文件打入JAR。
- 生产旧数据清理必须先备份、核对清单和外部引用，再单独执行维护脚本；不随应用启动自动清理。回退若已存在新开发写入，不能直接覆盖整库，需保留新表及新原件。
- 当前只更新本地，线上版本及业务验收状态未核实。PJM后续负责提交、合并、部署和发布核验。
