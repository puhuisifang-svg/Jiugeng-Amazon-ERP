## ERP-178 机会分析「逐词研判」与关键词研究「竞品对照选词」已上线（2026-12-30，PJM）

- 发布范围：14 项前端实现、5 项测试、2 份文档。执行 `shasum -a 256 -c .local/erp178-review/handoff.sha256`，21/21 通过，清单摘要 `65d90541df09283d4d51d9c40e317aacd5de74ead2bd51d4a8dae8b29ba6974b`。暂存区、提交对象与交接清单匹配，含 15 个新增文件。[候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697391628)、[PR 五项检查](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697391242) 通过，[PR #77](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/77) 受保护合入，候选 `d3864cf9e0c90f3f3538b39cfb213899fef3d7dc` 与应用 main `4d4391af705f3d2813f915b841afc38184e0e066` 的 Git 树相同。[主干 CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697892934) 通过。
- [Production 52697892802](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697892802) 首次运行成功，北京时间 14:50:19–14:57:08，共 409 秒。[实际 Deploy 第 6 步](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697892802/job/163091852515#step:6:1) 14:54:54–14:57:04，130 秒（非停机时长）。上传 83,839,911 字节，80 块，1 次状态查询，0 次重试，传输 72.426 秒，激活已确认。接收端确认停写备份及部署版本核验成功。构建前、上传前与发布后回执均为 `ok:true`、`issues:[]`，11 项检查通过，包括数据库及开发文件备份、服务健康、应用版本和 132 项迁移。[独立发布结果](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52698818276) 为 `verified`；短信 `accepted` 仅表示受理，不代表送达。
- 用 `gh run download` 取回同次原包，核对来源、attempt 1 和 SHA-256 `330faaca262b78cbf75559afca8fc69688499cc558308de0c8898ac01141132f`，以 `python3 -B scripts/production/release.py unpack` 校验 435 个文件。JAR 内 1190 项应用类和资源与 ERP-177 正式包一致，含 132 份迁移。主备入口独立无缓存 GET `/version.json` 均为 HTTP 200，revision 与应用 SHA 相同；每端另核验 40 项页面和静态资源，含两个选品路由与 MarketResearchView 的 CSS、JS，摘要全部匹配。
- 在忽略目录 `.local/erp178-pjm.wtnNwi/` 留存核验材料。以发布包和主入口取回的静态资源分别运行 `pnpm exec playwright test --config <证据目录>/check.config.mjs`，两轮各 4/4 通过，覆盖 1280、992、800、360 四档宽度。验收分款排名、带词返回、试算、查词确认及模拟建议采纳。业务接口全部以合成数据拦截，不发起真实鸥鹭收费查询或 Codex 设备任务；未作生产业务写入验收。

## ERP-178 选品两页发布前验证（2026-12-30，Codex）

- 用户明确要求部署线上。分支 `feature/ERP-178-keyword-opportunity-review`，基线 `1c708b8c7339e30a229ee9b113b67c42723fb2a7`，HEAD、origin/main 与 `git ls-remote --exit-code origin refs/heads/main` 一致。本轮 [关键词研究和机会分析](../04-engineering/PROJECT_HANDOVER.md) 共 21 个文件，含前端实现 14 个、测试 5 个、文档 2 个，交接时未提交。无后端、数据库、导入契约变更。
- 在 `frontend` 执行 `pnpm quality` 通过，包含 ESLint、221 个文件 1299 项测试、类型检查和生产构建。已有 PDF 分块超过 500 kB 的提示仍在。复用下文相同代码的生产包 Playwright 2/2 通过结果（1280×800、992×800、360×800）。执行 `pnpm exec playwright test --config=../.local/erp178-review/preflight.config.mjs --output=../.local/erp178-review/preflight-browser --timeout 20000` 补测 800×600，2/2 通过。已复核竞品对照、带词跳转返回、试算操作区、查询确认及模拟建议采纳。未发起真实鸥鹭付费请求或 Codex 设备任务。
- 根目录执行 `git diff --check`、`git diff --cached --quiet`、`git status --short -uall`、`python3 -B .local/erp178-review/handoff-check.py`、`shasum -a 256 -c .local/erp178-review/handoff.sha256`，路径、清单和工作区核对通过，无无关改动或暂存项。交由 PJM 独立验收、提交合并、发布并核查生产部署步骤和目标站版本。

## ERP-178 关键词研究「竞品对照选词」（2026-12-30，Codex，同轮本地追加）

- PJM 确认沿用独占分支 `feature/ERP-178-keyword-opportunity-review`，基线 `1c708b8c7339e30a229ee9b113b67c42723fb2a7`。保留本轮机会分析工作，更新[关键词研究](../../frontend/src/components/oalur/KeywordResearch.vue)、共用选品查询与导航、样式、测试和文档。未提交、未交接、未上线，待业务验收。无后端和数据库变更。
- 支持 1–6 款对照、自然位和广告位切换、行内展开、跨页多选、批量收藏与精准查词、单款词频和流量、周月周期、最近查询和我的词库。缺失或失败时保留成功数据并提示对照不完整。跳转搜产品和机会分析可返回原词表。首次进入无传入条件时读取最近最多三款反查缓存。见[模块路径](../04-engineering/PROJECT_HANDOVER.md)。
- 在 `frontend` 执行 `pnpm exec eslint --max-warnings=0 src/components/oalur/{MarketWords.vue,useMarketWords.ts,Keyword*.vue,useKeywordTable.ts,KeywordResearch.test.ts,research.test.ts} src/views/MarketResearchView.vue e2e/keyword-research.smoke.ts` 通过，`pnpm exec vitest run src/components/oalur/{research,OpportunityReview,KeywordResearch}.test.ts` 通过 3 文件 26 项，`pnpm build` 类型检查和生产构建通过，仍有已有 PDF 分块大于 500 kB 的提示。
- 在 `frontend` 执行 `pnpm exec playwright test e2e/keyword-research.smoke.ts e2e/opportunity-review.smoke.ts --output=../.local/erp178-review/kw-browser --timeout 16000`，生产包 2/2 通过。`pnpm exec playwright test --config=../.local/erp178-review/keywords.config.mjs --timeout 16000 --output=../.local/erp178-review/kw-dev` 对现有本地 Vite 服务执行[关键词研究场景](../../frontend/e2e/keyword-research.smoke.ts)，1/1 通过。覆盖 1280×800、992×800、360×800。使用合成数据和模拟接口，未调用真实收费服务。保留本机构建截图在 `.local/erp178-review/`，不入库。
- 沿用 `jiugeng-mvp`，`curl -s -o /dev/null -w "%{http_code}" http://localhost:5173/selection/keywords` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。根目录 `git diff --check`、新增文档链接与工作区检查通过，无无关变更或暂存项。待用户要求交接时合并执行前端 `pnpm quality` 与对应回归。

## ERP-178 机会分析「逐词研判」（2026-12-30，Codex，本地）

- PJM 分配单写分支 `feature/ERP-178-keyword-opportunity-review`，基线 `1c708b8c7339e30a229ee9b113b67c42723fb2a7`。仅前端与相关测试、文档。本地未提交，未交接、未发布，待业务验收。
- [机会分析](../../frontend/src/components/oalur/OpportunityReview.vue) 按方案一改为左侧词表、右侧当前词详情，支持批量查词、发现相关词、收藏快照与查询组切换、近期查询、参考商品、试算和 Codex 逐项采纳。按需查询先展示本地预估，再由用户确认。沿用原市场接口、权限、试算公式和个人资料存储。详见[模块路径](../04-engineering/PROJECT_HANDOVER.md)。
- 在 `frontend` 下运行 `pnpm exec eslint --max-warnings=0 src/components/oalur/{MarketWords.vue,useMarketWords.ts,Opportunity*.vue,OpportunityReview.test.ts,MarketTrial.vue} src/views/MarketResearchView.vue e2e/opportunity-review.smoke.ts` 通过。`pnpm exec vitest run src/components/oalur/{research,OpportunityReview}.test.ts` 通过 2 文件 19 项。`pnpm build` 类型检查与生产构建通过，保留已有 PDF 分块超过 500 kB 的提示。
- 在 `frontend` 下运行 `pnpm exec playwright test e2e/opportunity-review.smoke.ts --output=../.local/erp178-review/browser --timeout 15000`，生产包 1/1 通过。[场景](../../frontend/e2e/opportunity-review.smoke.ts) 覆盖 1280×800 与 360×800 切词、试算按钮可见、选参考商品、按需确认、模拟 Codex 提交至回传后勾选采纳。浏览器使用合成数据和模拟接口，未触发真实收费查询或设备任务。
- 沿用 `jiugeng-mvp` 本地服务，无数据库变更或重启。`curl -s -o /dev/null -w "%{http_code}" http://localhost:5173/selection/opportunity` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。本地 Vite 浏览器复查 8 个页面状态，无横向溢出、页面异常或未匹配请求。仓库根目录 `git diff --check` 与本节及交接记录新增相对路径检查通过。待用户要求交接时再执行前端 `pnpm quality` 及对应回归，真实鸥鹭查询与 Codex 设备未联调。

## ERP-177 上新巡店分页与覆盖统计已上线（2026-12-30，PJM）

- [PR #75](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/75) 受保护合入 main，线上应用 `d59b04abbb8aab4c8b2e9ffc2e15f1e2df85a861` 与候选 `a457a677ad670324fcf1e8519bfc552748bb328a` 的 Git 树相同。执行 `shasum -a 256 -c .local/erp177-preflight.RzzQRX/manifest.sha256`，工作树、暂存和提交对象均 8/8 匹配，清单 SHA-256 `5b66f014b5b137666ad9e5b320487ff7fc06857852261469cf3c848ba68194fe`。[候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52675311202)、[PR 五项检查](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52675323239)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52676013466) 均通过。
- [Production 52676013503](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52676013503) 首次成功，北京时间 12:04:43–12:12:02，共 439 秒。[实际 Deploy 第 6 步](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52676013503/job/163020495482#step:6:1) 12:09:50–12:11:57，共 127 秒（非停机时长）。上传 83,813,119 字节，80 块、1 次状态查询、0 次重试，传输 74.590 秒，激活已确认。用 `gh run download` 取回本次原包，核实来源、attempt 1、SHA-256 `d1495e6dffbd63647a5bdd8bc101aea2d79eba950c03c8b2c545a3d9d15e0a3a`；`python3 -B scripts/production/release.py unpack` 校验 434 个文件。JAR 应用类和资源与本地 r2 一致，较 ERP-176 正式包仅预期的 5 个 class 变化，132 份迁移摘要不变。
- 接收端日志确认停写备份完成、部署版本核验成功。构建前、上传前和上线后回执均为 `ok:true`、`issues:[]`，11 项检查通过，包括数据库及开发文件备份、服务健康、前后端版本和 Flyway 132 项迁移集合。主备入口独立无缓存 GET `/version.json` 均 HTTP 200 且 revision 等于应用 SHA；两端各另核对 `/watch/stores`、`/index.html` 和 WatchStoresView 的 JS、CSS，均与包内摘要一致。[独立结果报告](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52676995237) 为 `verified`，短信 `accepted` 仅表示供应商受理。核验材料保留在忽略目录 `.local/erp177-pjm.Pg7VS2/`。
- 本次未额外发起收费巡店、修改北京时间每日 08:00 排期或改写历史。新统计只适用于后续运行；每店最多三页，保留历史停止条件。发布核验不等于真实巡店业务验收，不能据此推断全店覆盖。

## ERP-177 上新监控巡店修复发布前验证（2026-12-30，Codex）

- 用户明确要求部署线上。任务分支 `fix/ERP-177-oalur-store-run-audit`，基线 `a89ce12272af40c2964971faf7fb9258e021b1bb`。核对 HEAD、origin/main 和 `git ls-remote --exit-code origin refs/heads/main` 一致。交接范围为 4 个后端源码、2 个测试及 2 份文档，均未提交。仅调整鸥鹭巡店分页与统计，不修改排期、历史任务、前端和数据库结构。
- 在后端工程使用 Java 21 执行 `./mvnw clean verify` 成功，95 个测试套件共 673 项，672 项通过，0 失败，0 错误，1 项外部 OSS 连接探测按环境条件跳过。未发起额外的真实巡店。
- 根目录执行 `git diff --check`、`git diff --cached --quiet`、`git status --short -uall`、`python3 -B .local/erp177-preflight.RzzQRX/check.py` 及 `shasum -a 256 -c .local/erp177-preflight.RzzQRX/manifest.sha256` 核对。无无关文件或暂存内容。全量验证包与本地 ERP-177 r2 包内的应用类及资源一致，较此前 ERP-175 包仅 5 个 class 变化，132 份迁移资源一致。上限仍为每店三页，历史提示保持原记录。提交、合并、生产部署及线上版本验证由 PJM 接管。

## ERP-177 上新巡店排期与分页核对（2026-12-29，Codex）

- PJM 分配独占时段，分支 `fix/ERP-177-oalur-store-run-audit`，基线 `a89ce12272af40c2964971faf7fb9258e021b1bb`。按用户指令在生产已登录界面重排现有监控店铺，再逐页对所选店铺各发起一次巡店。原计划保留已排时间的行为见 V131。保存前核对计划启用状态和原始频率。同值保存受限，先写入未来的两天间隔，再立即保存每天 08:00。手动巡店后逐店回读，均为次日北京时间 08:00。未改生产应用或直接操作数据库。
- 逐店核对批量更新回执、任务状态、前后商品档案、今日事件与待看列表。核对鸥鹭额度设置及上新监控搜索用量差值。使用搜产品的同条件缓存核验各已查页，无额外外部查询。末页误报已复现。部分店铺达到历史停止条件，未查询后续页面，无法据此确认全部在售商品覆盖率。具体业务数值仅向用户反馈。
- 本地修复 [鸥鹭卖家页](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurStorefront.java) 和 [巡店翻页](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchSupplement.java)，将去重、归属校验和停页判断分开。查询结果的原始条数和上游总数由 MarketGateway 标明。WatchCollectionTarget 在现有覆盖记录中补充按阶段的统计。没有数据库迁移。见[巡店排查](../04-engineering/PROJECT_HANDOVER.md)。
- 在后端工程使用 Java 21 执行 `./mvnw -Dtest=CollectionServiceTest,OalurPoolTest test`，49 项通过。补充历史停止和整页重复用例后执行 `./mvnw -Dtest=CollectionServiceTest,OalurPoolTest,WatchControllerTest,WatchNoveltyTest test`，66 项通过，失败、错误和跳过均为 0。`./mvnw -DskipTests package` 成功。核对本地新旧包中 132 份迁移资源路径及 SHA-256 一致，保留原包和启动脚本，沿用原 MySQL 配置和本地自动巡店关闭设置。通过 tmux 的 `jiugeng-mvp` 重启本地后端，确认运行 ERP-177 包。`GET /actuator/health` 为 UP，本地前端 `GET /watch/stores` 为 200，匿名 `GET /api/v1/watch/today` 为 401。
- 复核补充了相邻页仅有一个相同归属匹配、第三页有新商品的用例。现在只有整页可比时才按重复页停止。再次执行 `./mvnw -Dtest=CollectionServiceTest,OalurPoolTest,WatchControllerTest,WatchNoveltyTest test`，67 项通过，失败、错误和跳过均为 0。`./mvnw -DskipTests package` 成功。最终本地包 `.local/releases/backend/erp177-store-audit-20261229-r2/backend.jar` 与原包的迁移校验一致，运行进程确认加载新版，复查健康 UP、页面 200、匿名接口 401。
- `git diff --check` 通过，新增文档中 6 个相对链接已核实。代码及文档未提交、未发布。待交接时执行后端 `./mvnw clean verify`。已有历史任务提示不会随本地修复改写。

## ERP-176 上新监控正式包配色与滚动已上线（2026-12-29，PJM）

- [PR #73](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/73) 已受保护合并。应用 SHA `f925fc7aa708f10013c371209f8ae20636409e09` 与候选 `9fbf7609de15920bdad3887c09f3102e0f48172f` 的 Git 树相同。根目录 `shasum -a 256 -c .local/erp176-release.Ac5UCj/manifest.sha256`、暂存及提交对象 8/8 匹配，清单 SHA-256 `1dce6f61b95416c427ad3cb8bb5d7a9d4261e81e5b346f7c841bc7411298b1b8`。[候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461092881)、[PR 五项检查](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461092509)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461644906) 全部通过。
- [Production 52461644898](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461644898) 首次成功，北京时间 14:06:42–14:14:17（455 秒）。[实际 Deploy 第 6 步](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461644898/job/162293872118#step:6:1) 14:11:59–14:14:12，133 秒，不等于停机时长。传输 83,811,797 字节，80 块、1 次状态查询、0 重试，81.831 秒，激活已确认。原包 SHA-256 `b9df7d87e8fae0b1c1776a7767adcc0963a87f6987215ca9abab8d5a674f5310`；通过 `gh run download` 取回，核对来源、外层摘要及 `python3 -B scripts/production/release.py unpack` 包内 434 项文件。
- 接收端记录停写后数据库备份完成及目标版本验证成功。上传前复验和发布后检查均为 `ok:true`、`issues:[]`。11 项主机检查通过，包括数据库、开发文件备份摘要与压缩完整性、进程及前端版本、服务和健康。Flyway 成功序列与部署前相同（132 项），无新增迁移。[独立结果报告](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52462680233) 为 `verified`；成功短信 `accepted`，只确认服务商受理。
- 两个公网入口独立无缓存 GET `/version.json` 均 HTTP 200 且匹配应用 SHA；每个入口另核对 `/watch/stores`、`/index.html`、27 个 JS 和 11 个 CSS，40/40 与包内摘要一致，包括 `WatchStoresView-CRUcUxYD.css`、`WatchStoresView-CskuoO5r.js` 及产品资料样式。核验脚本、回执与截图在本机忽略目录 `.local/erp176-pjm.tAiYsS/`，不随提交。
- 分别用正式包和主站取回的静态资源运行隔离 Chromium：1440×900、1280×800、800×600、360×800 的列表、快看、店铺管理、AI 快速／批量与十款末项复验各 8/8 通过。首次隔离脚本漏列应用读取的 `/index.html`，补齐该静态 GET 并校验摘要后重跑，无应用修改。首排 5/5/4/2 列，重复品牌栏消失，主按钮蓝底白字，关键按钮／选中项对比度至少 4.5:1，外层滚动差值 0，末款展开可见下一步。正式包 81 个 CSS 已扫描，正式包与主站相关样式浅色、深色系统偏好各 9/9（含产品资料包装图及错误文字）。业务接口均为合成响应，未发起收费巡店、真实 AI 任务或业务写入；不代替真实账号业务验收。

## ERP-176 上新监控生产样式修复与发布前验证（2026-12-29，Codex）

- 用户要求生产构建 UI 确认后部署线上。PJM 分配 `fix/ERP-176-production-ui-styles`，基线 `1f6c4b23e4fa61d31cd3c9bac2a75d38cdc41534`。交接时 8 个文件未提交。移除重复品牌栏，保留全局导航、店铺数和管理入口。上新监控改用明确浅色值，修正外层多余滚动与窄屏批量分析结果被裁切。产品资料包装图背景与错误文字两处同类隐患已处理。无后端、数据、采集、AI 任务或权限改动。见[排查指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 下述前端命令在 frontend 执行，`d="$(cd ../.local/erp176-release.Ac5UCj && pwd)"`。旧 dist 执行 `pnpm exec playwright test watch-inbox --grep 1280x800 --output="$d/before"` 复现主按钮透明。最终 `pnpm quality` 通过 ESLint、219 文件 1283 项测试、类型检查与构建。PDF 现有分块超过 500 kB 的提示仍在。`pnpm exec playwright test --output="$d/final"` 通过 33/33 项。Vite preview 加载生产构建，核对 1440×900、1280×800、800×600、360×800 的浏览、快看、AI 快速与批量分析、店铺管理。新增[浏览器回归](../../frontend/e2e/watch-inbox.smoke.ts)检查颜色、对比度、滚动及末项可见性，并查看生产包截图。
- 本地专项 `pnpm exec playwright test -c "$d/probe.config.mjs" --output="$d/ten"` 生产包满页选择 10 款、滚到底部、展开末款并检查下一步，4/4 通过。`pnpm exec playwright test --config "$d/local.config.mjs" --grep 1280x800` 验证本地开发服务，1/1 通过。浏览器使用合成接口，无真实巡店或生产写入。根目录执行 `node .local/erp176-release.Ac5UCj/palette.mjs` 扫描 81 个构建 CSS 文件，仅新品开发保留配色转换且具备作用域定义。浅色及深色系统偏好各 9 项样式核对通过。
- 根目录执行 `git diff --check`、`git diff --cached --quiet`、`git status --short -uall` 和 `python3 -B .local/erp176-release.Ac5UCj/check.py` 核对范围、链接、构建与文件摘要。无无关文件及暂存项。提交、合并、生产发布及线上验证由 PJM 接管，此处仅记录本地验证。

## ERP-175 上新监控已部署（2026-12-28，PJM）

- [PR #71](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/71) 已合入 main，线上应用为 `bd78e119f484612179fdd69c029336890bcfb525`。交接前清单 SHA-256 为 `225b09cdb4c9441d49b58f8fd7d88b27d78590ab132593d2ecc7b7d1a85d9c86`；仓库根目录执行 `shasum -a 256 -c .local/erp175-release.jGpc15/manifest.sha256` 并核对暂存对象，52 项全部匹配（32 改、20 新）。首次提交 `ed6ea5c8ea31c8228d7ee89e459ff853e0da9cd0`，未提交本地运行包、配置或配对。
- [首轮 CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52325473979) 的同一巡店时间窗口复用断言失败：测试桩含纳秒，与鸥鹭缓存层返回的整秒时间精度不符。隔离库复现后仅调整清单内两个测试，保留单条运行记录断言，补验两次成功、只写一条上新事件以及缓存前后时间一致。后端执行 `./mvnw --batch-mode --no-transfer-progress -Dtest=CollectionServiceTest,OalurPoolTest test` 43/43；`./mvnw --batch-mode --no-transfer-progress clean verify` 664 项，663 通过，1 项可选 OSS 探测跳过。最终候选 `270a267ca4af4bff8499ee780195ff27080b3c20` 的[精确预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52326274809)、[五项 CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52326285793) 和 [main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52327355707) 通过。合并树与候选相同。
- [Production 52327355822](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52327355822) 第一次成功，北京时间 23:35:09–23:40:59，350 秒。[实际 Deploy 第 6 步](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52327355822/job/161839347782#step:6:1) 23:38:51–23:40:56，125 秒，非停机时长。原包 83,809,844 字节，SHA-256 `2cf9eb6126a422e2ddfc7333b069a804e3eb705f6ec65eca00d5a1ec16818fb1`；80 块、1 次状态查询、0 重试，传输 70.768 秒。已用 `gh run download`、`shasum -a 256 -c release.tar.gz.sha256` 及 `python3 -B scripts/production/release.py unpack` 独立核对本版与[前版原包](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51808480942)的来源及全部文件。
- 激活前复验及停写备份完成，接收端返回 `Database backup completed` 和目标 SHA 的 `Deployment verified`。发布后 `result.json` 为 `ok:true`、无问题，11 项主机检查均通过，包括数据库及生产主机新品开发文件备份摘要和压缩校验、服务健康、进程及前端版本。生产 Flyway 成功序列为原 130 项加 V131、V132；包内 SQL 与已演练脚本逐字节一致。未做生产恢复演练，勿盲目降库。
- 双入口独立无缓存 GET `/version.json` 均 HTTP 200 且等于应用 SHA。每个入口的 `/watch/stores`、新视图 JS/CSS 和入口及直接依赖共 26 项均与清单摘要一致。发现、AI、配对和采集状态接口匿名读取均为 401。使用此次包和全拦截合成接口复跑 Playwright 1280×800、800×600、360×800，3/3 通过。[独立回执](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52328408128) 为 `verified`，短信 `accepted` 仅确认服务商受理。
- 生产环境登录后可见上新列表、历史档案与 AI 记录入口，前后店铺总数一致。上线前管理员同步页显示已连接；上线后验收机锁屏，后台页会跳过状态读取，未取得新的连接回执，不能据默认“待连接”断定失效。核查时两个在运行的开发机桥接均指向回环地址，生产未迁入本地配置、配对或业务库；未发起额外付费巡店、生产配对或写单。迁移语义和核验边界详见[工程交接](../04-engineering/PROJECT_HANDOVER.md)。以下为发布前阶段记录。

## ERP-175 发布前验证与交接（2026-12-28，Codex）

- 用户明确授权部署线上。分支 `feature/ERP-175-oalur-novelty-monitoring`，基线 `1fd340e23b563a868d7f80d1cf826cb51212574d`。32 项已跟踪改动、20 项新文件，均未提交。范围为上新监控、鸥鹭增量巡店、个人标记、Codex 单款与批量初筛及共用配对接口扩展。产品监控、候选池和新品开发业务流程保持不变。见[工程交接](../04-engineering/PROJECT_HANDOVER.md)。
- 后端目录执行 `./mvnw clean verify` 构建成功，664 项中 663 项通过，0 失败、0 错误。外部 OSS 连通性探测因未开启 ERP_OSS_PROBE 跳过。MySQL 配置测试禁用 Flyway，空 H2 库异步清理日志出现一次 DEVELOPMENT_FILE 缺表，未导致测试失败。未修改导入契约。
- 修复手机端排序文字截断，复用全局下拉箭头和留白。前端目录重跑 `pnpm quality`，ESLint、219 文件 1283 项测试、类型检查及构建通过，保留 PDF 分块超过 500 kB 的构建提示。执行 `d="$(cd ../.local/erp175-release.jGpc15 && pwd)"` 和 `pnpm exec playwright test --output="$d/pw-final"`，生产构建 30 项通过。
- 同一前端目录执行 `pnpm exec playwright test --config "$d/matrix.config.mjs"`，基于[上新用例](../../frontend/e2e/watch-inbox.smoke.ts)的 1280×800、800×600、360×800 专项矩阵均通过。核对排序文字、卡片、配对刷新、单款与批量复用、转候选与撤销、历史入口。矩阵使用合成数据，真实开发机验证见下节。
- 根目录执行 `git diff --check`、`git diff --cached --quiet`、`git status --short -uall` 和 `python3 -B .local/erp175-release.jGpc15/check.py`，核对范围、新文件空白、文档链接及构建标记，生成文件摘要，无无关项或已暂存文件。请 PJM 备份数据库和原包，顺序核对 V131、V132、旧任务停用、巡店来源和首次调度。生产鸥鹭配置与开发机配对需独立核对，不额外发起收费巡店。提交、合并、部署及生产版本核验由 PJM 接管，此处仅记录本地证据。

## ERP-175 上新监控开发机真实回传验收（2026-12-28，Codex 本地追加，未提交）

- 继续同一分支及独占任务。用户授权用本地历史档案进行实际分析与回传。Safari 正式入口和开发机指向本地，使用页面生成的任务编号及 jiugeng_erp 的 jg_pair、jg_claim、jg_preview、jg_return。单款面板自动收到建议。三款混合批次复用一份，分次回传后进度为 1/3、2/3、3/3，续领指令只含未完成任务。刷新后记录与商品对应。
- 修正配对过期及切换设备时的状态提示，未配对时先引导配对。首次领取补查迟到的缓存图片，按有效款式过滤记录后再统计与分页。单款与批量共用组件和任务通道。未改变其他业务模块。见[工程交接](../04-engineering/PROJECT_HANDOVER.md)。
- 后端模块执行 `./mvnw -Dtest=WatchControllerTest,CodexTaskControllerTest,ApplicationModulesTest package`，22 项通过，含主图延迟、续领附件一致与移除店铺的统计测试。frontend 执行 `pnpm exec vue-tsc --noEmit --pretty false`、`pnpm exec eslint src/components/WatchDiscovery.vue src/components/WatchScan*.vue src/composables/{watchScan,useWatchScan,useWatchScanAi,watchScan.test}.ts src/views/WatchStoresView.vue e2e/watch-inbox.smoke.ts --max-warnings=0` 通过。`pnpm exec playwright test --config ../.local/erp175-browser/watch.config.mjs` 1 项通过，含模拟未配对、配对与解除后刷新。
- 备份本地原运行包，原 tmux 后端窗格加载新包，cmp 一致，数据库保持 V132。/actuator/health 为 UP，前端 /watch/stores 返回 200。重启后真实混合批次 2/2，复用 1 份，单款重开没有重复任务。界面与库内均核实 4 份已返回草稿，各含 6 个字段，4 张预览成功，待领取及分析中均为零。查看标记、档案与发现事件数量未变。未触发收费巡店、加入监控或转候选。git diff --check 通过，未暂存。完整门禁仍在迭代交回时执行，未上线。

## ERP-175 上新监控看图粗筛与 AI 分析（2026-12-28，Codex 本地追加，未提交）

- 同一 PJM 任务与写入时段，分支 feature/ERP-175-oalur-novelty-monitoring，基线 1fd340e23b563a868d7f80d1cf826cb51212574d。此项替代上一条中浏览与对比的界面方案。沿用鸥鹭增量巡店、历史档案和店铺管理。实现分款后分页、个人标记、快看、单款和批量 AI、开发机领取及回传，见[工程交接](../04-engineering/PROJECT_HANDOVER.md)和[界面规则](../ui/UI_STANDARD.md)。扩展共用配对和任务分发，产品监控、候选池及新品开发的界面与业务流程未改动。
- 后端模块执行 `./mvnw -DskipTests compile` 和 `./mvnw -Dtest=WatchControllerTest,CodexTaskControllerTest,ApplicationModulesTest package` 均成功，21 项通过。覆盖分款、标记冲突回滚、配对、权限、结果校验及重复提交。仓库根目录执行 `node --test scripts/codex/jiugeng-new-product.test.mjs`，4 项通过。
- frontend 执行 `pnpm exec vitest run src/composables/watchScan.test.ts src/views/WatchStores*.test.ts`，3 个文件 19 项通过。`pnpm exec vue-tsc --noEmit --pretty false` 与 `pnpm exec eslint src/components/WatchDiscovery.vue src/components/WatchScan*.vue src/composables/{watchScan,useWatchScan,useWatchScanAi,watchScan.test}.ts src/views/WatchStoresView.vue e2e/watch-inbox.smoke.ts --max-warnings=0` 通过。
- frontend 执行 `pnpm exec playwright test --config ../.local/erp175-browser/watch.config.mjs`，[浏览器用例](../../frontend/e2e/watch-inbox.smoke.ts) 1 项通过。使用本地 Vite、合成商品及拦截的接口，验证桌面五列、单款和批量复用、查看依据、记录、快看、放大、选变体、撤销、店铺管理、窄屏及历史入口。未用真实业务账号下发任务或回传。
- MySQL 迁移前通过 mysqldump 备份并执行 gzip -t，保留旧包和配置。原 jiugeng-mvp 后端窗格已加载本地新包，cmp 与构建产物一致。Flyway V132 成功，商品档案及事件总数前后一致。`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，前端 /watch/stores 返回 200，未认证访问发现和 AI 接口均为 401。git diff --check 通过，暂存区为空。
- 本地沿用暂停自动巡店设置。未调用真实收费采集，尚未验收实际店铺新发现、父体覆盖率和真实开发机回传。累计迭代交回 PJM 时待执行 `./mvnw clean verify`、`pnpm quality` 及完整回归和浏览器矩阵。未提交、推送、合并或上线。

## ERP-175 上新监控重做（2026-12-28，Codex 本地，未提交）

- PJM 分配 feature/ERP-175-oalur-novelty-monitoring，基线 1fd340e23b563a868d7f80d1cf826cb51212574d。上新专用调度、鸥鹭卖家搜索、V131、店铺商品浏览与对比、个人标记已在本地实现。产品监控、候选池、新品开发业务流程未改动。详见[工程交接](../04-engineering/PROJECT_HANDOVER.md)。
- 后端模块运行 ./mvnw -Dtest=CollectionServiceTest,ApifyAdapterTest,AmazonPublicAdapterTest,WatchControllerTest,OalurPoolTest,WatchNoveltyTest,ApplicationModulesTest package，89 项通过，构建成功。模拟接口验证历史去重、新店建档、限页、日期分类、跨日缓存、权限、标记隔离和暂停保护。
- frontend 运行 pnpm exec vitest run src/views/WatchStores*.test.ts src/components/Watch*.test.ts src/composables/{watchDiscovery,useCollectionStatus}.test.ts src/api/watchApi.test.ts，7 个文件 49 项通过。pnpm exec vue-tsc --noEmit --pretty false 通过。变更文件 ESLint 无警告。
- frontend 运行 pnpm exec playwright test --config ../.local/erp175-browser/watch.config.mjs，执行 [watch-inbox.smoke.ts](../../frontend/e2e/watch-inbox.smoke.ts)，1 项通过。以合成账号与拦截请求验证店铺筛选、同父体合并、单款查看、并排对比、大图、留意后前进、撤销、搜索、窄屏切换与管理返回。
- 本地 MySQL 迁移前通过 mysqldump 备份并执行 gzip -t，保留原运行包与配置。tmux 的 jiugeng-mvp 原后端窗格加载新包，cmp 与构建产物一致。Flyway 版本 131，商品及事件总数迁移前后一致，店铺计划全部切换，已无活动旧任务。健康检查 UP，前端 /watch/stores 返回 200，未认证发现接口 401。git diff --check 通过，暂存区为空。
- 仅本地部署，无真实收费巡店，自动巡店在本地启动配置中暂停。浏览器无现成登录会话，真实账号巡店覆盖率、返回新鲜度、分页顺序和实际扣费尚未验收。交回 PJM 前待按累计差异执行 ./mvnw clean verify、pnpm quality 及完整回归和浏览器矩阵。未推送、合并或发布。

## ERP-174 发布前验证与交接（2026-12-25，Codex）

- 用户明确要求部署线上。分支 `fix/ERP-174-oalur-development-ui`，基线 `cd795b4b328c026e50fec39733cd469a5f675189`。本轮共 12 个文件，含下方两节的鸥鹭同步、市场依据与项目记录，均未提交。仅前端及文档，无数据库迁移、后端或导入契约变更。提交、合并、生产部署及验收回执交 PJM 负责，以下本地检查不代表已上线。
- 临时目录 `d=/tmp/erp174-release.T5P0ww`。前端目录执行 `pnpm quality`，ESLint、218 个文件 1279 项测试、类型检查及生产构建通过。保留 PDF 相关分块超过 500 kB 的构建提示。`pnpm exec playwright test --output="$d/pw"` 在本地构建产物上 29 项通过。
- 前端目录执行 `for size in 1280:800 800:600 360:800; do for f in sync history; do node "$d/$f.cjs" ${size%:*} ${size#*:} || exit 1; done; done`。桌面及窄屏的表头吸顶、同步模式与重复计费确认、诊断详情、市场观察原文、市场快照对比和试算、项目记录检索与底部操作通过。手机首次检查误用了桌面表格纵向滚动断言，根据既有窄屏样式改验页面纵向滚动、表格横向滑动和末列可见性后，单独重跑 360×800 两个脚本通过。合成账号及模拟接口，未发起付费同步或写入业务数据。
- 根目录执行 `git diff --check`、`git diff --cached --quiet`、`git status --short -uall`、`python3 -B "$d/check.py"`，核对基线、12 个改动文件、未跟踪组件空白、文档链接及产物功能标记，生成 `manifest.sha256`。无无关项或已暂存文件。

## ERP-174 同轮追加 · 新品开发详情项目记录（2026-12-25，Codex 本地）

- PJM 已确认本客户端继续独占写槽。分支 `fix/ERP-174-oalur-development-ui`，基线 `cd795b4b328c026e50fec39733cd469a5f675189`，保留下方同轮改动。仅本地，未提交、推送或发布。
- [工作台](../../frontend/src/views/DevelopmentWorkbenchView.vue)将[项目记录](../../frontend/src/components/development/ProjectHistoryDialog.vue)改为按北京时间分组的时间线，支持搜索、时间排序、展开长标题和在弹窗中核对结果不确定的原请求。资料和归档入口置顶，项目管理操作固定在底部。清理[旧样式](../../frontend/src/styles/visualDevelopment.css)并补充[交互测试](../../frontend/src/views/VisualDevelopmentView.test.ts)和[界面规范](../ui/UI_STANDARD.md)。未改写项目记录、后端或权限。
- 前端目录执行 `pnpm exec eslint --max-warnings=0 src/components/development/ProjectHistoryDialog.vue src/views/DevelopmentWorkbenchView.vue src/views/VisualDevelopmentView.test.ts`、`pnpm exec vitest run src/views/VisualDevelopmentView.test.ts`（14 项通过）和 `pnpm run typecheck`，均通过。
- 前端目录执行 `node /tmp/erp174-history.Ho70WG/history.cjs`，使用本地 Vite、隔离 Chromium 和模拟接口验证长标题展开与收起、空记录、搜索与排序、单一滚动区、底部操作、资料与归档入口、Esc 关闭及焦点返回。无页面异常或实际业务写入。本机截图放在忽略目录 `.local/erp174-ui/`。`tmux has-session -t jiugeng-mvp` 成功，`curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/product-development` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。
- 仓库根目录检查 `git diff --check`、新增文件空白和文档链接、`git diff --cached --quiet`、`git status --short -uall`。交接时仍需按整轮变更执行 `pnpm quality`、相关回归和多尺寸验收。

## ERP-174 鸥鹭同步与新品开发市场依据（2026-12-25，Codex 本地）

- PJM 分配独占写槽。分支 `fix/ERP-174-oalur-development-ui`，基线 `cd795b4b328c026e50fec39733cd469a5f675189`。仅本地，未提交、推送或上线。
- [同步页](../../frontend/src/views/OalurSyncView.vue)按模式显示预估和计费确认，分开显示主结果与扩展缺项，原始脱敏诊断可从明细查看。新品开发[选品分析](../../frontend/src/components/development/DevelopmentStudio.vue)使用[市场参考](../../frontend/src/components/development/DevelopmentMarket.vue)统一核对转入与最新数据、试算、选样和来源。[市场观察](../../frontend/src/components/development/MarketObservation.vue)仅在展示时拆分转入字段，原文仍按原请求保存。见[界面规范](../ui/UI_STANDARD.md)。无后端、迁移、计费或权限变更。
- 前端目录运行 `pnpm exec vitest run src/components/{development/DevelopmentStudio,oalur/Oalur}.test.ts`，2 个文件共 26 项通过。`pnpm exec eslint --max-warnings=0 src/views/OalurSyncView.vue src/components/development/{DevelopmentStudio,MarketObservation,DevelopmentMarket}.vue src/components/{development/DevelopmentStudio,oalur/Oalur}.test.ts` 和 `pnpm run typecheck` 通过。
- 前端目录运行 `node /tmp/erp174.BX4kBE/preview.cjs`，本地 Vite + 隔离 Chromium，接口均拦截，合成数据验证诊断入口、切换模式、强刷确认重置与取消、市场观察原文、快照对照、销量时段、试算、评论、来源及收起。无页面异常、无意外请求，未触发真实同步。截图在本机忽略目录 `.local/erp174-ui/`。沿用 `jiugeng-mvp` 的前端热更新。请求 `http://localhost:5173/selection/oalur` 与 `http://localhost:5173/product-development` 均为 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。
- 根目录执行 `git diff --check`、新增文件空白与文档路径检查、`git diff --cached --quiet` 及 `git status --short -uall`。交接前按迭代约定统一执行 `pnpm quality`、相关浏览器回归和多尺寸验收。

## ERP-172、ERP-173 已部署（2026-12-25，PJM）

- [PR #68](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/68) 合入，线上应用 `a14c9dda21e898d67f53a0e0c3aa04a2c709f990`。[Production 51744498713](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744498713) 实际部署成功，双入口版本、库及本地文件备份、健康和 130 项迁移集合通过。无新增迁移，短信仅确认受理。
- 两个鸥鹭配置页及相关静态资源已核对，三个视口下用隔离的发布包和合成管理员验证了入口。真实登录权限、私有 OSS 可用性、候选池与新品开发图片实际速度待已授权浏览器核验；未生成密钥、改绑定或额度。见[正式回执](../../deliverables/pjm/ERP172_173_PRODUCTION_RELEASE_2026-12-25.md)。以下交接及本地记录为历史阶段。

## ERP-172、ERP-173 发布前验证与交接（2026-12-25，Codex）

- 用户明确授权上线，要求发布成功后核验鸥鹭配置入口和图片速度。PJM 接管前分支 `feature/ERP-172-173-oalur-image-delivery`，基线 `97f8b0178f5f0f73913214cb711e5a0449271380`。38 项已跟踪变更和 6 个新增文件，全部未暂存、未提交。范围见下方本地记录。没有依赖、生产开关、导入契约或迁移调整。
- 后端目录 `./mvnw clean verify` 成功，670 项中 669 通过，失败与错误均为 0，外部真实存储连接检查 `OssConnectivityTest` 条件跳过 1 项。前端目录 `pnpm quality` 通过，218 个文件共 1272 项通过，含静态检查、类型检查及生产构建。前端目录 `pnpm exec playwright test --output=/tmp/erp173-release.CRbhVu/pw` 全部 29 项通过。
- 临时目录 `d=/tmp/erp173-release.CRbhVu`。前端目录执行 `for size in 1280:800 800:600 360:800; do node "$d/matrix.cjs" ${size%:*} ${size#*:} || exit 1; done`，三种视口均通过。合成会话覆盖两个入口、首配与恢复、切换绑定方式、两类候选图、放大与预览复用，未访问外部账号或真实云端。根目录执行 `python3 -B "$d/artifact.py"`，实际构建产物包含新增前后端功能，130 项迁移匹配发布契约及本地运行包。
- `git diff --check`、`git diff --cached --quiet`、`git status --short -uall` 和 `python3 "$d/manifest.py"` 核验范围、新文件空白、文档链接和文件摘要。提交、合并、备份、上线和版本凭证交由 PJM。核验时只查看入口与现有图片，不生成生产密钥、不改绑定、不触发同步或付费探测。交接时尚无线上验收结论。

## ERP-172、ERP-173 鸥鹭密钥与图片存储（2026-12-25，Codex 本地）

- PJM 授予独占本地写槽，分支 `feature/ERP-172-173-oalur-image-delivery`，基线 `97f8b0178f5f0f73913214cb711e5a0449271380`。本轮未提交，未推送，未申请发布。范围及恢复说明见[工程交接](../04-engineering/PROJECT_HANDOVER.md)与[界面规范](../ui/UI_STANDARD.md)。
- ERP-172 修复未配密钥时「连接 API」被禁用的问题。管理员可从同步页或额度设置页进入。分离密钥初始化和账号验证，增加初始化审计、版本校验、已有密文恢复保护。无商品也能进入，旧任务不阻挡恢复说明。
- ERP-173 手传候选图保留原件并增加私有 OSS 存储和历史图按需补齐。采集图从已有镜像生成卡片预览，候选详情和开发总览复用，放大才请求原图。开发文件按需合并本机缺失文件的回源。Codex 提交候选图只查文件信息，领取预览仍校验归属。会话缓存复用于候选、开发和资料库预览。
- 后端目录执行 `./mvnw -Dtest=OalurSyncTest,OalurBudgetTest,CandidatePicturesTest,ImageDeliveryTest,CodexTaskControllerTest,VisualDevelopmentTest,ApplicationModulesTest package` 成功，64 项通过，无失败或跳过。覆盖管理员权限、重复生成、错配密钥、上传回滚、原件完整、旧图补齐、服务异常、跨记录访问、条件请求、模块边界等。
- 前端目录执行 `pnpm exec vitest run src/components/{oalur/Oalur,AuthenticatedCatalogImage,launch/{CandidatePicture,CandidateQuickPick},development/DevelopmentStudio}.test.ts src/views/{OalurQuotaView,CandidateWorkbenchView}.test.ts src/utils/catalogImageCache.test.ts src/api/privatePreview.test.ts`，9 个文件 65 项通过。`pnpm run typecheck` 通过。修复全角空格与模板换行后，前端目录执行 `{ git diff --name-only --relative -- src; git ls-files -o --exclude-standard -- src; } | grep -E '\.(vue|ts)$' | xargs pnpm exec eslint --max-warnings=0` 通过。
- 对比前后两个包的 117 个数据库迁移脚本，名称与内容均一致。保留前版程序与启动配置，使用现有 `jiugeng-mvp` 后端窗口和原 MySQL、本地存储配置切换到 `erp172-173-oalur-images-20261225`。监听进程指向新 JAR，Vite 沿用原窗口。`curl -fsS http://localhost:8080/actuator/health` 返回 UP，`curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/selection/oalur` 返回 200。匿名访问状态、初始化、候选图、外链预览、开发缩略图均为 401。
- 在前端目录执行隔离脚本 `node /tmp/erp172-local.nQEmZn/browser.cjs`。Chromium 1366×800、合成账号、拦截全部 API。首次连接、两种绑定模式、额度设置入口、密钥恢复保护、卡片到详情再放大通过。开发及资料库 6 次预览调用合并为 2 个请求，无页面异常。未写入真实密钥或账号，未发起真实鸥鹭请求，OSS 读写为隔离测试，未验证线上性能。
- `git diff --check`、新增文件空白检查、新增文档链接路径核对及 `git status --short` 复核通过。无无关暂存或工作区变更。按迭代约定，正式交接时合并执行 `./mvnw clean verify`、`pnpm quality` 和受影响界面回归。生产首次连接、密钥独立备份和真实私有存储检查留待上线时处理。

## ERP-163～171 已生产发布（2026-12-25，PJM）

- [发布 PR #65](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/65) 已合并，[Production 51738387018](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51738387018) 实际deploy成功。线上应用 `e8dd7280d782892769d96df69468814caa30c9d4`，双公网版本HTTP200且匹配；健康、库/文件备份及130项实际迁移集合（含V119～130）通过。
- 用户授权本轮全量发布，Codex 依据 ERP-165 r9/r11 的既有变更范围澄清交接措辞，保留候选的 STORE Apify 优先与鸥鹭补缺，未另改预算或生产开关；未改预留机制，未付费探测。鸥鹭独立密钥/绑定尚未独立核验，不宣称已绑定。
- 短信accepted仅代表受理。实际deploy134秒、完整流程392秒、上传零重试。[完整发布证据](../../deliverables/pjm/ERP163_171_PRODUCTION_RELEASE_2026-12-25.md)保留精确SHA、迁移、最终报告及验收边界。下方本地/交接记录为历史阶段，不代表当前未发布。

## ERP-163 至 ERP-171 统一验证与发布交接（2026-12-25，Codex）

- 用户已授权本轮全量上线，委托持续协调至发布完成。分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。正式交接时 101 个已跟踪修改和 165 个新文件，均未暂存或提交。涉及产品与资料库、新品开发、定样及样品、候选池、鸥鹭至 r14、首页发货、产品与上新监控、报关单只读入口。包含[开发机连接器](../../scripts/codex/README.md)。此处为本地验证记录，提交、合并、部署及生产回执由 PJM 接手。
- 前端目录 `pnpm quality` 通过，217 个文件 1265 项通过，含 ESLint、类型检查和生产构建。首轮 1 个历史候选测试依赖旧标题，更新为检查新标题和空白、格式异常两种快照的四项占位。保留大分块提示。`pnpm exec playwright test --output=/tmp/erp171-release.OXs7zu/pw-pw2` 29 项通过，覆盖 1280、800、360 等视口。首轮样品测试遗漏新增的待交接 GET 请求，补全模拟后重跑全部，`pnpm run lint && pnpm run typecheck` 复核通过。
- 后端目录 `./mvnw clean verify` 成功，661 项中 660 通过，0 失败、0 错误，外部 OssConnectivityTest 条件跳过 1 项。首轮发现关闭 Flyway 做配置验证时鸥鹭仍查询未建立的表，已将启动回填限定在启用迁移时运行，增加双回填标记回归，保留原配置验证。迁移 V119–V130 为本轮新增，测试库从空库完成 130 项迁移。通过 deploy_contract.requirements 和 zipfile 核对打包清单，117 个 SQL 和 13 个 Java 迁移齐全。未改生产工具和依赖。
- 仓库根目录 `node --test scripts/codex/jiugeng-new-product.test.mjs` 4 项通过，`for file in scripts/production/*.sh; do bash -n "$file" || exit 1; done`、`python3 -m unittest discover -s scripts/production -p 'test_*.py'` 64 项及 `ERP_LOCAL_SECRET_DIR=/tmp/erp171-release.OXs7zu/compose-empty docker compose config --quiet`（空占位）通过。导入契约测试目录执行 `npm ci --ignore-scripts && npm test && python3 validate_contract.py` 通过。无导入契约改动。
- 本地临时目录 `d=/tmp/erp171-release.OXs7zu`。合成数据运行 `for m in ui167 ui168 ui169 ui170; do node "$d/$m.cjs"; done` 和 `node "$d/home.cjs" <宽> <高>`（1280×800、800×600、360×800）均通过，涉及订单备注、国内外发货、部分转入、候选与监控详情。仅移除另两个新增文件末尾空行。`git diff --check` 和 `python3 "$d/manifest.py"` 核验改动路径、文档相对链接、新文件空白和文件摘要，无无关项。未进行真实订单操作、外部付费采集或生产账号配对。
- 生产执行前核对基线、独立配置和主机工具，备份数据库及文件，保留旧包与配置。新增迁移后不可直接降库，失败按实际迁移集合前向修复。鸥鹭需单独核对生产密钥文件及绑定，不复制本地凭据、令牌、额度或业务库。生产发布与外部服务授权、业务验收分别记录。实际部署步骤、迁移集合、健康、两个入口版本及通知结果以 PJM 后续回执为准。

## ERP-171 报关单号与详情只读入口修复（2026-12-25，本地）

- PJM 确认沿用独占写槽和分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，保留已有 220 项累计修改。未提交、推送或发布。
- [报关管理](../../frontend/src/views/CustomsDocumentsView.vue)原先直接按写权限打开单据。单号和详情现固定只读，编辑入口仅在有写权限且单据未作废、文件未完成时显示。[单据弹窗](../../frontend/src/components/CustomsDocumentEditor.vue)继续按详情返回的状态锁定，查看模式直接展示本票保存的发货人，允许查看商品资料和按原权限导出。新建、复制及文件上传流程不变。
- 在 `frontend` 运行 `pnpm exec vitest run src/views/CustomsDocumentsView.test.ts src/components/CustomsDocumentEditor.test.ts`，2 个文件 53 项通过。`pnpm exec eslint --max-warnings=0 src/views/CustomsDocumentsView.{vue,test.ts} src/components/CustomsDocumentEditor.{vue,test.ts} e2e/customer-customs-picker.smoke.ts` 和 `pnpm run typecheck` 均通过。
- 在现有本地 Vite 上运行 `pnpm exec playwright test --config=/tmp/erp171.playwright.cjs customer-customs-picker.smoke.ts -g 'customs validation'`，1 项通过。临时配置使用本地 5173，单 worker 的 Chromium 直接运行[报关冒烟测试](../../frontend/e2e/customer-customs-picker.smoke.ts)。以模拟接口核对单号、详情、商品只读、关闭、编辑、核对和失败定位，未写入业务数据。
- `curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/compliance/customs` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP，`git diff --check` 通过。累计改动的完整质量检查、回归和多视口验收待用户要求交接时统一执行。

## ERP-170 上新监控与店铺详情（2026-12-25，本地）

- PJM 确认同轮独占写入，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留已有 216 项累计修改。本次仅相关前端、测试及文档，未提交、未推送、未发布。
- [上新监控](../../frontend/src/views/WatchStoresView.vue)在搜索结果内筛选今日有新品或有上架的店铺，可按新品、上架和开始监控时间排序。汇总失败时区别缺失与真实零值。[店铺详情](../../frontend/src/components/WatchStoreDetail.vue)优先展示近 7 天上架记录，无近期发现时看在线产品。区分发现与首次可用日期，展示最近跟踪建议、评分人数、来源及核实操作。点击统计切换商品范围，日期核实在行下展开。添加监控成功或目标已存在时可按权限打开产品监控，保留转候选与店铺设置。
- [跟踪建议](../../frontend/src/composables/watchDiscovery.ts)只依据已有观测、事件和日期。最近观测按实际最大值展示，纯事件缺快照时不能加入候选。近 7 天、首次可用至今不超过 14 天和 48 小时为初筛参考，保留服务端 60 天新品规则，不根据评分推算销量。
- 在 `frontend` 运行 `pnpm exec vitest run src/views/{WatchStoresView,WatchStoresActions}.test.ts src/components/{WatchStoreDetail,WatchNovelty}.test.ts src/api/watchApi.test.ts src/composables/watchDiscovery.test.ts`，6 个文件 36 项通过。`pnpm exec eslint --max-warnings=0 src/views/{WatchStoresView.vue,WatchStoresActions.test.ts} src/components/{WatchStoreDetail.vue,WatchStoreDetail.test.ts,WatchNovelty.test.ts} src/composables/watchDiscovery.ts src/composables/watchDiscovery.test.ts`、`pnpm run typecheck` 及仓库 `git diff --check` 通过。
- 在现有 Vite 上以 Playwright Chromium 和隔离示例数据验证店铺筛选、近 7 天记录、优先跟踪、待核实展开、回车搜索、产品监控链接、加入候选、关闭重进、980 像素详情无横向遮挡。未触发真实外采、鸥鹭请求或业务写入。`curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/watch/stores` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 状态 UP。累计迭代全量门禁、回归及正式视口检查待用户要求交接时执行。

## ERP-169 产品监控机会初筛与详情（2026-12-25，本地）

- PJM 确认同轮独占写入，沿用 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留已有 214 项累计修改。本轮仅前端、测试和文档，未提交、未推送、未发布。
- [产品监控](../../frontend/src/views/ProductMonitoringView.vue)默认机会速览，支持本页优先跟进排序、恢复原序、切换原有 19 列和返回时恢复滚动位置。[详情](../../frontend/src/components/ProductMonitorDetail.vue)显示判断依据、下一步、口径与来源，按当前页顺序逐款查看。保留商品资料、图库、历史、更新、补录和权限控制，复用加入候选操作。销量和关键词按有效数据展示。
- [初筛规则](../../frontend/src/components/oalur/monitorInsight.ts)为前端建议，未针对具体类目校准。明确区分手填、API、父体预估与子体购买标识。手填值无独立时间，需人工确认。未加入自动转候选或发起付费同步。
- 在 `frontend` 执行 `pnpm exec vitest run src/views/{ProductMonitoringView,ProductMonitoringProgress}.test.ts src/components/{ProductMonitorDetail,launch/CandidateDemand,oalur/Oalur,oalur/monitorInsight}.test.ts`，6 个文件 35 项通过。`pnpm exec eslint --max-warnings=0 src/views/ProductMonitoringView.vue src/components/{ProductMonitorDetail.vue,launch/CandidateDemand.vue,oalur/monitorInsight.ts} src/components/oalur/monitorInsight.test.ts src/views/ProductMonitoringView.test.ts src/components/ProductMonitorDetail.test.ts` 和 `pnpm run typecheck` 均通过。仓库 `git diff --check` 通过。
- 现有 Vite 服务上用 Playwright Chromium 加载实际组件和样式，以隔离模拟数据验证本页排序、切换视图保持勾选、详情逐款切换、资料及历史、单款加入候选与链接、补充数据缺失、窄栏和双向滚动恢复。未调用真实鸥鹭服务，未写入业务数据。`curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/product-monitoring` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 状态 UP。累计迭代全量门禁、回归、正式视口验收待用户要求交接时执行。

## ERP-168 候选池与候选详情布局（2026-12-25，本地）

- PJM 确认同轮独占写入，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留接手时已有的 214 项累计改动，未提交、未推送、未发布。
- [候选池](../../frontend/src/views/CandidateWorkbenchView.vue)统一卡片标题、价格、星级和近月购买的对齐方式。[候选详情](../../frontend/src/components/launch/CandidateQuickPick.vue)桌面左右独立滚动，市场参考合并来源入口，保留手填、核对、采纳和来源日期。销量与关键词、成本试算、评论样本及数据来源在右栏切换。试算按四组展示，AI 资料选择独立排列。缺月只显示覆盖进度，完整年度展示季节指标。
- 在 `frontend` 执行 `pnpm exec vitest run src/views/CandidateWorkbenchView.test.ts src/components/launch/{CandidateAssessmentDialog,CandidateQuickPick,CandidateDemand,candidateFacts}.test.ts src/components/oalur/{Oalur,research}.test.ts`，7 个文件、62 项通过。`pnpm exec eslint --max-warnings=0 src/views/CandidateWorkbenchView.{vue,test.ts} src/components/launch/{CandidateAssessmentDialog.vue,CandidateBrief.vue,CandidateQuickPick.vue,CandidateDemand.vue,CandidateQuickPick.test.ts,CandidateDemand.test.ts,CandidateAssessmentDialog.test.ts} src/components/oalur/{MarketExtras,MarketTrial}.vue` 零警告，`pnpm run typecheck` 通过。仓库根目录 `git diff --check` 通过。
- 在现有 Vite 服务上用 Playwright Chromium 加载实际组件及样式，以隔离的模拟数据核对五列卡片、来源展开、手动录入面板、试算切换后保留采购价、评论与来源入口、16 像素复选框、5 和 12 个月两种展示及窄栏溢出。未调用真实鸥鹭服务，未写入业务数据。`curl -fsS -o /dev/null -w '%{http_code}' http://localhost:5173/selection/candidates` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。本次未改后端和数据库。全量门禁、全回归和浏览器视口矩阵留待本轮交接。

## ERP-167 首页客户编码与发货备注（2026-12-25，本地）

- PJM 确认沿用本轮独占写入，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，保留接手时的 210 项本轮改动，未提交、未推送、未发布。
- [安排待发货](../../frontend/src/components/OrderShipmentDialog.vue)只在创建草稿时按行带入整单和明细备注。同文只保留一次，超出 500 字完整显示并提示精简。保存后以发货记录为准，不回读订单覆盖手工修改或清空，不回填旧记录。[首页](../../frontend/src/components/HomeShipmentCard.vue)国内只显示客户编码，两栏普通备注为黑色，明确标红和加粗保留。订单来源的完整重复特殊需求在列表和清单图片中只显示一次。
- 前端目录执行 `pnpm exec vitest run src/components/OrderShipmentDialog.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentImageNotes.test.ts -t 'seeds each new shipment|overlong order note|prefills remaining|uncertain failure|confirms .* quantities and remark|highlights export|keeps the remark field|shipment note presentation'`，3 个文件 33 项通过，23 项未选中。`pnpm exec eslint --max-warnings=0 src/components/{HomeShipmentCard.vue,OrderShipmentDialog.vue,OrderShipmentDialog.test.ts} src/views/ShipmentDispatch.test.ts src/ui/{shipmentRemark.ts,shipmentImageNotes.test.ts}` 和 `pnpm run typecheck` 通过。
- 本地 5173 Vite 热更新。用 Chromium 加载本地实际组件和样式，隔离模拟订单验证两行备注框、超长内容提示、手改提交、今日与待发国内外四种卡片、编码和普通黑字、标红、加粗。未向业务库提交测试数据。`curl -fsS http://localhost:5173/` 返回 HTTP 200，`curl -fsS http://localhost:8080/actuator/health` 返回 UP。后端与数据库未修改。全量门禁与浏览器视口检查留待本轮交接。

## ERP-166 首页发货列表隐藏计划时间（2026-12-25，本地）

- PJM 确认沿用本轮独占写入，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留原有 208 项累计改动，未提交、未推送、未发布。
- [首页发货卡片](../../frontend/src/components/HomeShipmentCard.vue)的国内、国外两栏均移除今日发货的“发货”日期和待发货的“计划”日期。最晚发货日期、超时提醒和转入操作保留。未改管理页、导出、排序或接口数据。
- 在前端目录执行 `pnpm exec vitest run src/views/ShipmentDispatch.test.ts -t 'shows only the deadline date|locates deadlines|overdue'`，4 项通过，20 项未选中。[页面测试](../../frontend/src/views/ShipmentDispatch.test.ts)覆盖四种列表组合以及截止和超时提醒定位。本地 Vite 热更新生效，`curl -fsS http://localhost:5173/` 返回 HTTP 200，核对 `/src/components/HomeShipmentCard.vue` 已去掉计划日期并保留最晚日期、超时和转入。无需重启后端。全量门禁及视口检查留在本轮交接。

## ERP-165 鸥鹭按词复用和合并查询（2026-12-25，本地 r14）

- 分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。关键词研究、机会分析可一次提交最多 500 词，点“仅查本地”查看复用、缺词和预计补查次数。搜产品、潜力新品按整组筛选条件和页码复用。见[接口边界与排查](../04-engineering/PROJECT_HANDOVER.md)。未触发 Apify 或店铺任务，自动同步仍为北京时间 08:00。
- 本地独立测试程序使用 ERP 正式网关、额度服务、持久 MySQL 和既有授权。月精准查词 101 个返回 50535，两边扣 0，100 个返回 100 行，两边扣 1。新版本周精准 103 词先命中 2 词，预计 2 次，按 100 和 1 分批落库，返回 103 词，两边各扣 2。原查询取 3 词重组、从挖词结果取 5 词精准查询均为 0 次，三个组合核验主词与对照成功。商品组合以两个关键词查一页，返回 100 款，两边扣 1。跨模块以倒序、重复值复查，数据和采集时间保持一致。全程业务请求 5 次，双方各扣 4，预留归零。其余筛选数组通过文档和隔离测试核实，未逐种外查。
- 后端目录 `./mvnw -Dtest=OalurPoolTest#exactWordsAndReviewsAreWhitelisted test` 1 项通过，`./mvnw -Dtest=OalurPoolTest test` 首轮 23 项通过。增加历史索引测试后 `./mvnw -Dtest=OalurPoolTest,OalurApiTest,OalurSyncTest,OalurBudgetTest,CodexTaskControllerTest,ApplicationModulesTest package` 首次 63/64，无查询参数的旧整组证据被判 409，保留旧证据校验并补充逐词核验后同命令 64/64。前端目录 `pnpm exec eslint src/components/oalur/{MarketProducts.vue,MarketWords.vue,research.test.ts} --max-warnings=0` 与 `pnpm run typecheck` 通过，`pnpm exec vitest run src/components/oalur/{research,Oalur}.test.ts` 2 个文件 18 项通过。
- 本地以 `mysqldump --single-transaction --quick --no-tablespaces --routines --triggers --set-gtid-purged=OFF` 备份并经 `gzip -t` 核验，保留旧包与运行配置。Python zipfile 比较 r13/r14 构建内容仅鸥鹭模块和 V130 有差异。原 tmux 后端完成 V130，按历史原时点建 505 条词索引。运行包与构建包 `cmp` 一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，匿名同步、额度及数据池均为 401。原 21 组禁止外查重读为 19 个命中、2 个无数据。Safari 从最近入池回放 103 条，显示 0 次外查且可打开分析。搜产品换序粘贴重复值命中原 100 款，0 次外查。未提交、推送或上线。全量门禁和屏幕矩阵留待本轮交接。

## ERP-165 其余鸥鹭业务接口逐项对账与部分字段复查修复（2026-12-25，本地 r13）

- 分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。按用户授权在独立本地进程使用 r12 实际编译类、正式 OalurApi、OalurBudget、OalurPool 及持久 MySQL，串行访问鸥鹭官方 HTTPS。没有启动批量同步、店铺任务或 Apify。逐项在外查前、外查后、智能复查后对账，按记录核算额度变化。仅复用已有授权，没有为测试强制换发共享令牌。
- 11 条业务接口路径共 21 组。14 组按需首查，7 组已有可复用缓存，首次单独强制更新以验证真实计费。详情、资料、尺寸重量、费用、近一天销量、月趋势、上月静态资料、两种评论、反查词、词频、流量分布、周月挖词、周月精准查词、类目、潜力新品及卖家筛选各有一组成功。另有一次近一天销量和一次详情返回 50404。两边成功各扣 19 次，无数据均不扣。每次多词精准请求含 3 个词，只扣 1 次。ERP 请求数增加 21，预留归零。首轮复查 19 个结果命中和 2 个无数据命中，均无外查，采集与到期时间未变。费用、尺寸与资料额外跨组读取 3 项均命中。卖家样本首次本地回读误用选品控制器，来源校验拒绝，随后通过 OalurStorefront 对比刚入库的同一记录和智能复查，未重复付费。
- [缓存排查](../04-engineering/PROJECT_HANDOVER.md)另发现部分字段曾在有效期内被本次详情遗漏，旧值到期可能导致提前重复查询。隔离测试 `./mvnw -Dtest=OalurPoolTest#expiringOldFeesDoNotRepeatAJustCompletedDetailLookup test` 首次复现，两个读取入口预估外查 2 次，期望 0。更新 OalurPool 及测试，保留过期标识、重查时效和强制刷新。后端目录 `./mvnw -Dtest=OalurBudgetTest,OalurApiTest,OalurPoolTest,OalurSyncTest,ApplicationModulesTest,CollectionServiceTest package` 77 项通过。实测 21 组即时复查无异常，跨过期边界使用隔离数据验证。
- 本地保留 r12 包与配置，通过 Python zipfile 比对只有 OalurPool.class 改动，129 个迁移不变。原 tmux 后端已更新 r13，构建与运行包 `cmp` 一致。独立新进程在修复前和部署后分别按原 21 组禁用业务外查重读，均返回 19 个命中与 2 个无数据记录。最终刷新官方额度未新增消耗。`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，匿名同步状态及额度管理接口均为 401。未提交、未推送或上线。全量门禁留待本轮交接。

## ERP-165 鸥鹭额度实测对账（2026-12-25，本地 r12）

- 沿用同轮本地 r12 和 V129。通过 Safari 登录本地 ERP，连续刷新两次鸥鹭账号额度，实测对照余额一致。选取美国站近 30 天未缓存的公开关键词，按销量查询第一页。先用“查相同条件缓存”确认无记录，再用“按需查询”完成一次真实商品筛选。官方余额减 1、累计调用加 1，独立额度同步减 1，业务请求加 1。首查返回 100 个不同 ASIN，统一池商品资料、市场资料均可核对。
- 离开页面再进搜产品，以相同条件再次点击“按需查询”，页面显示“复用数据池 · 0 次外部查询”。再次刷新官方余额后，双方余额、累计调用和独立消耗均未变化。MySQL 只读核对 `oalur_api`、`oalur_erp_quota`、`oalur_erp_hold`、`oalur_usage`、`oalur_pool`，SEARCH 成功与缓存命中各增加 1，预留为 0，结果页仍为一条，采集时间、内容校验值和 24 小时到期时间未变。未触发批量同步或 Apify。
- 仅核实正常商品筛选首查和有效期内复查，其他接口和异常计费口径仍按[计数说明](../04-engineering/PROJECT_HANDOVER.md)处理。未发现需要修改程序的偏差，未重新部署。运行包与构建包 `cmp` 一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP。本次仅补充实测记录，未改线上环境。

## ERP-165 九更ERP独立鸥鹭额度（2026-12-25，本地 r12）

- 同轮分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。同步页在账号剩余额度之后增加九更ERP额度，设置菜单新增管理员专用入口，可调整当前环境总额并保留用量。默认 10,000。业务查询在统一网关预留、按成功响应结算，失败释放，额度耗尽不允许继续出站查询。详见[计数与排查](../04-engineering/PROJECT_HANDOVER.md)。
- 后端目录 `./mvnw -Dtest=OalurBudgetTest,OalurApiTest,OalurPoolTest,OalurSyncTest,ApplicationModulesTest package` 49 项通过并完成打包。覆盖管理员与选品权限、过期设置版本、最后一份额度并发争抢、预留过期、失败释放、授权重放、查询余额、网关成功后本地解析失败、缓存与负缓存等。前端目录 `pnpm exec eslint src/api/oalur.ts src/router/index.ts src/utils/auditLabels.ts src/layouts/AdminLayout.test.ts src/views/{OalurSyncView.vue,OalurQuotaView.vue,OalurQuotaView.test.ts} --max-warnings=0` 与 `pnpm run typecheck` 通过，`pnpm exec vitest run src/views/OalurQuotaView.test.ts src/components/oalur/Oalur.test.ts src/layouts/AdminLayout.test.ts src/router/index.test.ts` 4 个文件 56 项通过。
- 迁移前以 `mysqldump --single-transaction --quick --no-tablespaces --routines --triggers --set-gtid-purged=OFF` 备份本地 MySQL，`gzip -t` 和关键表检查通过，保留 r11 包及运行配置。原 tmux 后端已加载 r12，Flyway 129 成功，`cmp` 一致。`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，匿名访问同步状态和独立额度接口均为 401，前端新路由与两个视图均为 200。
- Safari 在本地经设置菜单核对默认值、计数起点、0 额度预览，按原总额提交，返回同步页核对两项额度顺序与每日 08:00 计划。MySQL 核实独立计数初始为 0，未触发真实鸥鹭业务查询或 Apify。变更额度和扣减边界通过隔离测试验证。`git diff --check`、10 个未跟踪文件 `git diff --no-index --check` 与 7 个新增相对链接检查通过。`git status --short -uall` 排除本次 6 个新增变动路径后与接手时清单一致，暂存区为空。未提交、推送或发布，未访问线上环境。全量门禁和多视口矩阵留待本轮交接。

## ERP-165 指定店铺实测与补查修复（2026-12-24，本地 r11）

- 同轮分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。仅对指定店铺用隔离调度跑一次真实 Apify，再用鸥鹭补缺。修复了把 0 人评分当成缺失、漏记卖家页额外商品、空结果阻塞后续补查的问题。多件中仅缺一张图且卖家缓存为空也能触发卖家查询。详见[补查规则](../04-engineering/PROJECT_HANDOVER.md)。
- Apify 按最新最多 3 页得到 48 件，结算 0.252 美元。卖家页 55 件符合归属，其中 18 件重合、37 件补入。Apify 原有商品没有补出新字段，缺图的一件本期与历史查询均无结果。首次执行 3 次鸥鹭业务查询，修复回放另查上月 1 次，总计卖家页成功 1 次，单品含历史 3 次返回 50404，官方额度前后净减 1。仅回读原任务数据集，未再次启动付费任务。修复按原任务入库，未开启全局采集，单店计划已关闭，其他店铺新增任务为 0。原监控和候选池 08:00 同步未改。
- 本地 MySQL 查询复核 85 行、85 个不同 ASIN、上新事件 0。Safari 核对店铺列表、详情、0 人提示及“只看鸥鹭补充”从 85 件筛到 37 件。r11 禁止鸥鹭联网后再次回读原数据集，仍匹配 37 件，显示 85 件，标题和价格各 85 件、图片 84 件、星级 64 件，另有 16 件确认 0 人评分、5 件无星级。未验证跨日调度或全店覆盖。
- 后端目录 `./mvnw -Dtest=CollectionServiceTest,ApifyAdapterTest,ProviderEnvironmentTest,WatchControllerTest,WatchNoveltyTest,OalurPoolTest,ImageDeliveryTest,ApplicationModulesTest test` 78 项通过，`./mvnw -DskipTests package` 成功。追加单缺项测试后 `./mvnw -Dtest=CollectionServiceTest,OalurPoolTest,WatchControllerTest package` 54 项通过，与前一组有重合。前端目录 `pnpm exec eslint src/components/{WatchStoreDetail.vue,WatchStoreDetail.test.ts,ProductImagePreview.vue,PublicCollectionStatus.vue,oalur/PoolAdmin.vue} src/views/WatchStoresView.vue src/composables/{useCollectionStatus.ts,useCollectionStatus.test.ts} src/components/WatchNovelty.test.ts --max-warnings=0` 和 `pnpm run typecheck` 通过，`pnpm exec vitest run src/components/{WatchStoreDetail,WatchNovelty,ProductImagePreview}.test.ts src/composables/useCollectionStatus.test.ts src/views/WatchStoresView.test.ts src/views/WatchStoresActions.test.ts` 41 项通过。
- V128 迁移前已保留本地数据库备份、r9 运行包和配置。原 tmux 后端更新至 r10 再到 r11，Flyway 128 成功，`cmp` 核对本地运行包与构建包一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，匿名访问监控和数据池均为 401。`git diff --check`、7 个本次涉及的未跟踪文件 `git diff --no-index --check` 和 7 条新增相对链接核验通过。工作区原有路径清单一致，仅新增 V128，暂存区为空。未提交、推送或上线。全量门禁与多视口矩阵留到交接。

## ERP-165 上新监控优先 Apify、鸥鹭补缺（2026-12-24，本地 r9）

- 同轮分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。新增 STORE 来源选择、缺字段补查、失败后的卖家核验、来源去重与店铺详情筛选。详见[排查路径](../04-engineering/PROJECT_HANDOVER.md)。未调整产品监控的采集规则和 Apify 预算，未改变鸥鹭原两模块每天北京时间 08:00 同步。未改库表。
- 按用户确认，仅对一家本地已有店铺使用实际授权查卖家第一页。通过本地独立进程调用 OalurStorefront、统一池与官方 HTTPS，限制一次商品查询。HTTP 200、业务码 0，100 行的购物车卖家全部匹配，100 件标题、图、价、上架日齐全，81 件有评分。禁用网络后重复读取结果一致，WATCH 下 SEARCH 成功 1 次、命中 1 次，官方额度前后净减 1。未调用 Apify，未生成鸥鹭上新记录。用只读事务执行 WatchProducts 后核实 68 件与该店已有商品重合，7 件补出评分。Safari 本地页面实点“只看鸥鹭补充”，7 行均标明补充评分。购物车搜索不代表完整在售清单。
- 后端目录 `./mvnw -Dtest=CollectionServiceTest,ApifyAdapterTest,ProviderEnvironmentTest,WatchControllerTest,WatchNoveltyTest,OalurPoolTest,ImageDeliveryTest,ApplicationModulesTest test` 共 73 项通过，`./mvnw -DskipTests package` 成功。前端目录 `pnpm exec eslint src/components/{WatchStoreDetail.vue,WatchStoreDetail.test.ts,ProductImagePreview.vue,PublicCollectionStatus.vue,oalur/PoolAdmin.vue} src/views/WatchStoresView.vue src/composables/{useCollectionStatus.ts,useCollectionStatus.test.ts} src/components/WatchNovelty.test.ts --max-warnings=0`、`pnpm run typecheck` 均通过，`pnpm exec vitest run src/components/{WatchStoreDetail,WatchNovelty,ProductImagePreview}.test.ts src/composables/useCollectionStatus.test.ts src/views/WatchStoresView.test.ts src/views/WatchStoresActions.test.ts` 共 41 项通过。Apify 轮询、终态失败、旧数据保护、切换来源与并发暂停使用测试适配器验证。
- 本地 tmux 原后端窗口更新至 r9，保留 r8 及原有配置。MySQL 仍为 V127。构建包与本地运行包 `cmp` 一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，匿名访问监控和数据池均为 401。Vite 已生效。店铺主采集源继续关闭，现有 30 项待执行计划没有启动。未实跑付费 Apify 或跨日调度。`git diff --check`、本次涉及的 9 个未跟踪文件 `git diff --no-index --check` 和 9 个新增相对链接核验通过。全目录额外扫描发现原有 `frontend/e2e/development-handover.smoke.ts` 第 127 行有文件尾空行，不属于本次修改，已保留。原工作区清单核对一致，仅增加本次范围内路径。未提交、推送或上线，暂存区为空，全量门禁和多视口矩阵留到交接。

## ERP-165 选品菜单排序（2026-12-24，本地）

- 选品前四项依次为上新监控、产品监控、候选池、鸥鹭同步。原有研究入口随后排列，权限、路径和隐藏详情页保持不变。
- 前端目录 `pnpm exec vitest run src/layouts/AdminLayout.test.ts -t 'keeps monitoring|groups monitoring'` 通过 3 项。通过本地 Vite 的 `/src/router/index.ts` 核对生效顺序，`git diff --check` 通过。未提交或发布。

## ERP-165 鸥鹭证据与三处 AI 实跑（2026-12-24，本地 r8）

- 本轮仍为 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。沿用本地 MySQL、原 tmux 与 V127，保留 r7 启动脚本和程序。未改动 Apify，未推送或上线。
- 使用本地 ERP 界面及实际配对的开发机连接器领取机会分析、候选池、新品开发三类任务。首个机会样本为搜索命中的异类商品，已关闭该测试任务。补充标题与弱匹配提醒，实测已拦截异类样本，再以同类参考商品重跑。重开后能恢复当时的选词、商品与成本假设。候选助手正确识别过期行情，开发项目将早期记录与最新池内资料分开。未领取此前待处理任务，未上传附件。测试临时配对已解除，三份有效任务为已领取，按连接器约定等用户核对后才可回传，未写入业务资料。
- 将三条有效任务的输入与 MySQL 数据池逐项对照，售价和销量全部相符，候选、开发的自然月序列及首个反查词相符，机会词、统计期、搜索量、CPC 相符。只读取已入库资料，外部成功查询和无数据次数均未增加。保留业务原值，未采纳任何建议。详见[证据核查路径](../04-engineering/PROJECT_HANDOVER.md)。
- 后端目录 `./mvnw -Dtest=OalurPoolTest,OalurApiTest,OalurSyncTest,CodexTaskControllerTest,CandidateMarketTest,ImageDeliveryTest,ApplicationModulesTest test` 63 项通过。补充参考商品变动与转入快照隔离测试后 `./mvnw -Dtest=OalurPoolTest,CodexTaskControllerTest package` 21 项通过并完成打包。前端目录 `pnpm exec eslint --fix src/components/development/CodexTasks.test.ts src/api/market.ts src/composables/useCodexTask.ts src/components/oalur/{MarketWords.vue,MarketExtras.vue,research.ts,research.test.ts} src/components/launch/{CandidateAssistant.vue,CandidateAssessmentDialog.vue,CandidateBrief.vue,candidateAnalysis.ts} src/components/development/{CodexTasks,DevelopmentStudio,DesignWorkspace}.vue src/views/DevelopmentWorkbenchView.vue --max-warnings=0 && pnpm run typecheck && pnpm exec vitest run src/components/oalur src/components/launch/CandidateAssistant.test.ts src/components/launch/CandidateDemand.test.ts src/components/launch/CandidateQuickPick.test.ts src/components/launch/CandidateAssessmentDialog.test.ts src/components/launch/candidateFacts.test.ts src/components/development/DevelopmentStudio.test.ts src/components/development/DesignWorkspace.test.ts src/components/development/CodexTasks.test.ts src/router/index.test.ts src/components/AuthenticatedCatalogImage.test.ts src/components/ProductMonitorDetail.test.ts src/views/ProductMonitoringView.test.ts src/views/DevelopmentWorkbenchView.test.ts` 通过，15 个文件 122 项。Safari 复核三处任务提交、领取后重新打开及错配提示。
- r8 程序包与构建包 `cmp` 一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，匿名池接口 401，调度保持每天北京时间 08:00。未进行人工采纳、次日调度或生产环境验证。本次新增 8 个相对链接均可解析。`git diff --check` 及未跟踪源文件的 `git diff --no-index --check` 未发现空白问题。工作区清单和本次接手时一致，暂存为空。全量门禁与多视口检查按迭代约定留到交接。改动未提交。

## ERP-165 鸥鹭真实 API 验证与修复（2026-12-24，本地 r7）

- 同轮分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。已获本地付费验证授权。通过本地独立进程调用实际 MarketController、OalurPool、官方 HTTPS 和本地 MySQL，核对返回形态、落库内容、重新读取、跨模块命中和官方额度。实际发出 23 次业务请求，其中 22 次有数据，1 次近一天销量返回 50404。含定向修复后重取数据，账户净减 22 次。另一商品的近一天销量成功，不能判定套餐无权限。
- 搜产品两页和潜力新品一页共 300 款不同商品，300 款均存有近 30 天销量和主图地址。新品页 100 款符合上架、销量和评分数条件。类目 40 项，月度与周度挖词各 100 条，两种精准查词各 3 条，反查词第一页 100 条，完整月序列 12 个月，评论样本 100 条且去重后仍为 100。上月资料补齐标题、品牌和主图，未写入历史售价或销量。部分价格、品牌、评分数等上游为空。
- [修复与排查路径](../04-engineering/PROJECT_HANDOVER.md)覆盖无分页词频截断（100 → 332）、缺少名称的流量分组（5 → 7）、两页共 7 张特殊路径主图、费用只命中履约费的情况，以及详情共享、缺项复查、并发与旧销量状态。补查后两个费用样本都含履约费和佣金。
- 后端目录 `./mvnw -Dtest=OalurPoolTest,OalurApiTest,OalurSyncTest,CodexTaskControllerTest,CandidateMarketTest,ImageDeliveryTest,ApplicationModulesTest test` 63 项通过，`./mvnw -DskipTests package` 成功。前端目录 `pnpm exec eslint --fix src/components/oalur/{MarketWords.vue,research.test.ts} --max-warnings=0 && pnpm run typecheck && pnpm exec vitest run src/components/oalur src/components/launch/CandidateAssistant.test.ts src/components/launch/CandidateDemand.test.ts src/components/launch/CandidateQuickPick.test.ts src/components/launch/CandidateAssessmentDialog.test.ts src/components/launch/candidateFacts.test.ts src/components/development/DevelopmentStudio.test.ts src/components/development/DesignWorkspace.test.ts src/components/development/CodexTasks.test.ts src/router/index.test.ts src/components/AuthenticatedCatalogImage.test.ts src/components/ProductMonitorDetail.test.ts src/views/ProductMonitoringView.test.ts` 通过，14 个文件 108 项。
- 本地保留 r6 程序与启动脚本，沿用原 tmux 和持久化 MySQL。r7 启动后 V127 未新增迁移，`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，未登录访问池接口返回 401，运行包与构建包 `cmp` 一致。计划仍为北京时间 08:00 监控与候选，基础资料、反查各 72 小时。未修改 Apify。
- 部署后离线复读与智能重查对照，22 组跨模块共 44 次智能请求，42 次命中已有资料，2 次复用同一空结果，业务外查为零，官方额度不变。Safari 复核词频、流量分布、机会分析和潜力新品，按需重查仍为零外查，首屏缩略图可见。未提交 AI 任务或改动候选、项目和监控业务记录。未覆盖次日调度和全量图片加载。`git diff --check` 与本次未跟踪源文件的 `git diff --no-index --check` 未见空白错误。Python 解析本节和交接指南新增的 6 个相对链接，目标均存在。暂存区为空，工作区文件清单与本轮接手时一致。按迭代约定留待交接时统一做全量门禁和多视口检查。改动未提交，未推送或上线。

## ERP-165 鸥鹭统一数据池与选品研究（2026-12-24，本地 r6）

- 延续已授权的同轮分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。改动未提交。保留原有在制工作及 Apify 调度、任务和采集结果，仅本地部署。
- 先接入 [统一数据池与分项复用](../04-engineering/PROJECT_HANDOVER.md)，再接入搜产品、潜力新品、机会分析、关键词研究、候选和开发证据，增加同源行情对比与个人阈值、刷新预估和用量分析。标题、品牌、主图及 ASIN 反查词默认 72 小时。自动计划仍为北京时间每天 08:00，范围为监控与候选。手动与定时共享同一池，重试按智能模式续传。仅当详情暂无数据且仍缺标题或图片时，额外按需查上月静态字段。
- 后端目录 `./mvnw -Dtest=OalurPoolTest,OalurApiTest,OalurSyncTest,CodexTaskControllerTest,CandidateMarketTest,ImageDeliveryTest,ApplicationModulesTest test` 59 项通过，`./mvnw -DskipTests package` 成功。覆盖分项时效、无数据回退、真实零值、弱网保留、身份范围、机会资料版本变化、并发合并、图片鉴权、跨页关键词和单项资料复用。
- 前端目录 `pnpm exec eslint --fix src/api/{oalur,market}.ts src/router/index.ts src/composables/useCodexTask.ts src/components/oalur/{Market*,PoolAdmin.vue,research*.ts,monitorMarket.ts} src/components/launch/{CandidateBrief.vue,CandidateAssistant.vue,CandidateDemand.vue,candidateFacts.ts} src/components/development/{DevelopmentStudio,DesignWorkspace,ListingEditor,CodexTasks}.vue src/components/ProductMonitorDetail.vue src/views/{OalurSyncView,MarketResearchView}.vue src/components/launch/CandidateAssessmentDialog.test.ts --max-warnings=0` 和 `pnpm run typecheck` 通过。`pnpm exec vitest run src/components/oalur src/components/launch/CandidateAssistant.test.ts src/components/launch/CandidateDemand.test.ts src/components/launch/CandidateQuickPick.test.ts src/components/launch/CandidateAssessmentDialog.test.ts src/components/launch/candidateFacts.test.ts src/components/development/DevelopmentStudio.test.ts src/components/development/DesignWorkspace.test.ts src/components/development/CodexTasks.test.ts src/router/index.test.ts src/components/AuthenticatedCatalogImage.test.ts src/components/ProductMonitorDetail.test.ts src/views/ProductMonitoringView.test.ts` 14 个文件、107 项通过。首次联验发现评估弹窗路由替身缺少链接组件，已补齐并重新验证。
- 迁移前以单事务备份本地 MySQL，`gzip -t` 及结束标志检查通过，保留旧程序、启动脚本和运行配置。原 tmux 后端在 r5 应用 V127，r6 补齐仅有扩展数据的商品及最近查询入口，未再迁移。复核本地 Flyway 记录成功、两项时效、历史导入标记、调度范围及既有采集计划数不变。后端 `GET /actuator/health` 返回 UP，匿名 `GET /api/v1/oalur/pool` 返回 401。
- Safari 本地检查了菜单、缓存结果与到期时间、智能同步预估和取消、商品图、潜力新品筛选、反查词、候选试算与评论、机会分析预览及既有新品开发项目的只读市场参考。未发出新的收费查询，未提交实际 AI 任务。当前用户仍需配对开发机。供应商真实付费参数组合、次日任务和人工业务验收待后续核验。按迭代约定在交接时统一做全量门禁与多视口验证。已运行 `git diff --check`，并用 Python 逐一解析本节与交接指南新增相对路径，8 处有效。工作区保留同轮未提交变更，暂存区为空。未推送、未上线。

## ERP-165 鸥鹭分项采集与原采集缺项补充（2026-12-24，本地 r4）

- 延续已交接的 `feature/ERP-163-product-split-view` 同轮工作，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。改动未提交，未推送或发布。见[工程指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 已定位反查词丢失的程序原因。单商品反查成功时行内可不返回 ASIN，旧解析全部跳过。另有近 30 天详情返回 50404 时跳过独立扩展的问题。修复后按请求范围核对身份，保留无指标的词、自然位、广告位和建议竞价。月份与近 30 天数据独立，未将历史价格、排名或网页购买下限代入当前销量。详情无数据而自然月、关键词或月趋势有结果的上游差异有实测依据，供应商内部原因待确认。
- 图片代理增加仅限仍在范围内的最新快照来源，原始图库与合规备用图按顺序读取。监控、候选与开发来源保持只读补充。标题占位、空卖点、可售状态及产品尺寸补缺均保留来源优先级。不改 Apify、业务基线及原始附件。未增加订阅关注、付费翻页或历史详情轮询。
- 在后端目录运行 `./mvnw -Dtest=OalurApiTest,OalurSyncTest,CandidateMarketTest,ImageDeliveryTest,ApplicationModulesTest test`，43 项通过，无失败或跳过。`./mvnw -DskipTests package` 成功。保留本地 r3 原包、启动脚本与配置，使用 Python zipfile 比较运行包，仅本轮对应类发生变化，无新增迁移。沿用本机 mysql 配置，在原 tmux 窗口启动 `erp165-oalur-api-20261224-r4`，`cmp` 比对运行包一致，`GET /actuator/health` 为 UP，匿名 `GET /api/v1/oalur/status` 返回 401。
- 在前端目录运行 `pnpm exec vitest run src/components/oalur/Oalur.test.ts src/components/AuthenticatedCatalogImage.test.ts src/components/MonitorImageGallery.test.ts src/components/launch/CandidatePicture.test.ts src/components/launch/candidateFacts.test.ts src/components/launch/CandidateQuickPick.test.ts src/views/ProductMonitoringView.test.ts src/views/CandidateWorkbenchView.test.ts src/components/development/DevelopmentStudio.test.ts`，9 个文件 67 项通过。`pnpm run typecheck` 及 `pnpm exec eslint --max-warnings=0 src/api/oalur.ts src/components/{AuthenticatedCatalogImage.test.ts,AuthenticatedCatalogImage.vue,MonitorImageGallery.vue,ProductMonitorDetail.vue} src/components/oalur/{marketFacts.ts,monitorMarket.ts,Oalur.test.ts} src/components/development/{DevelopmentSource.vue,candidateReference.ts} src/components/launch/{CandidatePicture.vue,CandidateCompare.vue,candidateFacts.test.ts,CandidateQuickPick.vue,candidateFacts.ts,QuickDraft.vue,CandidateDemand.vue} src/views/{ProductMonitoringView.test.ts,CandidateWorkbenchView.vue,OalurSyncView.vue,ProductMonitoringView.vue}` 通过。
- 经用户确认，在 Safari 本地鸥鹭同步页核对范围后重跑一次。只读核查任务、快照、缓存和定时配置，所有目标处理完毕，候选均保存搜索词，有详情缺失但扩展成功及全无结果两类。逐行核对原图与缩略图，显示来源均有缓存。实看候选详情、建议竞价、长列表和占位标题回退，原定时计划保留。此前 r3 关于候选未返回有效词的待查项已解决。下一次真实定时执行、供应商数据覆盖、整轮前后端全量门禁及视口矩阵仍待后续核实。
- 本轮 `git diff --check` 及新增文档相对路径检查通过，未暂存。交接前按整轮累计差异统一验证。

## ERP-165 应用授权续期及首次商品同步复核（2026-12-24，本地 r3）

- 用户确认同一 AppID 可重新获取令牌，允许使用原应用验证并重试未完成批次，恢复产品监控和候选池北京时间每日 08:00 的自动同步。取代 r2 对共享绑定禁用续期的限制。[工程指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)已同步。仍为 `feature/ERP-163-product-split-view` 同轮未提交改动，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，未推送或交接发布。
- 对应原绑定和新增应用的 APP 模式，一次额度操作或整批同步最多按需续期一次，过期先取令牌、明确收到 401 仅重试受影响的请求。保留已有令牌模式和独立错误诊断。共用系统可能需要重新鉴权。首次实际续期由管理员确认入口发起，定时到期续期和连续拒绝通过模拟测试，尚未观察下一次真实定时执行。
- 后端目录运行 `./mvnw -Dtest=OalurApiTest,OalurSyncTest,ApplicationModulesTest test`，24 项通过，`./mvnw -DskipTests package` 成功。前端目录运行 `pnpm exec eslint --max-warnings=0 src/api/oalur.ts src/components/oalur/{Oalur.test.ts,OalurAccount.vue,OalurNotice.vue} src/views/OalurSyncView.vue`、`pnpm exec vitest run src/components/oalur/Oalur.test.ts`、`pnpm run typecheck`，静态检查和 7 项测试通过。根目录运行 `node .local/backups/erp165-oalur-reauth.OaZikP/ui-smoke.cjs`，隔离模拟检查原绑定无须补填、确认获取、单次重试、额度和历史诊断通过。
- 保留 r2 包、启动脚本与配置，Python zipfile 对比运行包，类和资源仅鸥鹭模块有变更，无新增迁移，原采集类未变。`jiugeng-mvp:backend` 本机进程加载 `erp165-oalur-api-20261224-r3` 和 mysql 配置，`cmp` 校验构建包一致，`GET /actuator/health` 为 UP，匿名 `GET /api/v1/oalur/status` 为 401。
- Safari 本地管理界面使用原绑定验证成功，提交一次重试，原批次所有商品处理完毕。只读核对任务、API 快照、月趋势和计划状态。首件商品详情 HTTP 200、业务码 50404，按单品无数据继续。以模拟的 50404 和“数据不存在”在 r1 运行类离线复现 UNAVAILABLE（隔离目录 `javac -proc:none -cp "$CP" -d "$D" "$D/LegacyReplay.java" && java -cp "$CP" com.jiugeng.erp.oalur.LegacyReplay`）。旧记录没有原始业务码，不能断言每次历史失败原因相同。候选扩展未落入有效关键词，未追加付费请求。恢复定时计划后无新批次、无重复请求。文档相对链接、`git diff --check`、工作区清单及暂存区已检查，整轮前后端门禁和视口回归仍留待交接。

## ERP-165 鸥鹭共享令牌保护和错误诊断（2026-12-24，本地 r2）

- 同轮追加至 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，未提交、未推送、未交接发布。新版替代下文 r1 的令牌行为。见[工程指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- [V126](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V126__oalur_access_token.sql) 保留原绑定，独立加密已有令牌，旧版队列暂停。禁止自动取令牌，刷新额度和全部查询只读现有令牌。原绑定禁止手动申请，其他独立应用须管理员显式确认。验证不触发商品请求，重试须确认。失败提示按阶段和接口状态分类，显示安全业务码和原因，历史未留码的错误明确说明。旧版共用令牌失效的可能性无法追溯。
- 后端目录运行 `./mvnw -Dtest=OalurApiTest,OalurSyncTest,ApplicationModulesTest test`，20 项通过。`./mvnw -DskipTests package` 成功。用 Python zipfile 比对，原 125 个迁移和 23 个原采集类均未变化。前端运行 `pnpm exec eslint --max-warnings=0 src/api/oalur.ts src/components/oalur/{Oalur.test.ts,OalurAccount.vue,OalurNotice.vue} src/views/OalurSyncView.vue`、`pnpm run typecheck`、`pnpm exec vitest run src/components/oalur/Oalur.test.ts`，静态检查和 7 项测试通过。根目录执行 `node .local/backups/erp165-oalur-safe.Ef3SyP/ui-smoke.cjs`，隔离 Chromium 模拟接口验证已有令牌、重试确认、额度错误、同步页和历史业务码，未触发申请。
- 保留原运行包、配置和启动脚本。迁移前用 `mysqldump --single-transaction --quick --no-tablespaces --routines --events --triggers --hex-blob --set-gtid-purged=OFF` 备份本机 MySQL，`gzip -t` 和 Python 解压核对 145 张表及结束标记。通过 tmux 的 `jiugeng-mvp:backend` 平滑停止后启动 `erp165-oalur-api-20261224-r2`，`cmp` 确认可执行包一致。进程为 mysql 配置，Flyway V126 成功，`GET /actuator/health` 为 UP，匿名 `GET /api/v1/oalur/status` 为 401，本地前端入口和相关模块均返回 200。自动计划保持关闭，原待处理任务保留，状态为 TOKEN_REQUIRED。未使用真实令牌、未请求商品，真实错误码待管理员试用。文档相对链接、`git diff --check` 和暂存区已检查。整轮 `./mvnw clean verify`、`pnpm quality`、视口回归留待交接。

## ERP-165 鸥鹭官方 API 替代网页采集（2026-12-24，仅本地）

- **首次同步排查（部署后）** 管理员已绑定，额度查询成功。六次尝试均停在首件商品基础详情处理阶段，未生成 API 快照。最后五次从额度写入至任务报错约 76–86 毫秒，未达到请求超时。现有错误提示无法区分未识别的业务错误、网络故障和内部异常。尚缺鸥鹭侧 HTTP 状态和业务码，未确认具体原因或扣费情况。
- **共享令牌保护** 用户要求不得换发令牌。通过本地 ERP 关闭鸥鹭每日自动同步，页面和只读数据库查询均确认关闭，无排队或执行中任务，保留绑定、配置范围和待处理项。手动刷新额度、重试和重新绑定仍可能换发令牌。调查未重新鉴权、重跑商品、重启服务或修改 Apify。
- 本地运行包离线验证，使用模拟传输和合成数据，执行 `javac -proc:none -cp "$CP" -d "$D" "$D/Offline.java" && java -cp "$CP" com.jiugeng.erp.oalur.Offline`（`D` 为本地隔离验证目录，`CP="$D/BOOT-INF/classes:$D/BOOT-INF/lib/*:$D"`）。两种正常响应、未识别业务错误、502、超时、403、429、连续 401、异常格式及无数据共 10 项符合当前实现。后端 `GET /actuator/health` 为 `UP`。本次仅调整本地计划和记录调查结果，原迭代全量检查仍待交接。

### 初次部署记录

- 保留本轮已交接改动，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。未提交、未推送、未交接发布。详见[工程指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。本节替代同日早先的浏览器操作说明。
- 旧网页批次存在只取得基本资料却显示完成的情况。现使用官方凭证和额度查询，保留历史网页结果，单独标明 API 本批的处理数、销量覆盖、缺失、失败、剩余额度和预计请求数。保留原产品监控及候选池计划、手填优先和 Apify 补充逻辑。候选可选月趋势、按采集日积累的近 1 天销量及关键词。返回 ERP 标签页时刷新结果，后台不触发网页登录。
- 后端目录运行 `./mvnw -Dtest=ApplicationModulesTest,OalurApiTest,OalurSyncTest,CandidateMarketTest,LaunchWorkbenchTest,VisualDevelopmentTest test`，38 项通过。覆盖鉴权续期、额度与权限错误、单项异常继续与定向重试、无数据、真实零、同日去重、范围、快照、转入和模块边界。`./mvnw -DskipTests package` 成功。前端目录运行 `pnpm exec eslint --max-warnings=0 src/api/oalur.ts src/components/oalur/{OalurAccount.vue,OalurNotice.vue,Oalur.test.ts,demand.ts,monitorMarket.ts,refresh.ts} src/components/ProductMonitorDetail.vue src/views/{OalurSyncView.vue,CandidateWorkbenchView.vue,ProductMonitoringView.vue} src/components/launch/{CandidateQuickPick.vue,CandidateDemand.vue,CandidateDemand.test.ts,CandidateAssessmentDialog.vue} src/components/development/DevelopmentStudio.vue src/components/launch/CandidateQuickPick.test.ts`、`pnpm run typecheck` 和 `pnpm exec vitest run src/components/oalur/Oalur.test.ts src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidateDemand,candidateFacts}.test.ts src/components/development/DevelopmentStudio.test.ts src/components/ProductMonitorDetail.test.ts src/views/{CandidateWorkbenchView,ProductMonitoringView,ProductMonitoringProgress}.test.ts`，检查通过，10 个文件 67 项通过。
- 部署前以 `mysqldump --single-transaction --quick --no-tablespaces --routines --events --triggers --hex-blob --set-gtid-purged=OFF` 备份本地 MySQL，`gzip -t` 和 Python 解压检查 144 个表定义与结束标记通过。保留旧应用包、脚本与启动配置。用 Python `zipfile` 逐字节比较旧 124 个迁移文件及 23 个原采集模块类，均一致，仅新增 V125。通过 `jiugeng-mvp:backend` 重启本地服务，实际进程加载 API r1，`cmp` 对比构建产物一致。V125 成功，原网页快照保留，API 初始未连接，无商品请求。后端 `GET /actuator/health` 为 `UP`，未鉴权 `GET /api/v1/oalur/status` 为 401，前端入口及相关模块返回 200。
- 官网上未携带令牌的额度查询返回 401，验证网关连通。用本机隔离 Chromium 及模拟接口执行 `node .local/backups/erp165-before-oalur-api.0XUCwW/ui-smoke.cjs`，验证连接、查看额度、确认前不查询商品、确认后仅提交一次和页面布局。已核对新增文档相对链接、`git diff --check`、`git status --short` 和暂存区。管理员尚需在 ERP 中绑定真实凭据并核对首次结果、套餐接口权限和扣费。全量 `pnpm quality`、`./mvnw clean verify` 与视口回归留待本轮交接。

## ERP-165 鸥鹭人工验证和 Apify 缺项补充（2026-12-24，本地追加）

- 保留本轮既有改动，继续在 `feature/ERP-163-product-split-view` 开发，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。采取[专用窗口验证与按字段补充](../04-engineering/PROJECT_HANDOVER.md)，见[界面约定](../ui/UI_STANDARD.md)。未提交、未推送、未涉及线上发布。
- 管理员在本机打开独立鸥鹭窗口完成必要的人工操作。通过后另用后台 Chromium 确认可复用，再加密保存独立会话，密码不入库。手动登录可在独立的本地确认页核对账号。恢复和查询成功后保存更新的会话，失效或损坏后暂停，重新验证后断点续传。关窗或验证失败保留原进度。监控列表、详情、候选评估与对比、开发转入按字段补缺，保留原采集、手动数据和有效零。父体预估始终独立，子体公开购买保留下限。可识别网页明确标注的标题、品牌、商品尺寸与重量、上架日期及限定来源的商品主图。
- 后端目录运行 `./mvnw -Dtest=ApplicationModulesTest,OalurSyncTest,CandidateMarketTest,LaunchWorkbenchTest,VisualDevelopmentTest test`，33 项通过。`./mvnw -DskipTests package` 成功。前端目录运行 `pnpm exec eslint --max-warnings=0 src/api/oalur.ts src/components/oalur/{OalurAccount.vue,Oalur.test.ts,monitorMarket.ts} src/components/ProductMonitorDetail.vue src/views/{CandidateWorkbenchView.vue,ProductMonitoringView.vue,ProductMonitoringView.test.ts} src/components/launch/{CandidateQuickPick.vue,CandidateBrief.vue,CandidateCompare.vue,CandidateAssessmentDialog.vue,candidateMarket.ts,candidateFacts.ts,candidateFacts.test.ts} src/components/development/DevelopmentStudio.{vue,test.ts} src/components/launch/CandidateAssessmentDialog.test.ts src/views/OalurSyncView.vue`、`pnpm run typecheck`、`pnpm exec vitest run src/components/oalur/Oalur.test.ts src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidateDemand,candidateFacts}.test.ts src/components/development/DevelopmentStudio.test.ts src/components/ProductMonitorDetail.test.ts src/views/{CandidateWorkbenchView,ProductMonitoringView,ProductMonitoringProgress}.test.ts`，检查通过，10 个文件 65 项测试通过。手动登录提示调整后补跑 `pnpm exec eslint --max-warnings=0 src/components/oalur/OalurAccount.vue` 和 `pnpm exec vitest run src/components/oalur/Oalur.test.ts`，4 项通过，不重复计数。
- 根目录运行 `node --test scripts/oalur/*.test.mjs`，8 项通过。此前在本机 tmux 运行 `OALUR_VISIBLE_TEST=1 /opt/homebrew/bin/node --test scripts/oalur/*.test.mjs`，当时的 6 项离线测试通过，覆盖同窗口等待、关窗和复用。完整 Chromium 固定版本安装脚本解压停滞，使用 `unzip -tq` 核验其下载包后用 `ditto -x -k` 本地解压，并验证启动。只读检查官网未登录页，确认可见搜索框下仍有扫码登录浮层，修订后的 `collector(page).resume()` 对访客返回 `AUTH`。没有发送登录凭据、查询会员商品或下载鸥鹭报表。
- 保留上版包、脚本和配置。通过 Python `zipfile` 对比本轮前后 124 个迁移文件、23 个原采集模块类完全一致，无新增迁移。重启 `jiugeng-mvp:backend` 的本地 MySQL 配置，核对本地进程加载最终 r4 包，`cmp` 对比构建产物一致。`GET /actuator/health` 为 `UP`，直接匿名访问后端 `GET /api/v1/oalur/status` 为 401，Vite 入口及 5 个相关模块为 200。检查新增文档链接、`git diff --check`、`git status --short` 与暂存区，本轮原有改动保留，未新增无关修改。待管理员完成真实账号绑定，核对会员页面字段、额度与首次定时执行。交接时统一执行累计全量检查和视口回归。

## ERP-165 鸥鹭网页同步、需求指标与开发快照（2026-12-24，仅本地）

- 用户确认原写入者已停止，沿用 ERP-163 至 ERP-165 本轮独占写入。分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留接手前累计改动，未提交、未推送、未申请线上发布。用户已说明有鸥鹭网页自动采集书面授权。见[工程入口](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 产品监控、候选池增加独立鸥鹭渠道，默认每天北京时间 08:00 去重同步美国站 ASIN。账号在管理员页面验证后加密保存。登录失效暂停并提示，更新后从未完成的任务继续。原 Apify 计划、费用逻辑和监控基线未改。新增父体预估、子体公开购买、日期序列和可核实的搜索词指标，保留手填和采纳语义。转开发冻结来源，现有项目可按权限另查最新数据。
- 后端工程执行 `./mvnw -Dtest=ApplicationModulesTest,OalurSyncTest,LaunchWorkbenchTest,VisualDevelopmentTest test` 共 29 项通过，覆盖权限、去重、失效续传、次日恢复、口径及转入快照。`./mvnw -DskipTests package` 成功。根目录执行 `node --test scripts/oalur/*.test.mjs` 共 4 项通过，Chromium 网络关闭，使用本地合成页面验证登录、销量、关键词及失效提示。未使用真实账号。
- 前端工程执行 `pnpm exec eslint --fix --max-warnings=0 src/api/oalur.ts src/components/oalur/* src/views/OalurSyncView.vue src/components/launch/{CandidateDemand,CandidateQuickPick,CandidateBrief,CandidateAssessmentDialog}.vue src/components/development/DevelopmentStudio.vue src/layouts/AdminLayout.vue src/router/index.ts src/views/{ProductMonitoringView,CandidateWorkbenchView}.vue`，追加项目对照后执行 `pnpm exec eslint --fix --max-warnings=0 src/components/development/DevelopmentStudio{.vue,.test.ts} src/views/OalurSyncView.vue` 均通过。`pnpm run typecheck` 通过。`pnpm exec vitest run src/components/oalur/Oalur.test.ts src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog}.test.ts src/components/development/DevelopmentStudio.test.ts src/views/{CandidateWorkbenchView,ProductMonitoringView}.test.ts` 共 6 个文件 49 项通过。
- 升级前保留上一运行包、启动脚本和配置，MySQL 容器内执行 `mysqldump --single-transaction --quick --no-tablespaces --routines --events --triggers --hex-blob --set-gtid-purged=OFF`，压缩备份通过 `gzip -t`、表定义和转储结束标记检查。旧 110 个 SQL 和 13 个 Java 迁移与原采集模块类逐字节一致，仅新增 V124。后续修正仅 OalurSync 类变化。沿用 `jiugeng-mvp:backend`、mysql 和 Vite，运行包 `erp165-oalur-20261224-r2` 与构建包 `cmp -s` 一致。Flyway 最新 124，失败数 0。`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，匿名 GET `/api/v1/oalur/status` 为 401，本地 `/selection/oalur` 返回 200。Safari 已核对未绑定、范围、时间与验证弹窗。根目录 `git diff --check` 通过。
- 待业务核对：本地尚未绑定鸥鹭。真实登录、会员额度、结果页结构、图表与关键词可读性和首次定时任务均未实测。没有返回的明细保持缺失，未用下限推算销量。交接时统一执行累计 `pnpm quality`、`./mvnw clean verify`、联动回归与必要视口核验。

## ERP-164 新品开发的 AI 建议、设计草图与广告建议（2026-12-23，本地）

- 分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。延续 ERP-163 至 ERP-165 同一轮本地开发，未提交、未推送、未申请上线。
- 项目总览增加风险核查。选品分析区分市场事实、开发判断和人工核查意见。候选转入和项目采纳均核对字段来源，未选字段、人工核查依据和无来源记录不标为 AI。选品、图纸、上架助手均从操作位置打开弹窗。
- 按款式生成或核查设计，先预览受限图元，采纳后生成 PNG 草图。尺寸图另行指定，不自动确认或下发。上架资料增加可选广告建议，和广告视频分别保存，不创建广告。
- 前端目录执行 `pnpm exec vitest run src/components/development/{DevelopmentStudio,AssetVault,DesignWorkspace,CodexTasks}.test.ts src/components/launch/{candidateOrigins,CandidateAssistant}.test.ts src/views/VisualDevelopmentView.test.ts`，7 个文件 44 项通过。`pnpm exec eslint --max-warnings=0 src/components/development/{DevelopmentStudio,OverviewNote,SuggestionBadge,ProjectOverview,CodexTasks,DesignWorkspace,ListingEditor,AssetIcon}.vue src/components/development/designSketch.ts src/api/visualDevelopment.ts src/components/launch/candidateOrigins.ts src/composables/useCodexTask.ts src/components/development/{StyleTransfer.vue,DevelopmentStudio.test.ts,CodexTasks.test.ts} src/views/DevelopmentWorkbenchView.vue` 和 `pnpm run typecheck` 通过。
- 后端模块执行 `./mvnw -Dtest=CodexTaskControllerTest,VisualDevelopmentTest,LaunchWorkbenchTest,StyleHandoverTest test`，41 项通过。执行 `./mvnw -DskipTests package` 成功。与上一版本比对仅 6 个业务类变化，无数据库迁移。
- 浏览器通过隔离 H2 和模拟开发机回传测试提交、领取、选择采纳、保存与重开。核实总览三处标签、设计预览 1 张且尺寸图 0 张、广告建议按站点留存。未调用真实外部模型，临时服务已停。保留旧运行包与启动配置，本地 `jiugeng-mvp` 后端已切换到 `erp164-studio-20261223`。`cmp -s` 核对运行包与构建包一致，`curl -fsS http://localhost:8080/actuator/health` 返回 UP，`curl -fsS http://localhost:5173/product-development` 返回 HTTP 200，Vite 四个相关组件均包含新内容。
- 交接前按本轮累计范围补跑 `pnpm quality`、`./mvnw clean verify`、相关联动回归和视口检查。真实开发机生成质量、不同站点文案及工厂可读性待业务验收。

## ERP-165 候选市场参考手动录入（2026-12-23，本地）

- 分支 `feature/ERP-163-product-split-view`，HEAD 与 origin/main 为 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。同轮独占写入，ERP-163 至 ERP-165 累积未提交，未推送、未申请上线。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- [单款详情](../../frontend/src/components/launch/CandidateBrief.vue)支持手填参考售价、评分、评分数、近月购买与类目排名。无 ASIN、无采集或数值一致也可录入。保存、返回、切款、转开发共用校验。手填来源随字段保存，手动清除后可回显采集参考，采纳仅替换对应字段。[转开发](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/CandidateIntake.java)按近月购买实际来源传递依据与期间，不混入其他来源或已有数值的缺失说明。
- 在前端目录执行 `pnpm exec vitest run src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidateDemand,CandidateAssistant,candidateFacts}.test.ts src/views/CandidateWorkbenchView.test.ts`，6 个文件 41 项通过。`pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateAssessmentDialog.vue,CandidateBrief.vue,CandidateAssistant.vue,candidateAnalysis.ts,candidateMarket.ts,CandidateQuickPick.test.ts,CandidateAssessmentDialog.test.ts,candidateFacts.test.ts}` 和 `pnpm run typecheck` 通过。后端模块执行 `./mvnw -Dtest=VisualDevelopmentTest,LaunchWorkbenchTest test`，23 项通过，`./mvnw -DskipTests package` 成功。
- Chromium 使用独立 H2 合成样例验证无采集录入、无效评分聚焦、保存重开和未手动保存即转开发。模拟部分采集验证仅补空项、保留零和单独采纳。隔离服务已关闭。对照前版 JAR，仅 CandidateIntake.class 改变，无迁移。保留前版运行脚本及 JAR，经 `jiugeng-mvp:backend` 更新为 `erp165-metrics-20261223`，运行制品与打包结果 `cmp` 一致。`curl --noproxy '*' -fsS http://localhost:8080/actuator/health` 返回 UP，Vite 候选页 200 并返回录入组件。未触发外部采集或真实 AI 任务。交付前待合并验证本轮 `pnpm quality`、`./mvnw clean verify` 和受影响流程回归。

## ERP-165 取消候选审核并统一转入新品开发（2026-12-23，本地）

- 继续本轮独占任务。分支 `feature/ERP-163-product-split-view`，HEAD 与 origin/main 同为 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。累计 ERP-163 至 ERP-165 本地未提交，未推送、未交付上线。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)及[界面规范](../ui/UI_STANDARD.md)。
- [候选池](../../frontend/src/views/CandidateWorkbenchView.vue)只保留待挑选、暂不做、已转开发。移除送审、审批、淘汰、观察及复看入口，停用旧审批和重建接口。单款、对比和[新建项目](../../frontend/src/components/development/ProjectCreate.vue)共用[确认转入](../../frontend/src/components/launch/QuickDraft.vue)，主候选按实际项目关联归类。保留编辑权限、阻断风险检查、版本冲突和重复转入保护。转入后在开发中继续确认分析，未下发工厂。未迁移或删除历史业务数据。
- 后端模块执行 `./mvnw -Dtest=LaunchWorkbenchTest,DevelopmentControllerTest,SelectionResearchTest,SelectionControllerTest,VisualDevelopmentTest,CodexTaskControllerTest,WatchControllerTest test`，45 项通过。执行 `./mvnw -DskipTests package` 成功。前端目录执行 `pnpm exec vitest run src/components/launch/{QuickDraft,CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture,CandidateDemand,CandidateAssistant,candidateFacts,candidateOrigins}.test.ts src/views/{CandidateWorkbenchView,VisualDevelopmentView}.test.ts`，10 个文件共 55 项通过。修正模板排版后 `pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateQuickPick,CandidateBrief,CandidateCompare,CandidateAssistant,QuickDraft,CandidateAssessmentDialog,CandidateDemand}.vue src/views/CandidateWorkbenchView{.vue,.test.ts} src/components/development/{DevelopmentSource,ProjectCreate}.vue src/components/launch/candidateFacts.ts src/api/candidates.ts src/components/launch/{QuickDraft,candidateFacts,CandidateQuickPick,CandidateDemand,CandidateAssessmentDialog}.test.ts` 和 `pnpm run typecheck` 均通过。
- Chromium 在独立 H2 及本地 Vite 实操取消确认、暂不做、恢复、查看三种状态、编辑后转入、已关联查看项目，从新建项目选择候选、取消返回与确认。隔离服务已停止。对比前后制品应用资源，迁移文件未变，保留原启动脚本及 JAR 后通过 `jiugeng-mvp:backend` 切换到 `erp165-transfer-20261223`。本地运行 JAR 与本次打包结果 `cmp` 一致。执行 `curl -fsS --noproxy '*' http://127.0.0.1:8080/actuator/health` 返回 UP，候选页 HTTP 200，未登录候选 API 返回 401，Vite 仅提供三项筛选。文档链接、`git diff --check` 和暂存区核对通过。累计全量门禁、业务验收和线上发布待后续安排。

## ERP-165 候选需求指标预留（2026-12-23，本地）

- 同轮独占写入，分支 `feature/ERP-163-product-split-view`，HEAD 和 origin/main 均为 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。累计 ERP-163 至 ERP-165 未提交，未交付上线。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- [候选详情](../../frontend/src/components/launch/CandidateQuickPick.vue)左侧合并商品、市场参考和选品资料，顶部保存与审批，底部保留快捷决策。候选页和开发内来源只读弹窗均不再显示附件、操作记录和历史版本入口。原图、收集上传、AI 选图、来源证明和服务端记录保留。未改接口、数据库和项目记录。
- [需求指标](../../frontend/src/components/launch/CandidateDemand.vue)只展示待接入状态，可切换按日或按月、买家搜索词或 AI 建议词和口径说明。现有近月购买及带来源的人工数据独立展示，采纳销量同步来源。未接鸥鹭，不生成销量、季节性、关键词或排名。
- 在 `frontend` 下执行 `pnpm run typecheck`、`pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateQuickPick,CandidateBrief,CandidateCapture,CandidateAssessmentDialog,CandidateDemand}.vue src/views/DevelopmentWorkbenchView.vue src/components/launch/{CandidateQuickPick,CandidateDemand,CandidateAssessmentDialog}.test.ts` 均通过。更新旧标签页断言后，`pnpm exec vitest run src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture,CandidateDemand,CandidateAssistant,candidateFacts,candidateOrigins}.test.ts src/views/{CandidateWorkbenchView,VisualDevelopmentView}.test.ts` 通过 9 个文件、55 项。
- 本地 Vite 加载最新组件，`curl -fsS --noproxy '*' http://localhost:5173/selection/candidates` 返回 200，`curl -fsS --noproxy '*' http://127.0.0.1:8080/actuator/health` 返回 UP。Chromium 连接本地前端与隔离 H2，合成候选验证空态、切换指标保留输入、保存重开、草稿、风险拦截、送审锁定及窄屏布局。隔离服务已停止，持久运行环境未重启。文档链接与 `git diff --check` 通过。累计全量门禁和交接验收待用户安排，鸥鹭来源及口径待接入时核实。

## ERP-165 候选池单页详情（2026-12-23，本地）

- 同轮本地独占写入，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。只改前端及项目记录，累计 ERP-163 至 ERP-165 未提交，未申请上线。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 候选池取消“更多资料”，在单款页面直接读写选品资料、参考指标、改款、竞品、风险。附件和操作记录在本页按需展开，保留复看、观察、暂不做、草稿、审批、转开发及 AI 采纳来源。普通保存只更新当前款，状态改变才刷新队列。开发项目来源入口仍是只读。收集弹窗选填区更名为“收集信息”。关键词和销量分析仅设计原型，不接入正式界面或数据接口。
- `frontend` 下执行 `pnpm run typecheck`，修正测试中的文本框类型后通过。`pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateQuickPick,CandidateBrief,CandidateAssessmentDialog,CandidateCapture}.vue src/views/CandidateWorkbenchView.vue src/components/launch/CandidateQuickPick.test.ts` 通过。`pnpm exec vitest run src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture,CandidateAssistant,candidateFacts,candidateOrigins}.test.ts src/views/CandidateWorkbenchView.test.ts` 共 7 文件、41 项通过。
- Chromium 1440 × 900 连接本地 Vite 及隔离 H2，用合成候选实操收集、改写依据、展开附件及操作记录、返回重开、打开开发草稿、风险拦截、确认后送审和待审锁定。样例首屏正文宽高无溢出，隔离服务已停。随后只调整无数据时的提示和旧灵感文字兜底，已通过上述前端检查。
- `curl -fsS http://localhost:5173/selection/candidates` 返回 200，本地 Vite 已加载单页组件。`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，未重启持久服务。工作区无无关变更或暂存。`git diff --check` 和本次文档链接检查通过。累计全量门禁、浏览器多视口及业务验收待交接。

## ERP-165 候选资料精简和 AI 建议来源（2026-12-23，本地）

- 沿用同轮独占写入时段，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。工作区含本轮已分配的 ERP-163 至 ERP-165 改动，均未提交。没有申请上线。
- 单款详情和“更多资料”共用选品依据、改款想法、风险依据和竞品对比的来源标记。更多资料统一为选品资料、附件资料和操作记录，移除按历史状态分流的详细表单。打开不改写，主动保存或送审使用简化评估，保留历史字段、已有风险拦截、审批权限及开发项目只读入口。实现见[接手指南](../04-engineering/PROJECT_HANDOVER.md)，交互见[界面规范](../ui/UI_STANDARD.md)。
- 后端模块用 Java 21 执行 `./mvnw -Dtest=CodexTaskControllerTest test`，5 项通过。覆盖领取、返回、勾选、采纳、修改、保存版本和未登录访问。执行 `./mvnw -DskipTests package` 成功。对比本地前后 JAR 中应用资源，只有 `CodexTaskController.class` 不同，迁移文件无变化。备份原启动脚本和制品后在原 `jiugeng-mvp:backend` 更新为 `erp165-origins-20261223`，PID 和 JAR 核对一致。
- 在 `frontend` 下执行 `pnpm run typecheck` 通过。`pnpm exec eslint --fix --max-warnings=0 src/components/launch/{CandidateAssistant,CandidateBrief,CandidateAssessmentDialog,CandidateQuickPick,CandidateNote}.vue src/components/launch/{CandidateAssistant.test,CandidateQuickPick.test,CandidateAssessmentDialog.test,candidateOrigins,candidateOrigins.test}.ts` 通过。`pnpm exec vitest run src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture,CandidateAssistant,candidateFacts,candidateOrigins}.test.ts src/views/CandidateWorkbenchView.test.ts` 共 7 文件，40 项通过。
- Chromium 1440 × 900 连接 Vite 和隔离 H2，从收集图片到无简化标记的评估中候选。模拟来源标签复核分段展开、编辑后标记、附件与记录，资料正文横向溢出为 0。移除模拟后确认无证据时不标 AI，编辑后切栏自动保存，未确认风险时拦截，人工确认后提交进入待审核并锁定。未使用真实模型和持久业务数据。隔离端口 18084 已停止。
- `curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，`curl -fsS http://localhost:5173/selection/candidates` 为 200，Vite 已返回新版来源和正文组件，来源接口匿名访问 401。`git diff --check` 和本次文档链接检查通过。累计全量门禁及多视口回归留到交接时执行。

## ERP-165 候选转开发与 ERP-164 项目总览（2026-12-23，同轮本地更新）

- `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，沿用同轮已分配写入时段。本次仅调整前端、测试和记录。候选详情及来源项目顶部显示“更多资料”，项目内只读。单款隐藏冗余进度，保留款式管理。待分析总览优先展示选品依据、最近保存的改款方向和下一步，多款保留进度对照、工单和验收操作。见[模块定位](../04-engineering/PROJECT_HANDOVER.md)与[界面规范](../ui/UI_STANDARD.md)。
- `frontend` 下执行 `pnpm run typecheck`、`pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture}.vue src/views/DevelopmentWorkbenchView.vue src/components/development/{ProjectOverview,OverviewNote,DevelopmentStudio,DevelopmentSource}.vue src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture}.test.ts src/views/VisualDevelopmentView.test.ts src/components/development/DevelopmentStudio.test.ts` 通过。`pnpm exec vitest run src/components/launch/{CandidateQuickPick,CandidateAssessmentDialog,CandidatePicture}.test.ts src/components/development/{DevelopmentStudio,SamplingDesk}.test.ts src/views/{VisualDevelopmentView,CandidateWorkbenchView}.test.ts` 通过 7 个文件共 61 项。覆盖只读权限、单款和多款、候选大图、附件失败回退、暂停项目及编辑保护。
- 本地 Chromium 连接 Vite 和隔离 H2。使用测试候选实际收集图片、保存改款方向、创建单款和多款草稿，核对候选资料、附件、记录、保存重开及人工核查进入图纸。关闭来源资料保留当前输入与所选款式。1440 × 900 下附件从 800 × 506 的预览改为 1200 × 760 的原图，完整展示并可点开。模拟远端图片只请求 resolve 和 original，放大复用缓存。1280 × 720 与 390 × 844 下核实下一步按钮可见。未操作本地持久业务数据，临时 H2 已关闭。
- 本地 Vite 已提供新版组件和样式，`curl -fsS http://localhost:5173/selection/candidates` 和 `curl -fsS http://localhost:5173/product-development` 均为 200，`curl -fsS http://localhost:8080/actuator/health` 为 UP。`git diff --check` 通过，未重启持久服务、未提交、未申请上线。累计全量门禁、回归与多视口验收待交接。

## ERP-165 单款详情和更多资料（2026-12-23，同轮本地更新）

- `feature/ERP-163-product-split-view` 本地未提交。候选详情取消跨款缩略图栏，保留本款多图和顶部切换。更多资料按市场参考、基础信息、选品与改款、风险核查分区。长标题支持展开，类目排名独立一行，逐项核对和只填空项区分人工评估与采集值。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 在 `frontend` 执行 `pnpm run typecheck`、`pnpm exec eslint --max-warnings=0 src/components/launch/{CandidateQuickPick,CandidateBrief,CandidateAssessmentDialog}.vue src/views/CandidateWorkbenchView.vue src/components/launch/{CandidateAssessmentDialog,CandidateQuickPick}.test.ts` 通过，`pnpm exec vitest run src/components/launch/{CandidateAssessmentDialog,CandidateQuickPick,CandidateAssistant,candidateFacts}.test.ts src/views/CandidateWorkbenchView.test.ts` 通过 5 个文件、34 项。覆盖同款多图、零值、逐项采纳、失败保留输入和只读限制。
- Chromium 连接本地 Vite 和隔离 H2，用测试候选及模拟采集值复核。1440 × 900 下长标题从单行溢出改为两行，标题和正文横向溢出均为 0，方向键可切款并返回。390 × 844 下展开及收起标题、四个栏目切换与正文回顶正常。改写选品依据后切换栏目、关闭重开，确认保存，再还原测试字段并重开核实。隔离服务已停。
- `curl -fsS http://localhost:5173/selection/candidates` 返回 200。Vite 提供移除跨款栏后的组件和新样式，`curl -fsS http://localhost:8080/actuator/health` 为 UP。`git diff --check` 通过。未重启持久服务，未改数据库结构。累计全量检查、回归和多视口验收留待交接，未申请上线。

## ERP-165 候选图片与 Codex 选品助手（2026-12-23，同轮本地更新）

- 沿用已分配的 ERP-165 独占写入时段、`feature/ERP-163-product-split-view` 和同轮工作区，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。仅改前端与记录。未提交、未推送、未申请生产发布。
- 远端图片原先使用最长边 160 像素的普通缩略图。候选卡片、对比图改为按需读取受控原图，保留缓存、权限和详情预览优先级。上传附件继续使用最长边 800 像素的预览，快捷切换使用小图。常规桌面显示五列。详情新增可展开标题、依据明细、常驻决策操作和四步选品助手。简要评估和详情共享输入与任务，核对版本、原始字段和选附图片后再带入人工选中的文字。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)。
- 在 `frontend` 执行 `pnpm run typecheck` 和 `pnpm exec eslint --max-warnings=0 src/components/launch/{CandidatePicture,CandidateQuickPick,CandidateBrief,CandidateAssistant,CandidateCompare,CandidateAssessmentDialog}.vue src/components/{AuthenticatedCatalogImage,development/CodexTasks}.vue src/composables/useCodexTask.ts src/components/launch/candidateAnalysis.ts src/views/CandidateWorkbenchView.vue src/components/{AuthenticatedCatalogImage,launch/CandidateQuickPick,launch/CandidateAssistant}.test.ts` 均通过。执行 `pnpm exec vitest run src/components/{development/CodexTasks,launch/CandidateAssessmentDialog,launch/CandidateQuickPick,launch/CandidateAssistant,development/DevelopmentStudio,development/DesignWorkspace,launch/candidateFacts,AuthenticatedCatalogImage}.test.ts src/views/CandidateWorkbenchView.test.ts`，9 个文件 52 项通过。
- 本地 Chromium 使用 5173 和隔离 H2 的 18084 验证。1440 × 900 实测五列，1280 × 720 的 20 款受控图片模拟用例初载 10 个原图请求，滚动至快捷切换栏后确认该栏 7 张缩略图。长标题可展开。390 × 844 下详情与助手无横向溢出，决策按钮可见。使用仓库连接器在隔离环境实际配对、创建、领取、读取所选预览、回传预设建议、跨入口核对、只采纳开发方向并保存刷新。未请求外部模型，未发送业务数据，临时服务已停止。
- 本机 Vite 已提供更新后的页面、组件及样式，`curl -fsS http://localhost:5173/selection/candidates` 返回 200，`curl -fsS http://localhost:8080/actuator/health` 为 UP。未重启后端，未修改数据库结构。`git diff --check` 通过，正式交接时再执行累计门禁、回归与多视口验证。

## ERP-165 看图挑款和 ERP-163 产品管理（2026-12-23，同轮本地更新）

- PJM 确认沿用 `feature/ERP-163-product-split-view` 的独占写入时段和 ERP-163/164/165 累计工作区，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。以下入口说明取代同日早先的卡片和列表方案。未提交、未推送、未申请生产发布。
- 候选池默认展示待挑选图片。点击后逐款查看，可切换保存改款想法、暂不做、7 天后看和撤销。高级评估与原审核流程保留在更多资料。可从单款或 2 至 6 款对比创建待分析草稿，主参考关联一个项目，其余款保留原状态。草稿不产生通过审核的记录。正式提交设计、确认设计和下发打样前检查人工核查。重复 ASIN 打开已有候选。见[交接指南](../04-engineering/PROJECT_HANDOVER.md)。
- 产品父体滚出左栏后才显示“定位当前”。子体与资料使用蓝色、薄荷绿选中态。父体详情固定外框并在内容区滚动。未关联辅料计入子体待补，具有相应权限时直接跳到辅料选择。
- 后端目录使用 JDK 21 执行 `./mvnw -q -Dtest=LaunchWorkbenchTest,VisualDevelopmentTest,CodexTaskControllerTest test`，27 项通过。执行 `./mvnw -q -DskipTests package` 成功。
- 在 `frontend` 执行 `pnpm run typecheck` 及 `pnpm exec eslint --max-warnings=0 src/views/{CandidateWorkbenchView.vue,CandidateWorkbenchView.test.ts,ProductMonitoringView.vue} src/api/{launch,candidates}.ts src/components/WatchStoreDetail.vue src/components/launch/{CandidateAssessmentDialog,CandidateBrief,CandidateTransfer,CandidateCompare,CandidateReview,CandidateLinks,CandidatePicture,CandidateCapture}.vue src/components/launch/candidateFacts.ts src/components/development/{ProjectCreate,DevelopmentSource}.vue src/components/development/{CodexTasks,ProjectOverview,DevelopmentStudio}.vue src/components/development/candidateReference.ts src/components/launch/candidateFacts.test.ts src/components/launch/{CandidateQuickPick,QuickDraft}.vue src/views/{ProductsView.vue,ProductsView.test.ts} src/composables/useProductSplit.ts src/components/{ProductEditDialog,ProductForm}.vue src/components/launch/CandidateQuickPick.test.ts`，均通过。
- 在 `frontend` 执行 `pnpm exec vitest run src/components/launch/{candidateFacts,CandidateQuickPick}.test.ts src/views/{CandidateWorkbenchView,ProductMonitoringView,VisualDevelopmentView,DevelopmentWorkbenchView}.test.ts src/components/{WatchStoreDetail,launch/CandidateAssessmentDialog,development/DevelopmentSource,development/CodexTasks}.test.ts`，10 个文件 69 项通过。执行 `pnpm exec vitest run src/views/ProductsView.test.ts src/components/{ParentProductDetailDialog,ProductForm}.test.ts`，实际匹配 ProductsView 和 ProductForm 两个文件，44 项通过。执行 `pnpm exec vitest run src/components/{ProductEditDialog,ProductHistoryTable,ProductFormProtection}.test.ts`，3 个文件 6 项通过。
- Chromium 使用本地 5173 页面及 18084 隔离 H2 接口核对收集图片、ASIN 与同一商品链接只留一条、箭头切换并保存、复看与暂不做撤销、更多资料、三款合并、单款创建两种款式、已转开发回看。1060 × 575 窗口的按钮返回与浏览器后退均恢复滚动位置。390 像素宽时详情未出现横向溢出。1440 × 900 下验证父体定位、视图切换、补充辅料焦点及变更记录延迟响应，切换前、加载中、完成后外框均为 1000 × 720。已停止隔离服务，未发起外部 Codex 分析。
- 迁移前备份本地 MySQL、原运行包、启动脚本和配置，`gzip -t` 与备份完成标记均通过。Flyway V123 成功，`selection_followup.parked` 已存在。升级前后候选与 ASIN 统计、按 ID 排序的全部非空 ASIN 和 ID 逐行一致。运行包 `erp165-gallery-20261223` 与本轮打包文件一致。`curl -fsS http://localhost:8080/actuator/health` 为 UP，未登录候选 API 返回 401，5173 候选池和产品管理入口、快选组件和样式返回 200。`git diff --check` 通过。完整门禁、跨模块回归和全视口验证待用户要求交接时统一执行。

## ERP-165 候选池与新品开发（2026-12-23，仅本地）

- PJM 已分配 ERP-165，沿用 `feature/ERP-163-product-split-view` 的独占写入时段，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留 ERP-163/164 未提交工作。本轮未提交、未推送，未申请生产发布。
- 收集支持美国站 ASIN、商品链接、其他平台、图片及灵感。重复 ASIN 打开原候选。监控入池、简要评估、2 至 6 款竞品对比、审核交接、开发进度回看、到期观察和复盘已衔接。候选 Codex 任务沿用手动配对和人工选择建议，不能替代风险结论。来源说明见[交接指南](../04-engineering/PROJECT_HANDOVER.md)。
- 已备份本地 MySQL、原运行包及配置，`gzip -t` 成功。V122 仅新增四张表，Flyway 记录成功。升级前后对 `selection_candidate` 统计及按 ID 排序的所有非空 ASIN 与候选 ID 逐行比对均一致。未将业务值写入本报告。
- 后端目录使用 JDK 21 执行 `./mvnw -q -Dtest=LaunchWorkbenchTest,VisualDevelopmentTest,CodexTaskControllerTest test` 26 项通过，`./mvnw -q -Dtest=WatchControllerTest#safeBaselineDiffAndCandidateTraceSurviveFormalWorkflow+storeProductEntersCandidatePoolWithImageAndDeduplicates,SelectionControllerTest test` 6 项通过，`./mvnw -q -DskipTests package` 成功。
- 在 `frontend` 执行 `pnpm run typecheck`、`pnpm exec eslint --max-warnings=0 src/views/{CandidateWorkbenchView.vue,CandidateWorkbenchView.test.ts,ProductMonitoringView.vue} src/api/{launch,candidates}.ts src/components/WatchStoreDetail.vue src/components/launch/{CandidateAssessmentDialog,CandidateBrief,CandidateTransfer,CandidateCompare,CandidateReview,CandidateLinks,CandidatePicture,CandidateCapture}.vue src/components/launch/candidateFacts.ts src/components/development/{ProjectCreate,DevelopmentSource}.vue src/components/development/{CodexTasks,ProjectOverview,DevelopmentStudio}.vue src/components/development/candidateReference.ts src/components/launch/candidateFacts.test.ts` 均通过。`pnpm exec vitest run src/components/launch/candidateFacts.test.ts src/views/{CandidateWorkbenchView,ProductMonitoringView,VisualDevelopmentView,DevelopmentWorkbenchView}.test.ts src/components/{WatchStoreDetail,launch/CandidateAssessmentDialog,development/DevelopmentSource,development/CodexTasks}.test.ts` 9 文件 64 项通过，`node --test ../scripts/codex/jiugeng-new-product.test.mjs` 4 项通过。连接器和配对流程使用隔离数据，未调用实际外部模型。
- 本地 Chromium 使用 5173 页面及 18084 隔离 H2 接口核对录入图片和灵感、三款对比、选定主候选、风险初判、审核、两款交接、参考图、开发草稿、复看及列表切换。另核对 390 像素候选池和侧栏无整页横溢，1366 像素下 ASIN 与链接重复录入只生成一个候选。隔离服务已停止。外部真实采集和模型建议质量未验收。
- `jiugeng-mvp` 本地后端已运行 `erp165-candidate-final-20261223`，`curl -fsS http://localhost:8080/actuator/health` 返回 UP，未登录访问候选接口返回 401。Vite 候选池、简要评估和开发总览模块均返回 200。`git diff --check` 通过。完整应用门禁、累计跨模块回归和全视口检查待用户要求交接时统一执行。

## ERP-163/164 产品视图和新品项目列表（2026-12-23，本地追加）

- 沿用 PJM 分配的 `feature/ERP-163-product-split-view` 及独占写入时段，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。本次仅调整前端、测试和说明。累计 101 项均属本轮，未暂存、未提交、未上线。
- 右栏标题内切换子体和资料，保持工具栏和父体位置，返回时恢复子体滚动。切换到其他 SKU 清除上款资料筛选。项目列表原七个状态入口合并为状态筛选，阶段及详情内六个业务入口保留。卡片和列表均可按权限确认删除。沿用服务端软删除，解除候选关联，保留已建档产品和历史资料，页面不可恢复。
- 在 `frontend` 执行 `pnpm exec eslint --max-warnings=0 src/views/{DevelopmentWorkbenchView,ProductsView}.vue src/components/{development/{DeskIcon,ProductLibrary},UiConfirmationHost}.vue src/views/{DevelopmentWorkbenchView,VisualDevelopmentView}.test.ts src/state/uiConfirmation.ts src/composables/useProductSplit.ts e2e/products.smoke.ts src/components/{development/AssetVault,UiConfirmationHost}.test.ts`、`pnpm run typecheck` 通过。`pnpm exec vitest run src/views/{ProductsView,DevelopmentWorkbenchView,VisualDevelopmentView}.test.ts src/components/{development/AssetVault,UiConfirmationHost}.test.ts` 5 文件 69 项通过，覆盖权限、取消、分页、重复请求、版本冲突、切款和确认框。
- `pnpm exec playwright test --config=/tmp/jg164nav-playwright.cjs --grep '1280px|360px|per-style acceptance'` 3 项通过。临时配置仅选取 `e2e/products.smoke.ts` 和 `e2e/development-handover.smoke.ts`，Chromium 单 worker 连接 5173。通过隔离服务与合成数据核对 1366 × 820 和 390 × 840。桌面标题纵向位移从 100 px 降至 0，父体名称横向位移从 25 px 降至 0。核对上架草稿保留及放弃、状态筛选与重置、取消删除和确认删除。截图留在仓库外。临时 18084 服务已关闭，未对日常库写入测试数据。
- 本地 Vite 已加载修改。直连 5173 的 `/products`、`/product-development` 及相关组件均返回 200，8080 的 `/actuator/health` 返回 UP。`git diff --check` 通过。完整门禁、跨模块回归及视口矩阵待用户要求交接时统一执行。

## ERP-164 新品开发组合版（2026-12-23，仅本地）

- PJM 确认沿用 ERP-163/164 的独占写槽及 `feature/ERP-163-product-split-view`。基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`，保留前序 94 项修改。本次以用户确认的 `development-unified.html` 取代先前原型作为新品开发页面的参考。真实 ERP 菜单、能力控制和数据来源沿用原系统。
- 总览按款式切换图纸、打样、工单与交接状态。工单可直接回复、附图和定位，逐款进度与下一步保留在总览下方。链接及创意立项可指定首款，已有候选沿用关联项目。设计与审样改为大图、右侧操作、底部切款，保留图纸版本和逐项验收。首页只显示工厂待办，刚回传的实拍可在当前页回看。交接后产品资料可按站点补带此前未勾选的上架草稿，仅限空站点，严禁覆盖已有内容。保留项目记录、附件、归档与导出。样品支持回查库位与更新。
- 前端在 `frontend` 下执行 `pnpm exec eslint --max-warnings=0 src/components/development src/views/{DevelopmentWorkbenchView,DashboardView,SamplesView,ProductsView}.vue src/views/{DashboardFormalView,VisualDevelopmentView,DevelopmentWorkbenchView}.test.ts src/api/{visualDevelopment,developmentHandover}.ts e2e/development-handover.smoke.ts`、`pnpm run typecheck` 均通过。`pnpm exec vitest run src/components/development src/views/{VisualDevelopmentView,DevelopmentWorkbenchView,DashboardFormalView,ProductsView,SamplesView,DashboardView}.test.ts` 13 文件、117 项通过。`pnpm exec playwright test --config=/tmp/jg164-playwright.cjs` 1 项通过，覆盖窄屏图纸高度、交接、产品资料、识别图与站点主图。仓库根目录 `node --test scripts/codex/jiugeng-new-product.test.mjs` 4 项通过。
- 后端工程执行 `./mvnw -q -Dtest=StyleHandoverTest,FactorySamplingTest,VisualDevelopmentTest,DevelopmentControllerTest test` 30 项通过，`./mvnw -q -DskipTests package` 通过。与上一本地包比较 BOOT-INF 内容，只有 ProductLibrary 和 ProductLibraryController 两个 class 变化，无数据库迁移。保留原包及配置副本，沿用原 tmux 与持久库，新包位于 `.local/releases/backend/erp164-unified-20261223/backend.jar`。运行路径与包文件 `cmp -s` 比较通过，`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP，未登录产品资料请求返回 401。5173 的新品、首页、产品、样品入口均返回 200，已核对工作台、审样和窄屏修正模块由 Vite 提供。
- 用隔离测试服务、合成项目和实际前端核对首款建档、切款保留工单与验收草稿、答复与确认、实拍回传、退回重打、第二轮与历史、验收、交接、单站草稿补带、入库及库位回显。修复窄屏图纸高度为零并复测。36 张实际页面截图及离线索引留在仓库外，逐张解码、左右切换、缩放及窄屏宽度检查通过。临时服务已关闭，未在日常库创建测试单。手机通过浏览器模拟，未做真机相机或外部 AI 实调。手动 Codex 桥接保持原流程。
- `git diff --check` 通过。累计工作区 98 项均属本轮，未暂存或提交，未触发线上发布。完整迭代门禁、跨模块回归和完整视口矩阵待用户要求交接时统一执行。

## ERP-164 新品开发重做与逐页对照（2026-12-23，同轮整改，本地）

- PJM 确认沿用 ERP-163/164 独占写槽、`feature/ERP-163-product-split-view` 和基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。按用户确认的 `new-product-desk` 和 `product-assets-handover` 两套交互原型重做主流程，以下记录替代同日初版的页面及验收结论。累计修改保留，未暂存、提交、推送、合并或上线，业务验收待用户确认。
- 工作台更换为六个入口，按款展示下一步、图纸和工单，工厂首页只处理打样。立项可从创意、链接和候选开始。选品需人工核查，设计可选择下发范围，上架准备与打样可并行。项目记录承接文件与管理操作。产品管理右侧可维护图库、生产版本、站点上架资料与操作记录。单款交接可创建父体和 SKU 或关联已有档案，样品管理支持补登库位和查阅。
- 改图按款保留已下发版本、在制任务、工单与验收依据。交接强制核验对应尺寸图及实拍，避免跨款带图，交接后停留当前款回执。补库位后回执和产品资料显示当前值。项目切换时丢弃过期刷新结果。手动 Codex 任务按当前用户显示，回传建议只带入勾选项。
- 后端在工程目录执行 `./mvnw -q -Dtest=ApplicationModulesTest,DevelopmentMigrationTest,DevelopmentExportsTest,DevelopmentControllerTest,FactorySamplingTest,VisualDevelopmentTest,StyleHandoverTest,CodexTaskControllerTest,HandoverImagesTest,DashboardControllerTest package`，当轮 Surefire 报告 10 个测试类 63 项通过，无失败或跳过。根目录 `node --test scripts/codex/jiugeng-new-product.test.mjs` 4 项通过。
- 前端目录执行 `pnpm run typecheck` 和 `pnpm exec eslint --max-warnings=0 src/components/development src/views/{DevelopmentWorkbenchView,ProductsView}.vue src/views/{DashboardFormalView,VisualDevelopmentView,DevelopmentWorkbenchView}.test.ts src/api/{visualDevelopment,developmentHandover}.ts e2e/development-handover.smoke.ts` 通过。`pnpm exec vitest run src/components/development src/views/{VisualDevelopmentView,DevelopmentWorkbenchView,DashboardFormalView,ProductsView,SamplesView,DashboardView}.test.ts` 13 个文件 108 项通过。`pnpm exec playwright test --config=/tmp/jg164-playwright.cjs` 复用本地前端，合成响应下交接到产品资料的浏览器用例 1 项通过。
- 另用隔离测试库和真实 Java 接口做浏览器验收，覆盖创意立项、确认核查、上传和下发图纸、首页开始及回传、逐款验收、建档交接、补库位和回查。手动桥接经隔离账号领取及回传测试建议，核实选择性带入和保留未选项。35 张实页截图对照 30 个原型画面，包含同一环节的不同状态。离线验收册在工作区外，35 项逐页加载、原图、键盘和窄屏检查通过。测试服务已关闭。未向日常库插入测试单。手机为浏览器模拟，未验证真机相机、真实账号配对或外部模型出图。
- 本轮复用已备份的持久库和本地服务，无新增迁移或清库。后端包经 `cmp -s` 对比一致，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，未登录请求 `/api/v1/samples/style-handovers` 返回 401。5173 的 `/product-development`、`/products`、`/samples` 均返回 200，已核对 Vite 返回的六个入口和本轮修复。`git diff --check` 通过。用户要求发布交接时再执行整轮 `pnpm quality`、`./mvnw clean verify` 及浏览器回归。

## ERP-164 新品开发与产品资料（2026-12-23，初版记录）

- PJM 将 ERP-164 并入 ERP-163 当前独占写槽。沿用 `feature/ERP-163-product-split-view` 和基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。保留原双栏修改，本轮无提交、暂存、推送或线上部署。业务验收和发布前整轮门禁待执行。
- 新品开发支持总览、选品与风险核查、设计版本、多款打样、图纸工单、回传实拍、验收与并行上架准备。首页只列下发的打样单，原生产台账可继续查阅。按款定样可建父体、加 SKU 或关联现有 SKU，样品可随单入库或稍后登记。图库、适用款式、生产资料版本、分站点图文及视频资料、操作记录在产品管理右栏维护。已有 SKU 识别图和在用站点文案优先保留，整项目交接和旧资料入口保留。
- 本机 `jiugeng_erp` 采用手动配对、领取、预览、回传及逐项确认。开发项目和产品资料的过期任务受版本校验。仅生成建议文本，可结合已选图片或 PDF 首页核图，成品图纸、图片及视频由用户上传。未调用外部付费模型，未对真实账号执行配对和业务写入。
- 本地迁移前在受忽略的备份目录保存 MySQL 一致性转储、之前的后端包、启动脚本和运行配置，`gzip -t` 成功。保留持久库和现有采集隔离设置。复用 `jiugeng-mvp`，本地后端包与工程打包产物 `cmp -s` 一致。MySQL `SELECT version,success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 4` 返回 121、120、119、118 均为 1。`curl -fsS http://127.0.0.1:8080/actuator/health` 为 UP。5173 上 `/product-development`、`/products`、`/samples`、`/home` 及新增工作区模块均为 HTTP 200。
- 后端工程执行 `./mvnw -q -Dtest=ApplicationModulesTest,DevelopmentMigrationTest,DevelopmentExportsTest,DevelopmentControllerTest,FactorySamplingTest,VisualDevelopmentTest,StyleHandoverTest,CodexTaskControllerTest,HandoverImagesTest,DashboardControllerTest package`，11 个测试类共 58 项通过，包含同名模拟首页测试。覆盖模块边界、迁移、交接回滚与重试、追加同父体款式、改图保留已交接证据、图库和版本、原图、工厂任务及权限。
- 前端工程执行 `pnpm run typecheck`、本次涉及的 Vue、TS 与浏览器测试文件的 `pnpm exec eslint --max-warnings=0`，以及 `pnpm exec vitest run src/components/development src/views/{VisualDevelopmentView,DevelopmentWorkbenchView,DashboardFormalView,ProductionDevelopmentView,ProductsView,SamplesView,CandidateDevelopmentLink}.test.ts`。12 个文件共 100 项通过。卡片入口更新后单独复查 `pnpm exec vitest run src/views/DevelopmentWorkbenchView.test.ts`。使用临时配置 `pnpm exec playwright test --config=/tmp/jg164-playwright.cjs` 指向现有 5173，运行 `frontend/e2e/development-handover.smoke.ts`，1366 × 820 下用拦截接口的合成数据通过 1 项，覆盖总览、选择定样、建档、进入对应 SKU、查看上架资料和返回子体列表。
- 仓库根目录执行 `node --test scripts/codex/jiugeng-new-product.test.mjs`，4 项通过。核对本机 MCP 初始化、五个工具的发现、未配对列表请求被拒及未登录资料接口返回 401。真实开发机账号人工配对、移动端实拍与业务验收尚待确认。发布交接前按完整迭代执行 `pnpm quality`、`./mvnw clean verify` 及适用的浏览器回归。


## ERP-163 产品管理双栏（2026-12-22，Codex 本地）

- PJM 分配本地独占写槽，分支 `feature/ERP-163-product-split-view`，基线 `26b1b85f274d962399e7d2c5e9f0f5d0352e4580`。当前仅本地可用，未提交、未暂存、未交付发布。仅前端、定向测试及文档，未更改数据库、服务端、依赖或导入契约。
- 产品管理改为左侧父体、右侧子体独立滚动，支持找回当前父体、恢复各组位置、标准与紧凑密度、搜索结果对照、按规格排序和同组连续查看或编辑。保留原筛选与列偏好、父体分页、跨父体勾选、导入导出、回收站、图片、详情、库存、关联资料和权限。原型示例的每箱装量及通用子体备注没有产品主档字段，未补造数据，客户 SKU 编码仍由客户商品维护。详见[排查索引](../04-engineering/PROJECT_HANDOVER.md)。
- 在 `frontend` 执行 `pnpm exec vitest run src/views/ProductsView.test.ts src/components/{ProductEditDialog,ProductForm,ProductFormProtection,SkuDetailDialog}.test.ts`，5 个文件 55 项通过。覆盖同组对照不可勾选、切组保持选择、搜索清空和重进页面恢复、关联客户权限与重试、切换子体防误丢修改。执行 `pnpm exec vue-tsc --noEmit` 通过。修正标题换行后执行 `pnpm exec eslint src/{views/ProductsView.vue,views/ProductsView.test.ts,composables/useProductSplit.ts,components/ProductForm.vue,components/ProductEditDialog.vue,components/SkuDetailDialog.vue,components/ProductSiblingNav.vue} e2e/products.smoke.ts --max-warnings=0` 通过。
- 从仓库根目录设置 `d="$PWD/.local/erp163/split.ikWe5p"`，在 `frontend` 执行 `pnpm exec playwright test --config="$d/local.config.cjs" --grep '1280px' --output="$d/pw1280"` 和 `pnpm exec playwright test --config="$d/local.config.cjs" --grep '360px' --output="$d/pw360"`，各 1 项通过。临时配置直连本地 5173，Chromium 使用合成数据拦截 API，未写入业务数据。确认左右滚轮互不带动、表头和工作区分页稳定、切组返回、图片预览、快速搜索、子体连续编辑与窄屏按钮可见。初次运行的测试拦截规则误拦 Vite 源模块，已收窄到 API v1。
- 复用 `jiugeng-mvp` 现有 Vite 热更新。仓库根目录执行 `curl -fsS -o /dev/null -w '%{http_code}' http://127.0.0.1:5173/products` 返回 200，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP，直接读取本地视图、组合函数和样式均含新双栏标记。未重启服务。执行 `git diff --check` 通过。待用户明确要求交接时统一完成 `pnpm quality`、完整浏览器回归与视口矩阵。实际业务数据和账号验收待完成。

## ERP-157–162 已发布并核验（2026-12-22，PJM）

- 完整功能提交 `678cece0b1258d1978c08f1b4d89f59090cd9dcc`（44 个授权文件）；[PR #64](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/64) 在精确候选 preflight 与五项必需 CI 成功后按保护合入。应用 main SHA：`1caa133aa5d6b6879f82f21c6118ff158ea7ab63`。下方“本地/未提交/未上线”均为历史交接状态。
- [Production 51002234250 attempt 1](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51002234250) success，实际 deploy success、非 skipped；北京时间 15:38:51–15:44:51，共 6 分钟，deploy 2 分 13 秒。前后端同批，无迁移、依赖或导入契约变更。
- 发布后 `ok=true`、`issues=[]`，11 项主机检查全部通过，118 项迁移与应用要求集合完全一致；三供应商 configured，文件安全及全部运行时配置一致。双公网入口独立 HTTP 200、revision 均匹配上述应用 SHA。SMS accepted，仅受理不代表送达。
- 上传 83,200,219 字节、80 块、1 次状态查询、0 重试；传输 80.257 秒、客户端总耗时 120.677 秒。[完整证据与门禁链接](../../deliverables/pjm/ERP157_162_RELEASE_EVIDENCE_2026-12-22.md)。[独立结果报告](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51003233974) verified。
- 保留 PR #63 的 ERP-156 历史归档，一并通过文档保护 PR 收尾；不为文档 SHA 重复部署。未重启本地服务、未改预算/凭据/配置/备份/锁。实体打印扫码、外部存储、真实规模 HS 查询与业务验收边界保留。

## ERP-157 至 ERP-162 统一验证与生产发布交接（2026-12-22，Codex）

- 用户明确要求“部署线上”，本节更新下方本地记录的授权及验证状态。分支 `fix/ERP-157-pdf-tools-quality`，HEAD 和本地 origin/main 均为 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。共 38 个已跟踪文件修改、6 个未跟踪新文件，均未提交、未暂存，无无关改动。交接后由 PJM 独占工作区，负责复核、提交、合并、部署和线上核验。此记录不代表已经上线或业务验收。
- 同轮范围包括 PDF 工具边距、拆分选页及保真，客户资料和客户商品，报关单据选品、明细与校验，HS 品名选择和历史带入，以及首页双栏和移除顶部刷新按钮。后端仅涉及客户报关资料查询及客户商品选品排序，无数据库迁移、依赖或导入契约变更。详见[模块索引](../04-engineering/PROJECT_HANDOVER.md)。注意纳入 `frontend/e2e/{customer-customs-picker,customer-products}.smoke.ts`、`frontend/src/components/{CustomsDocumentChecks,CustomsLineNumber,CustomsOptionPicker}.vue` 和 `frontend/src/styles/customerProducts.css`。
- 前端目录执行 `pnpm quality`，ESLint、199 个文件的 1112 项测试、Vue 类型检查和生产构建均通过。保留 PDF 相关分块超过 500 kB 的构建提示。后端工程执行 `./mvnw clean verify` 成功，556 项中 555 项通过，0 失败、0 错误。未配置 ERP_OSS_PROBE，按条件跳过 1 项 OssConnectivityTest。
- 本地临时目录 `d="$PWD/.local/erp162/release.fD5887"` 从仓库根目录设置。前端目录执行 `pnpm exec playwright test --output="$d/pw-results"`，本地生产构建预览 28 项全部通过。在仓库根目录执行 `node "$d/home.cjs" <宽> <高>`、`node "$d/shipments.cjs" <宽> <高>`，宽高依次为 1280×800、800×600、360×800。3 组首页和 15 组发货检查通过，覆盖父体顺序、备注、附件、部分转入、导出和下载，国内外 6 组首页与今日发货管理 PNG 逐字节相同。脚本与结果仅保留在本地，使用合成数据。
- `git diff --check`、新增文件空白、文档链接及工作区范围检查通过。PDF 沿用本轮 203 和 300 DPI 合成条码共 92 次解码匹配结果。未验证实体打印机、扫码枪、外部存储或真实业务数据规模下的 HS 查询耗时。上线状态由 PJM 确认。

## ERP-162 晨光双栏首页（2026-12-22，Codex 本地）

- 同轮追加移除顶部刷新按钮及预留列。保留首次加载、窗口重新获得焦点时的更新和业务操作后的刷新。前端 `pnpm exec vitest run src/views/DashboardFormalView.test.ts` 3 项通过，`pnpm exec eslint src/views/DashboardView.vue src/views/DashboardFormalView.test.ts --max-warnings=0` 通过。更新本地检查脚本后执行 `node .local/erp162/navigation.cjs 1280` 通过，1280px 下四个入口各宽 308.5px，360px 下两行各两项，左右均无多余空位，窗口重新聚焦正常请求清单。本地 Vite 已生效。
- PJM 确认延续本轮独占任务，分支 `fix/ERP-157-pdf-tools-quality`，基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`，保留 ERP-157 至 ERP-161 本地改动。仅调整[首页](../../frontend/src/views/DashboardView.vue)、[双栏](../../frontend/src/components/HomeShipmentBoard.vue)、[商品行](../../frontend/src/components/HomeShipmentCard.vue)，补充[交互测试](../../frontend/src/views/ShipmentDispatch.test.ts)。保留原菜单，移除原型问候横幅。临期和超时提醒仅定位已加载记录，保留原有互斥勾选、导出和确认流程。
- 前端运行 `pnpm exec vitest run src/views/ShipmentDispatch.test.ts src/views/DashboardFormalView.test.ts src/components/HomeShipmentBoard.test.ts -t 'locates deadlines|opens an overdue|mutually exclusive|loads three worklists|approved development|both empty lanes|does not periodically|keeps the remaining FBA|highlights export|groups foreign variants|always shows an explicit remark|dispatches a selected lane|shows flat complete lists|hides label generation'`，14 项通过，13 项未选。运行 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp162.json` 和 `pnpm exec eslint src/views/{DashboardView.vue,ShipmentDispatch.test.ts} src/components/HomeShipment{Board,Card}.vue --max-warnings=0` 通过。临时类型检查配置仅包含首页、发货交互测试及其依赖。
- 根目录本地合成数据检查 `node .local/erp162/home.cjs 1280`、`node .local/erp162/home.cjs 360`、`node .local/erp162/navigation.cjs 1280` 通过，检查分组、数量对齐、长备注、分箱预览、四入口、提醒、刷新和底部操作。滚动 341px 后两个栏头偏移均为 0。宽屏长文件名改为独立行后复跑 `node .local/erp162/files.cjs 1580` 和前端 `pnpm exec eslint src/components/HomeShipmentCard.vue --max-warnings=0` 通过，两页签分别检查 32 个标签文件及 2 份说明书。临时脚本未纳入版本管理，未写入真实单据。
- 复用 `jiugeng-mvp` 的 Vite 热更新。`curl -fsS -o /dev/null -w '%{http_code}' http://127.0.0.1:5173/home` 返回 200，三份 Vue 模块均返回 200 且含新界面标记。`curl --noproxy '*' -fsS http://127.0.0.1:8080/actuator/health` 返回 UP。未重启服务、改后端或迁移数据库。对照 HEAD 核对业务函数、商品字段及底部操作，`git diff --check` 通过。未提交、未交接发布、未上线。整轮前后端完整门禁、回归和视口矩阵待用户要求交接时统一执行，业务验收待用户确认。

## ERP-161 选择已有 HS 与品名后自动核对明细（2026-12-22，Codex 本地）

- PJM 确认同轮修正，沿用 `fix/ERP-157-pdf-tools-quality` 和基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。原选择器仅修改表单值，未触发手输时的历史查询，重复选择还会提前退出。现已接回[历史核对流程](../../frontend/src/components/CustomerCustomsFields.vue)，按编码和品名匹配后分页。确认前可编辑，放弃带入保留所选配对。排除当前商品和已删除来源，空结果给出提示，保留手动查看同 HS 全部历史的入口。
- 后端执行 `./mvnw -Dtest='CustomerControllerTest#customsOptions*+customsHistory*+sameHsCustomsHistory*' test`，3 项通过，覆盖同码不同品名、特殊字符、分页、排除、权限和原始历史查询。`./mvnw -DskipTests package` 成功。新旧 JAR 的 BOOT-INF/classes 仅 CustomerController 与 CustomerService 变化，迁移文件一致。保留旧包及启动脚本后执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认端口释放后执行 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。本地新包 `.local/releases/backend/erp161-hs-history-20261222/backend.jar` 的 SHA-256 为 `62a6d53207825b11da7132b331272f3e0f77ae2b28d13cb882bf0f5536c61899`。已核对进程使用新包及 mysql 配置，健康检查 UP，匿名请求历史接口返回 401，5173 客户商品页面 HTTP 200，Vite 已加载新核对逻辑。
- 前端执行 `pnpm exec vitest run src/components/CustomerCustomsFields.test.ts src/components/CustomsFields.test.ts`，16 项通过。`pnpm exec playwright test -c node_modules/.tmp/erp161.config.cjs -g 'customer products keep|history confirms.*1280px' --timeout 20000`，2 项通过，合成数据验证首次选择、取消、重选、修改确认、切换商品及原历史核对。修正一处模板属性排版后，`pnpm exec eslint src/api/customers.ts src/components/{CustomerCustomsFields,CustomsOptionPicker}.vue src/components/CustomerCustomsFields.test.ts e2e/customer-products.smoke.ts --max-warnings=0`、`pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp161b.json` 及 `git diff --check` 通过。保留本轮已有改动，未提交、交接或上线。完整门禁及回归待本轮交接。

## ERP-161 同轮追加 · 父体、报关图片与 HS 品名选择（2026-12-21，Codex 本地）

- PJM 已确认延续同一分支和本地独占写入范围。父体默认展开，改成单行，保留父体图片预览、勾选及收起。报关页展示所选商品图片和客户信息。已保存的 HS 与品名可搜索、分页和确认使用。原手填、同 HS 历史核对、权限与保存路径保留。详见[入口与数据来源](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 后端工程执行 `./mvnw -Dtest='CustomerControllerTest#customsOptions*+sameHsCustomsHistory*' test`，2 项通过，覆盖去重、同码不同品名、空值、删除及权限，原历史接口测试通过。`./mvnw -DskipTests package` 成功。比较新旧 JAR 的 BOOT-INF/classes，只有 CustomerController、CustomerService、CustomerTypes 及相关记录类有变化，迁移文件一致。旧包及启动脚本已保留。新包 `.local/releases/backend/erp161-customer-customs-20261221/backend.jar`，SHA-256 `a2f62826285bb7a1aea166c2d79d8d292bdaacbcf9040511bca3b90a345a8593`。执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认进程退出及 8080 释放后执行 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。已核对新包进程和 mysql 配置，`/actuator/health` 为 UP，新接口匿名请求返回 401，5173 客户商品页面 HTTP 200。
- 前端执行 `pnpm exec vitest run src/views/CustomerManagementView.test.ts src/components/{CustomerProductGroupTable,CustomerCustomsFields,CustomsFields}.test.ts -t '客户商品|product|SKU|customs|selections|selection|price|order|parent|declaration|applies server|shows errors|历史|HS|lookup|reference|confirmation|移除|展开'`，32 项通过，15 项未匹配。修复新增图片断言误用 get().exists() 后，`pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp161b.json` 和 `pnpm exec eslint src/api/customers.ts src/components/{CustomerProductGroupTable,CustomerProductImage,CustomerCustomsFields,CustomsFields,CustomsOptionPicker,CustomerSkuPicker}.vue src/components/CustomerCustomsFields.test.ts src/views/CustomerManagementView.{vue,test.ts} e2e/{customer-products,customs-history}.smoke.ts --max-warnings=0` 均通过。
- 前端执行 `pnpm exec playwright test -c node_modules/.tmp/erp161.config.cjs -g 'customer products keep|history confirms.*1280px' --timeout 18000`，2 项通过。合成数据验证父体单行、保存位置、切换 SKU 图片及独立草稿、选择已有配对、自动带出计量单位、原有同 HS 核对。根目录执行 `node .local/erp161/customs.cjs refined` 和 `node .local/erp161/long.cjs long2`，核对多页搜索与图片放大。初次长名称测试发现选品和窄屏批量表格横向溢出，修正换行后 390px 视口父体高 36px，列表、选品、录入、报关及 HS 选择器无横向滚动。
- 当前为本地未提交改动。接口按需读取非空报关快照，只返回去重的编码与品名。未使用真实业务数据进行压测或写入。完整前后端门禁及全量回归留待用户要求交接时统一执行，未申请上线。

## ERP-161 客户商品页面与交互（2026-12-21，Codex 本地，初版）

- PJM 分配 ERP-161，沿用 ERP-157 至 ERP-160 的本地独占写入时段及分支 `fix/ERP-157-pdf-tools-quality`，基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。仅调整客户商品前端和测试，未修改接口、权限或默认客户规则。保留同轮已确认的改动，未暂存、提交、交接或上线。
- [客户商品](../../frontend/src/views/CustomerManagementView.vue)整合客户、关键词和状态筛选，支持展开本页、清空勾选和直达标签、报关资料。同客户编辑后保留页码、展开、有效勾选及位置。切换客户清除原选择。新增提示归属差异，选品支持本页全选和跨页勾选，批量录入固定操作区，修复移除行后报关资料定位偏移。窄屏按父体纵向显示明细。详见[交接索引](../04-engineering/PROJECT_HANDOVER.md)。
- 前端定向执行 `pnpm exec vitest run src/views/CustomerManagementView.test.ts src/components/CustomerProductGroupTable.test.ts src/components/CustomerSkuPicker.test.ts -t '客户商品|product|SKU|customs|selections|selection|price|order|parent|declaration|applies server|shows errors'`，24 项通过，14 项未匹配筛选。执行 `pnpm exec eslint src/components/CustomerProductGroupTable.vue src/components/CustomerSkuPicker.{vue,test.ts} src/views/CustomerManagementView.{vue,test.ts} e2e/{customer-products,customs-history}.smoke.ts --max-warnings=0` 和 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp161.json` 通过。
- 前端执行 `pnpm exec playwright test -c node_modules/.tmp/erp161.config.cjs -g 'customer products keep|history confirms.*1280px' --timeout 18000`，2 项通过。初次报关历史用例误拦截 Vite 源码请求而超时，将模拟接口范围改为 `**/api/v1/**` 后复验通过。覆盖编辑返回原位置、勾选和重置、窄屏 12 项选品录入、报关资料只带入指定行。测试配置及测量脚本为本地临时文件。
- 在仓库根目录用合成数据执行 `node .local/erp161/layout.cjs before` 和 `node .local/erp161/layout.cjs final`。1366×800 下列表可视高度由 472px 增至 535px，390×780 下列表内容宽度由 1080px 降至容器宽度 357px，选品和批量录入正文各一处纵向滚动。沿用本地 Vite 热更新，`/customers/products` HTTP 200，确认已提供“展开本页”控件，8080 健康 UP。未重启服务或迁移数据库。`git diff --check`、新增文档链接和新增代码空白检查通过。整轮 `pnpm quality`、`./mvnw clean verify`、完整回归及视口矩阵待用户要求交接时统一执行。

## ERP-160 报关单据明细操作和录入格式（2026-12-21，Codex 本地）

- 经 PJM 分配继续独占本地写槽，保留 ERP-157 至 159，分支 `fix/ERP-157-pdf-tools-quality`，基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。本次仅修改前端界面、交互、测试及文档，未提交、未交接或申请上线。详情见[接手指南](../04-engineering/PROJECT_HANDOVER.md)与[界面规范](../ui/UI_STANDARD.md)。
- 复现 1280×760 下选入 3 条商品后，弹窗外层与正文各有纵向滚动，表格横向溢出 234px。已改为单一 TableViewport 承载正文，初版选品后直接进入明细，同轮按用户反馈改为返回完整单据。品名、SKU、HS 编号合列，窄屏用分项卡片。前端新增录入限制，保留未改动的历史精度及原计算、保存、导出与接口。
- 前端执行 `pnpm exec vitest run src/components/CustomsDocumentEditor.test.ts`，36 项通过。首轮两个显示断言失配，恢复数量文案并将自动箱号断言定位到数值，复验通过。`pnpm exec eslint src/components/CustomsDocumentEditor.vue --fix --max-warnings=0` 处理模板缩进后，`pnpm exec eslint src/components/CustomsDocumentEditor.{vue,test.ts} src/components/CustomsLineNumber.vue e2e/customer-customs-picker.smoke.ts --max-warnings=0` 以及 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp160-tsconfig.json` 通过。浏览器首轮发现拒绝小数点后替换整段输入受阻，已区分连续键入与选中替换。执行 `pnpm exec playwright test -c node_modules/.tmp/erp158.config.cjs -g 'customs SKU picker|three selected SKUs'`，2 项通过，覆盖选品、首次聚焦、数字、合计、切回、固定表头及滚动区。
- 根目录 `node .local/erp160/lines.cjs three 3` 与 `node .local/erp160/lines.cjs many 15` 均通过。使用合成数据，1280×760 明细模式 3 行无需滚动、15 行仅一处纵向滚动。375×740 五个单证及报关单明细各一个纵向滚动区域，无横向溢出。沿用本地 Vite 5173 热更新，报关管理 HTTP 200，8080 健康 UP。未重启后端或迁移数据库。`git diff --check`、新增文档相对链接及未跟踪代码空白检查通过。本轮正式交接时统一执行完整门禁与回归，未做业务验收。
- 同轮交互修订初版（滚动位置已由下项更新），首次选品、从明细模式追加 SKU 均复用“返回单据资料”操作，完整资料置顶并保留商品和输入。手动添加、取消选品、缺编码拦截及业务计算保持。前端执行 `pnpm exec playwright test -c node_modules/.tmp/erp158.config.cjs -g 'SKU selection returns'`，1 项通过，模拟首次选 3 条、追加至 10 条并保留原 FBA 编号、数量与单价。`pnpm exec vitest run src/components/CustomsDocumentEditor.test.ts -t 'same-name parents|adds selected SKU|missing customer SKU|manual entry'`，4 项通过。`pnpm exec eslint src/components/CustomsDocumentEditor.{vue,test.ts} e2e/customer-customs-picker.smoke.ts --max-warnings=0`、`pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp160-tsconfig.json` 和 `git diff --check` 通过。5173 报关管理 HTTP 200，已核对 Vite 实际提供的新选品回调。仅本地生效。
- 同轮定位修订，确认选品后保留完整单据，首次定位商品明细，追加时定位本次首行并为表头留出空间。仅手动点击“返回单据资料”时按原交互回到顶部，校验及手动录入逻辑不变。前端执行 `pnpm exec playwright test -c node_modules/.tmp/erp158.config.cjs -g 'SKU selection returns'`，1 项通过，合成数据覆盖桌面首次选 3 项、明细模式追加至 10 项和窄屏跨页追加第 11 项，核对商品与数量可见、原输入保留。执行 `pnpm exec vitest run src/components/CustomsDocumentEditor.test.ts -t 'same-name parents|adds selected SKU|missing customer SKU|manual entry'`，4 项通过。类型检查发现测试参数可为空，改为非空元组后 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp160-tsconfig.json`、`pnpm exec eslint src/components/CustomsDocumentEditor.vue e2e/customer-customs-picker.smoke.ts --max-warnings=0` 和浏览器用例复验通过。5173 报关管理 HTTP 200，确认 Vite 已提供新回调。完整门禁和回归仍待本轮交接时统一执行。

- 同轮报关校验提示修订。核对保存、编辑器导出、手动导出检查及列表导出共用按项号分组的提示。编辑器支持直接完善对应项。列表仅在商品校验失败且具备读取权限时补查详情，版本不符或加载失败保留项号和问题。未改服务端校验、保存及导出规则。实现见[报关检查提示](../../frontend/src/components/CustomsDocumentChecks.vue)，列表异常和权限覆盖见[列表测试](../../frontend/src/views/CustomsDocumentsView.test.ts)。
- 前端执行 `pnpm exec vitest run src/components/CustomsDocumentEditor.test.ts src/views/CustomsDocumentsView.test.ts -t '分组提示|read-only documents|retains failed drafts'`，首轮关闭按钮选择器未命中，按弹窗内的可访问名称修订并补充权限与导出用例，最终 8 项通过。`pnpm exec eslint src/components/CustomsDocumentChecks.vue src/components/CustomsDocumentEditor.{vue,test.ts} src/ui/customsDocumentFields.ts src/views/CustomsDocumentsView.{vue,test.ts} e2e/customer-customs-picker.smoke.ts --max-warnings=0` 和 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp160-checks.json` 通过。`pnpm exec playwright test -c node_modules/.tmp/erp158.config.cjs -g 'customs validation' --timeout 15000` 1 项通过。根目录 `node .local/erp160/check-reports.cjs` 以合成数据核对列表、桌面编辑和窄屏提示，未写入业务数据。5173 报关管理 HTTP 200，确认 Vite 提供新组件。完整门禁和回归留待本轮交接，尚未提交或上线。

## ERP-158 客户资料、ERP-159 报关 SKU 弹窗（2026-12-21，Codex 本地）

- PJM 授权在同一迭代继续独占写入，沿用 `fix/ERP-157-pdf-tools-quality`，基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。完整保留 ERP-157。新增范围为客户表单与卡片、报关选品及后端客户商品排序、测试及三份文档。未提交、未交回、未申请上线。参见[接手指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。
- 客户信息四区共用草稿，打开先聚焦名称，校验定位到相应分区，错误放在操作栏上方。保留多行备注、微信名片、出口开关、地址与抬头编辑、权限及未保存保护。列表筛选与新增同栏，卡片突出默认地址和备注。报关 SKU 原按内部变体编码排序，改为限定客户的查询在分页前按父体排序，表内按父体显示组头。保留每页条数、搜索、父体筛选、图片预览、跨页勾选和添加校验。
- 后端工程执行 `./mvnw -Dtest='CustomerControllerTest#customsSkuLookup*+customsPicker*' test`，2 项通过，覆盖同名父体、不同客户、过滤、分页与客户编码。`./mvnw -DskipTests package` 成功。比较新旧 JAR 的 BOOT-INF/classes 文件，仅 ProductCustomsService 及其 Stored 内部类不同，迁移资源完全一致，无数据库变更。保留原包和启动脚本，更新本地运行包为 `.local/releases/backend/erp159-customs-parent-20261221/backend.jar`，SHA-256 `0046803f9cba352edffdaac368e41b3f7ef8b26916373a61180c8b58ed1e82b0`。执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认原进程及端口释放后 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。进程为新包和 mysql，8080 健康 UP，匿名商品报关接口 401，5173 客户信息与报关管理均 HTTP 200。
- 前端执行 `pnpm exec vitest run src/views/CustomerManagementView.test.ts src/components/CustomsDocumentEditor.test.ts`，61 项通过。首轮新增的分区校验用例失败，改用 willValidate 与 validity.valid 查找首个错误，定向复验及两文件复测通过。`pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp158-tsconfig.json` 覆盖本次修改和依赖，通过。对两个 Vue 文件修正 4 项属性排版告警后，`pnpm exec eslint src/views/CustomerManagementView.{vue,test.ts} src/components/{CustomerEntryEditor,CustomerInfoCard,CustomsDocumentEditor}.vue src/components/CustomsDocumentEditor.test.ts e2e/customer-customs-picker.smoke.ts --max-warnings=0` 通过。`pnpm exec playwright test -c node_modules/.tmp/erp158.config.cjs` 对 5173 执行新增的两个针对性浏览器用例，均通过。
- 根目录执行 `node .local/erp158/ui.cjs`、`node .local/erp158/edit-ui.cjs`、`node .local/erp158/sku.cjs`，合成接口通过。已验证卡片操作、长名称、地址及抬头独立草稿、父表单单次提交、备注换行和隐藏字段定位。修复窄屏表头空白和选框被缩略图遮挡后，1280×760、375×740、800×400 报关弹窗均只有一个可滚动区域，无横向溢出，跨页勾选、切换父体后搜索并一次添加通过。未写入真实客户和报关单据。改动及新增文档路径检查通过。正式交接时连同 ERP-157 一并执行后端 `./mvnw clean verify`、前端 `pnpm quality` 及完整浏览器回归，业务验收待定。

## ERP-157 PDF 工具默认设置、拆分页及条码质量（2026-12-21，Codex 本地）

- PJM 分配本轮独占写入权，分支 `fix/ERP-157-pdf-tools-quality`，基线 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。保留此前独立的文档归档分支。改动限前端、测试及文档，未提交、未交回，未申请上线。详见[接手指南](../04-engineering/PROJECT_HANDOVER.md)及[界面规范](../ui/UI_STANDARD.md)。
- FBA 和图片转 PDF 默认 0 毫米，FBA 默认完整页面，手动去白边仍可选。拆分改为偶数列，勾选与页码对齐。复核发现编辑器的新增图会通过整页画布降采样，竖图和跨页复制存在变形风险，已改为原图独立嵌入及等比缩放。四项输出均设置按实际尺寸打印的阅读器偏好。保护 XFA、保留空白页及可见区域，拒绝静默降低 16 位 PNG 位深。
- 前端目录执行 `pnpm exec vitest run src/utils/pdfTools.test.ts src/utils/pdfImageInput.test.ts src/utils/labelContentBounds.test.ts src/views/PdfToolsView.test.ts`，4 个文件 40 项通过。首次边距用例因浮点文本比较失败，改按数值精度断言后通过。执行 `pnpm exec eslint $(git diff --name-only --relative -- src/ e2e/) --max-warnings=0` 和 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp157-tsconfig.json` 通过，类型检查临时配置限变更文件及依赖。
- 前端目录执行 `pnpm exec playwright test -c node_modules/.tmp/erp157-pdf.config.cjs -g 'all 15 pages|inserted bar pattern|1280px'`，本地 5173 三个针对性场景全部通过，核对四种下载、不同旋转页的 1200×240 细条纹原始像素，以及 1680、1280、800、360 像素宽下的 8、6、4、2 列和勾选框居中、横竖页对齐。
- 根目录执行 `sh .local/erp157-pdf/runpy .local/erp157-pdf/fixtures.py`、`node .local/erp157-pdf/check.cjs`、`sh .local/erp157-pdf/runpy .local/erp157-pdf/decode.py`。仅使用本地合成数据。Chromium 实际下载拆分、编辑、插图、图片转 PDF 和三种 FBA 设置的文件，含四种旋转及偏移裁剪框。Poppler 按 203 和 300 DPI 渲染，ZXing 在两种分辨率分别解出 46 个预期码值，合计 92 次匹配（Code 128 与二维码）。拆分页像素、编辑未标注区域、普通 JPEG 字节和 PNG 像素对比通过。仅作软件验证，未使用真实业务标签、实体打印机或扫码枪。
- 本地沿用 jiugeng-mvp 的 Vite 热更新，5173 工具页及修改模块 HTTP 200，8080 健康检查返回 UP，无后端重启或数据迁移。`git diff --check` 和新增文档链接路径检查通过。交接前待统一执行 `pnpm quality`、完整 Playwright 回归和多视口验收。大纸张适配到 100×100 毫米会改变物理尺寸，原稿清晰度、打印边界、读码设备和人工标注遮挡仍影响实物识读。

## ERP-156 已发布并核验（2026-12-18，PJM）

- 16项交付文件已原子提交 `d26b41f3ead29d0f356d477a3cecfbc8b02a3bf7`；[PR #62](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/62) 五项保护检查通过并合入，应用 main SHA 为 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。下方未提交/未上线描述仅为历史交接状态。
- [精确候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/50097805571) SHA匹配且 `ok:true、issues:[]`；[Production 50098848117 attempt 1](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/50098848117) completed/success，实际 `Deploy through restricted SSH command` success，非跳过。北京时间00:21:12–00:23:19执行deploy，共2分07秒；完整流水线00:17:20–00:23:22，共6分02秒。
- 发布日志确认数据库备份完成及 Deployment verified；发布后回执 `ok:true、issues:[]`，11项主机检查全部true，118项迁移集合匹配（本轮无迁移）。三个供应商configured，文件和运行时配置匹配；本轮未改预算、来源、凭据或主机工具。
- PJM 独立带no-cache读取 HTTPS ERP域名和 IP:8081 的 `/version.json`，均HTTP200、revision均为上述应用SHA。短信 `accepted`，仅供应商受理，不代表手机送达；未手动重发。83,179,224字节，80块、1次status query、0重试；传输72.735秒，客户端总耗时113.589秒。
- [完整发布记录](../../deliverables/pjm/ERP156_RELEASE_EVIDENCE_2026-12-18.md)。真实订单写入、真实外部图片存储及业务验收未额外执行；复杂装箱表述保留原文。只追加归档文档，不为文档SHA重复部署。本地持久服务、数据与采集隔离未改。

## ERP-156 统一验证及生产发布交接（2026-12-18，Codex）

- 用户明确要求“部署线上”，本节更新下方本地记录的授权及验证状态。分支 `fix/ERP-156-shipment-note-export-dedup`，HEAD、origin/main 及检查时远端 main 均为 `5f9ef5d99e3ccbe2eaef5d9e54b0f4e431563202`。本轮 14 个已跟踪文件修改、2 个未跟踪新文件，全部未提交、未暂存，无其他任务变更。交接时写入权交还 PJM，由 PJM 复核、提交、合并、部署并核验线上版本。本文不代表部署完成或业务验收。
- 首页、两张管理表及国内外 PNG 按发货记录去重，国外装量移到箱数下方并在导出前按需核对。新增 `frontend/src/ui/shipmentImageNotes.ts` 和 `frontend/src/ui/shipmentImageNotes.test.ts` 须一并提交。详见[接手指南](../04-engineering/PROJECT_HANDOVER.md)。仅前端及文档，无后端、迁移、导入契约或依赖变更。
- 在前端目录执行 `pnpm quality` 通过，含 ESLint、199 个文件共 1082 项 Vitest、Vue 类型检查和生产构建。保留既有 PDF 分块体积提示。执行 `pnpm exec playwright test`，本地构建预览 22 项全部通过。
- 在仓库根目录依次执行 `node .local/erp156-release-verify.cjs 1280 800`、`node .local/erp156-release-verify.cjs 800 600`、`node .local/erp156-release-verify.cjs 360 800`。三种视口共 15 组 Chromium 合成场景通过，包括备注及样式、装量冲突、重新核对与关闭重置、长短表格、分箱转入、录入提示、国内外下载与跨日期。相同数据的首页和今日发货管理导出 PNG 在每种视口均逐字节一致。未操作真实业务单据。根目录 `git diff --check`、新增文件空白及文档链接路径检查通过。
- 装量识别按独立短句处理，复杂条件和无法确认的写法保留原文。数值冲突须人工核对，单位不同不默认等价。选择仅影响本次图片。未验证真实外部图片存储，线上部署步骤及目标站点版本由 PJM 核验。

## ERP-156 发货备注与导出信息去重（2026-12-17，Codex 本地）

- PJM 已分配本地独占写槽。基线 `5f9ef5d99e3ccbe2eaef5d9e54b0f4e431563202`，分支 `fix/ERP-156-shipment-note-export-dedup`。用户仅要求修改并部署本地。未提交、未交回、未申请上线。
- 首页及管理页两类发货列表和国内外图片共用整段备注比较，保留富文本、不同的特殊需求与多日日期。国外新增、完整编辑和快编增加装量提示，国外 PNG 将装量移到箱数下方。识别到数值或单位差异时先核对，数字不同时不自动删改原文。复杂或无法识别的说明保持原样。详见[接手指南](../04-engineering/PROJECT_HANDOVER.md)和[界面规范](../ui/UI_STANDARD.md)。只改前端，未改后端、数据库、原单、转单或历史数据。
- 前端目录执行 `pnpm exec vitest run src/ui/shipmentImageNotes.test.ts src/ui/shipmentExport.test.ts -t 'shipment note presentation|labels each pending|exports .* foreign products'`，29 项通过。执行 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts src/views/ShipmentDispatch.test.ts -t 'keeps the remark field|original formatted note|image exports|labels product documents'`，14 项通过。新增用例覆盖重复文本、反义词、空值、换行、富文本、独立装量、不同单位和数值、尾箱、混装、跨日、重新核对与关闭重置。前端目录 `pnpm exec eslint $(git diff --name-only --relative -- src/) src/ui/shipmentImageNotes{,.test}.ts --max-warnings=0` 和 `pnpm exec vue-tsc --noEmit -p node_modules/.tmp/erp156-tsconfig.json` 通过。临时配置仅含本次变更文件、声明和依赖。
- 沿用 jiugeng-mvp 的本地 Vite 热更新，根目录执行 `node .local/erp156-pack-check.cjs 1280`，Chromium 使用合成数据核对首页富文本、管理页、单位及数值提示、取消重开、重新核对、跨日 PNG 实际下载。前端业务写请求 0，已查看样图。5173 返回更新后的导出组件和规则，`curl --noproxy '*' -fsS http://127.0.0.1:8080/actuator/health` 返回 UP。未重启后端。根目录 `git diff --check` 及新增文档链接路径检查通过。
- 本地验证按迭代约定限于上述场景。交接项目前统一执行前端 `pnpm quality`、相关回归及多视口验证。未进行真实单据业务验收。

## ERP-155 统一验证与生产发布交接（2026-12-17，Codex）

- 用户明确要求“部署线上”。本节覆盖下方 ERP-155 各次本地记录中待验证、待授权的状态。分支 `feature/ERP-155-overseas-partial-transfer`，HEAD 与本地 origin/main 均为 `2317038498bdee05719e4c43f89ef4f72502ac26`，36 个已跟踪文件有修改，6 个新文件，全部未提交，未暂存，无其他任务变更。交接后写槽交还 PJM，提交、合并、CI/CD、生产部署及核验由 PJM 负责。此处不代表部署完成或业务验收。
- 交接内容包括客户商品选择器、国外表单精简、按父体排序、国外卡片及备注、按箱部分转入、所有发货单位正整数校验、两张管理表国内外清单 PNG 导出。实施路径见[接手指南](../04-engineering/PROJECT_HANDOVER.md)。6 个新增文件为 `ShipmentQuantity.java`、`ShipmentImageExport.vue`、`ShipmentTransferBoxes.vue`、`shipmentAmounts.ts`、`shipmentTransfer.ts` 和 `shipmentTransfer.test.ts`，需一并纳入提交。无数据库迁移或导入契约变更。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw clean verify`，BUILD SUCCESS，553 项中 552 项通过，0 失败、0 错误，外部存储连通性探测 OssConnectivityTest 按条件跳过 1 项。验证包和本地 mysql 运行包中的 1055 份类及资源逐项比对一致，其中 118 份迁移。健康检查 UP。
- 交接复核发现，按新校验提示在完整编辑中更正历史数量时，原有独立上传图可能被解绑。经 PJM 确认纳入本轮，完整编辑保留原 imageId。前端执行 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts -t 'retains the original upload'`，待发与今日两例修复前均复现，修复后均通过。最终 `pnpm quality` 通过，含 ESLint、198 文件 1056 项 Vitest、类型检查与生产构建，保留分块体积提示。`pnpm exec playwright test` 本地构建预览 22 项全通过。
- 根目录分别执行 `node .local/erp155-release-verify.cjs 1280 800`、`node .local/erp155-release-verify.cjs 800 600`、`node .local/erp155-release-verify.cjs 360 800`，3 种视口共 18 组 Chromium 合成场景通过，覆盖管理页长短表格、表头及分页、首页父体与备注、分箱余额、选择弹窗及整数校验、两管理页各分区 PNG 下载。相同数据的今日管理和首页 PNG 逐字节一致。未操作真实业务单据，未覆盖真实外部存储。根目录 `git diff --check`、新增文件空白及新增文档链接检查通过。
- 业务边界保持不变。转入今日时扣待发余量，实际确认不重复扣减。分批退回只重开本批，之前退回的记录再分箱时，新批次不继承历史商品标、外箱标文件，旧文件仍关联原记录，按新批核对。历史非整数须人工更正，不自动取整。上线前后由 PJM 按流程核对实际部署步骤和目标站点版本。

## ERP-155 待发货及今日发货管理导出图片（2026-12-16，Codex 本地）

- PJM 确认继续本轮独占写槽，分支及基线同下。两张管理表复用本页勾选，国内外分别沿用首页 PNG 版式，支持多条预览、下载、跨日期标识、缺图提示与失败重试。详见[管理页图片导出](../04-engineering/PROJECT_HANDOVER.md)。首页今日发货保留既有入口和文件名。前端改动已由本地 Vite 加载，两个管理路由及共享预览组件 HTTP 200，后端健康 UP，未重启后端、未写真实单据。
- 前端目录执行 `pnpm exec vitest run src/views/{DashboardMaintenanceFormal,ShipmentDispatch}.test.ts src/ui/shipmentExport.test.ts`，3 文件 69 项通过。执行 `pnpm exec playwright test --config ../.local/erp152-pw.cjs`，两项管理页冒烟通过，覆盖从首页进入后滚动、勾选 20 条、缺图提示、PNG 下载、退出预览和批量操作。执行 `pnpm exec vue-tsc --noEmit` 及下节改动文件 ESLint 命令均通过。
- 根目录执行 `node .local/erp155-image-export.cjs 1280` 和 `node .local/erp155-image-export.cjs 360`。首次把首页采购汇总的只读 POST 误判为写操作，补齐模拟响应后两种宽度共 8 次下载均通过，检验清单状态、跨日文件名、国内横排、国外 6 个商品换组、无业务写入和页面报错。`node .local/erp155-compare-export.cjs 1280` 比对相同合成数据，两个分区的今日管理页 PNG 分别与首页逐字节一致。尚未提交、未上线，完整质量门禁和本轮统一回归待用户要求交接时执行。

## ERP-155 发货数量、箱数和装量校验（2026-12-16，Codex 本地）

- PJM 确认同轮追加，分支 `feature/ERP-155-overseas-partial-transfer`，基线 `2317038498bdee05719e4c43f89ef4f72502ac26`。国内外待发、今日发货、首页、快速编辑、批量、分箱和订单安排发货按[发货数量校验](../04-engineering/PROJECT_HANDOVER.md)统一处理。按用户最终确认，所有单位的发货数量、箱数及已填的每箱装量一律为正整数，米、公斤也不例外。历史异常值须手动更正，不清洗数据。订单原单的数量仍允许三位小数，小数余量保留原值，不足 1 个单位的行不可勾选，并提示核对原单。采购运单另有按采购类型及单位校验的规则，两者本轮未改。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest,LabelControllerTest,CustomerOrderControllerTest package`，25 + 12 + 12 共 49 项通过。覆盖小数箱数不截断、错误批次不落库、公斤商品不能推算小数装量、米制订单拒绝小数安排及转单、整数往返和发货结算、历史异常记录不能确认发货或退回且可手动更正。
- 前端目录执行 `pnpm exec vitest run src/views/{DashboardMaintenanceFormal,DashboardMaintenanceView,ShipmentDispatch,DashboardView}.test.ts src/components/{OrderShipmentDialog,FbaShipmentBatchEditor}.test.ts src/ui/shipmentTransfer.test.ts`，统一整数规则后 7 文件 77 项通过。`pnpm exec vue-tsc --noEmit` 及 `{ git diff --name-only --relative; git ls-files --others --exclude-standard; } | grep -E '\.(vue|ts)$' | xargs pnpm exec eslint --max-warnings=0` 均通过。根目录最初执行 `node .local/erp155-integer.cjs 1280` 和 `node .local/erp155-integer.cjs 360`，统一整数规则后执行 `node .local/erp155-whole.cjs 1280 米` 和 `node .local/erp155-whole.cjs 360 公斤`，合成数据复核三个小数输入、错误提示、禁用保存、改正后恢复及装量留空，均通过。未用真实单据试写。
- 本地保留旧包和启动脚本，118 份迁移与上版逐字节相同。沿用下方 tmux 重启命令，从 `erp155-integer-20261216/backend.jar` 切换至 `erp155-whole-20261216/backend.jar`，新包 SHA-256 为 `98348cb3b459810940c7cd02856c6f3982bec2ad95398611d62e4262a6d63b0b`。确认 mysql 进程、健康 UP、匿名待发接口 401，5173 首页、待发与今日管理均 200，新校验模块已加载。尚未提交或上线。用户要求交接时再做 `./mvnw clean verify`、`pnpm quality` 和本轮完整页面回归。

## ERP-155 发货备注展示修复（2026-12-16，Codex 本地）

- 首页国外今日、待发卡片移除两处隐藏条件。各笔备注固定显示，空白和仅有特殊需求的记录显示“备注：—”。[客户商品及发货卡片规范](../ui/UI_STANDARD.md)已更正。国外待发管理的转入确认弹窗补回客户名称、同步展示带格式的备注。与改版前逐项比对，用户此前明确移除的四项物流字段仍不显示。此次仅修复前端展示，未更改排序、转单请求、后端或数据库。
- 前端目录执行 `pnpm exec vitest run src/views/{ShipmentDispatch,DashboardMaintenanceFormal}.test.ts`，修正测试数据后复现 4 项失败，修复后 49 项全部通过。执行 `pnpm exec vue-tsc --noEmit` 及 `pnpm exec eslint src/components/HomeShipmentCard.vue src/views/{DashboardMaintenanceView.vue,DashboardMaintenanceFormal.test.ts,ShipmentDispatch.test.ts} --max-warnings=0` 均通过。
- 根目录执行 `node .local/erp155-family.cjs 1440`、`node .local/erp155-family.cjs 360`、`node .local/erp155-ui.cjs 1280`、`node .local/erp155-ui.cjs 360`，使用合成记录验证两个首页页签逐行备注、特殊需求、富文本、装量、店铺、标签、日期、说明书、勾选、管理表格和单条、批量分箱确认，均通过。本地 Vite 已提供修正后的页面。未操作真实单据，未提交、未发布，统一交接检查仍待用户指示。

## ERP-155 同轮追加国外卡片及父体排序（2026-12-16，Codex 本地）

- PJM 已确认沿用下节分支和独占写槽。首页国外今日、待发均改为整栏分组，多行父体显示名称、变体数和记录数，单条省略组头。初版隐藏空备注的处理已在上方更正。保留富文本、特殊需求、装量、时间提示、分箱、勾选和附件。国外首页和管理页按父体、变体聚拢，不合并同一变体的多笔发货。管理页在分页前全局排序，满页时允许同父体紧接下一页。国内排序和布局保持。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest package`，23 项全部通过。两个首页接口和管理页验证跨批次、同名不同父体、同变体多记录、分页以及国内顺序。另以本地 MySQL 对合成数据执行 `SELECT id FROM (...) t` 追加真实 FAMILY_ORDER 及 `WHERE shipment_type='FBA'`、`LIMIT 2 OFFSET 2`，首页与分页顺序均符合预期。
- 前端目录执行 `pnpm exec vitest run src/views/{DashboardFormalView,ShipmentDispatch,DashboardView}.test.ts src/components/HomeShipmentBoard.test.ts src/utils/homeShipmentGroups.test.ts src/ui/{shipmentExport,shipmentTransfer}.test.ts`，7 文件 46 项全部通过，覆盖展示与导出顺序、独立选中、同父体商品详情复用。执行 `pnpm exec vue-tsc --noEmit` 和下节的改动文件 ESLint 命令均通过。
- 根目录以合成数据分别执行 `node .local/erp155-family.cjs 1440`、`node .local/erp155-family.cjs 1190`、`node .local/erp155-family.cjs 360`。两个页签的分组、长文本、数量与箱数基线、选中、说明书、富文本、分箱预览通过，无横向溢出。复跑 `node .local/erp155-ui.cjs 1280` 验证连续分箱和商品选择，前端 `pnpm exec playwright test --config ../.local/erp152-pw.cjs` 的两项管理页面回归均通过。未用真实发货单做写入测试。
- 保留先前本地包与启动配置，核对全部 118 份迁移内容一致，沿用下节 tmux 命令切换为 `erp155-family-20261216/backend.jar`（SHA-256 `0ce50746a2381788d4da62a8caa605335756bab074e54de4ebe05a7851b99a17`）。新进程启用 mysql，健康 UP。首页和待发管理路由 HTTP 200，已提供父体组件，匿名待发接口 401。改动文档相对链接、未跟踪源码空白与 `git diff --check` 通过。当前修改均为 ERP-155、未暂存、未提交。仅本地，完整交接验证仍待用户指示。

## ERP-155 国外发货表单与按箱转入（2026-12-16，Codex 本地）

- PJM 分配独占本地写槽。分支 `feature/ERP-155-overseas-partial-transfer`，基线 `2317038498bdee05719e4c43f89ef4f72502ac26`。当前未提交，未交付生产。已统一客户商品弹窗的搜索、关闭、重试和分页，国外发货移除目的仓、运输方式、货件或参考编号、收货地址或货代。既有数据保留。首页、管理页及批量按箱转入，确认转入即扣待发，实际发货不重复扣。转回拆出的批次时独立列示。详见[接手指南](../04-engineering/PROJECT_HANDOVER.md)。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest,LabelControllerTest,CustomerOrderControllerTest package`，22 + 12 + 11 项全部通过。覆盖权限、非整数与超量、装量不符、重复提交、旧版本、图片与备注、实际发货、退回和末批转出。另用本地 MySQL 对合成 JSON 执行 `SELECT REGEXP_SUBSTR(...)=...`，店铺转义字符和标签匹配均为 1。
- 前端目录执行 `pnpm exec vitest run src/views/{DashboardMaintenanceFormal,DashboardMaintenanceView,ShipmentDispatch,DashboardView}.test.ts src/components/{CustomerOrderProductPicker,ShipmentCustomerPicker,CustomerOrderEditor,FbaShipmentBatchEditor}.test.ts src/ui/shipmentTransfer.test.ts`，9 文件 80 项通过。执行 `pnpm exec vue-tsc --noEmit` 和 `{ git diff --name-only --relative; git ls-files --others --exclude-standard; } | grep -E '\.(vue|ts)$' | xargs pnpm exec eslint --max-warnings=0`，均通过。
- 根目录执行 `node .local/erp155-ui.cjs 1280` 和 `node .local/erp155-ui.cjs 360`，合成数据检查搜索、关闭、分页切换、移除字段、首页和管理页单条及批量连续转入、超量禁用和余额更新，均通过。前端目录执行 `pnpm exec playwright test --config ../.local/erp152-pw.cjs`，发货管理桌面布局 2 项通过。未用真实业务单测试写入。
- 本地 MySQL 沿用现有数据与配置，保留旧包和启动脚本。新旧包 118 份迁移内容逐字节一致。切换至 `erp155-overseas-20261216/backend.jar`（SHA-256 `eadb22bb38883d3c45758d426f8cfeeaee6b4de60ffa8b3810cdff5357eb4ebe`），执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认退出和端口释放后执行 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。确认 mysql 与新运行包，`GET /actuator/health` 为 UP，待发接口匿名请求 401，5173 首页、待发管理均 200，已提供新组件。
- 本轮保留在本地。用户要求交接时按累计改动执行 `./mvnw clean verify`、`pnpm quality`、完整浏览器回归及视口矩阵。导入契约无改动。本次不提交、不推送、不合并、不发布。

## ERP-150～154 统一验证与生产发布交接（2026-12-16，Codex）

- 用户已明确授权“部署线上”。本节覆盖本轮各任务此前的待验证、待授权状态。交接范围为 ERP-150～152 首页发货、富文本及国内外管理，ERP-153 运单上传和原图，ERP-154 上新及产品监控。实施文件、接口和限制详见以下五节及[项目接手指南](../04-engineering/PROJECT_HANDOVER.md)。分支 `feature/ERP-150-shipment-ui-rich-notes`，HEAD 和本地 origin/main 均为 `4df3755e1169e25301cae887312d195a048216cc`。65 项修改、16 项新增，共 81 项。无无关变更或暂存，全部未提交。Codex 完成本地交接后交还独占写槽，PJM 负责复核、提交、合并、CI/CD、上线和最终版本核验。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw clean verify`，BUILD SUCCESS。548 项中 547 通过，0 失败、0 错误，1 项外部 OssConnectivityTest 因 ERP_OSS_PROBE 未启用而条件跳过。本地运行包与全量验证包 BOOT-INF/classes 下 1052 项内容相同，包含 118 份迁移。生产基线需同时考虑 V117 两个可空备注格式列和 V118 四项索引，按既有流程备份并留意大表建索引耗时。
- 前端目录执行 `pnpm quality`，ESLint、197 个文件 1019 项 Vitest、类型检查、生产构建通过。构建有分块体积提示。执行 `pnpm exec playwright test`，本地构建预览下 22 项全部通过。导入契约无改动。
- 根目录执行 `node .local/erp154-release-waybill.cjs`，并分别执行 `node .local/erp154-release-shipment.cjs W H`、`node .local/erp154-release-pages.cjs W H`、`node .local/erp154-release-monitor.cjs W H`，宽高参数为 1280 800、800 600、360 800。Chromium 合成接口覆盖首页富文本与数量箱数、两管理页国内国外分区、单行和 20 行表头滚动与分页底部、批量与快速编辑弹窗、原图失败重试及上传、监控搜索与详情。初次重复进页仍在国外分区，确认源于页面按设计保留选择，脚本显式选择分区后全通过。浏览器检查未写真实业务记录或发起实际采集。未覆盖真实 OSS、Safari 和生产环境耗时。
- 根目录 `git diff --check`、新增文件空白检查、改动文档相对链接检查均通过。PJM 需纳入全部 16 个新增文件，特别是 V117、V118、WaybillOrientation.java 和前端新组件及测试。发布前确认基线，发布后由 PJM 检查实际部署步骤及目标站点版本。此处仅记录本地验证和发布授权，生产结果、业务验收均未核实。

## ERP-154 上新监控与产品监控性能整改（2026-12-16，本地已更新）

- PJM 确认继续独占 `feature/ERP-150-shipment-ui-rich-notes`，HEAD 与 origin/main 为 `4df3755e1169e25301cae887312d195a048216cc`。保留 ERP-150～153 的 62 项变更，累计 81 项，未暂存、提交、推送或交接上线。
- 上新监控首屏移除全量上架事件与重复新品轮询。新增北京时间今日汇总、按店铺读取历史、合并最近运行记录与基线计数查询，输入停顿 180ms 筛选。两页共用 Map 状态索引、按目标分批及按任务和状态增量查询，前台活动任务每 5 秒刷新，空闲降低到 30 秒，后台暂停，返回补查。产品列表按页装载完整数据，详情不重复加载历史。保留原采集、历史及人工新品判定规则。
- 后端执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q '-Dtest=WatchControllerTest,WatchNoveltyTest,CollectionServiceTest,MonitoringControllerTest' package`，9 + 2 + 18 + 12 项通过，0 失败、错误或跳过。前端执行 `pnpm exec vitest run src/composables/useCollectionStatus.test.ts src/views/{WatchStoresActions,WatchStoresView,ProductMonitoringView,ProductMonitoringProgress}.test.ts src/components/{WatchStoreDetail,WatchNovelty,ProductMonitorDetail}.test.ts`，8 文件 49 项通过。执行 `pnpm exec eslint src/api/monitoring.ts src/composables/useCollectionStatus{,.test}.ts src/views/{WatchStoresView.vue,WatchStoresActions.test.ts,ProductMonitoringView.vue,ProductMonitoringProgress.test.ts} src/components/WatchStoreDetail{.vue,.test.ts} --max-warnings=0` 和 `pnpm exec vue-tsc --noEmit`，均通过。
- 本地 MySQL 从 V117 升级前，以 `mysqldump --single-transaction --quick --no-tablespaces --routines --events --triggers --hex-blob --set-gtid-purged=OFF` 备份并通过 `gzip -t`、结束标志和表定义检查，保留旧包、启动脚本和运行配置。117 份旧迁移逐字节一致，仅增加 V118。更新本地启动包为 `erp154-monitoring-20261216/backend.jar`，执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认退出、端口释放后执行 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。确认 mysql、健康 UP、Flyway 118 成功、4 项索引存在。店铺、当天汇总、状态、产品分页和历史变化五项本地 MySQL EXPLAIN 通过。5173 两路由 HTTP 200，匿名访问汇总、限定状态、产品列表均 401。
- 根目录执行 `node .local/erp154-ui.cjs`，Chromium 1440×960 拦截所有业务接口，仅使用模拟内容。33 店、单店 4765 条上架及对应商品，首屏店铺和汇总各 1 次，未拉全量事件。连续输入 13 字符无 ≥50ms 长任务。打开新品详情读取 1 家店的历史，仅查 20 条新品状态。产品搜索前后状态范围由 20 条缩至 1 条。执行 `NODE_ENV=production node .local/erp154-status.cjs`，强制两实例各回放 4765 条未变化的成功状态，7 轮中位 8.07ms，0 次业务刷新。模拟结果不代表生产响应时间。
- 未触发真实采集或生产发布。单店详情仍加载单店完整历史，复杂标题、标签和监控人筛选仍需扫描候选投影。待用户要求交接时统一完成本轮前后端全量门禁、受影响回归和多视口检查。

## ERP-153 采购运单图片上传与高清预览（2026-12-16，本地已更新）

- PJM 确认追加 ERP-153，本轮继续使用 Codex 独占写槽及 `feature/ERP-150-shipment-ui-rich-notes`，HEAD 与 origin/main 同为 `4df3755e1169e25301cae887312d195a048216cc`。保留 ERP-150～152 已有 37 项，累计 62 路径，无无关改动或暂存，未提交、推送、合并、交接或发布。
- 采购运单 JPG 完整解码校验、按 EXIF 方向归一、原分辨率以 JPEG 质量 0.95 重新编码并去除元数据。属于有损重编码。PNG、WebP 仍走 PNG。新运单的 320px PNG 缩略图由资产和变体共用，上传回执区分两种媒体类型，敏感图保留权限和 no-store。历史带入复用已校验的内容并分配独立键，不重写原资产。前端上传百分比、处理状态和草稿本地预览，采购列表、管理运单、收货与首页共用带重试、缩放拖动、旋转、窗口内全屏的查看器。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q '-Dtest=LocalCatalogImageStoreTest,ImageDeliveryTest,PurchaseControllerTest#waybillOnlyLogisticsPersistsAndIsProtected' package`，7 + 12 + 1 项通过，无失败、错误、跳过。日志 `/tmp/erp153-backend.log`。在本地以 Surefire 的 java.class.path 为 cp，执行 `javac -proc:none -cp "$cp" -d .local/erp153-bench .local/erp153-bench/WaybillBench.java` 和 `java -Djava.awt.headless=true -cp ".local/erp153-bench:$cp" com.jiugeng.erp.catalogmedia.WaybillBench`，同一 2400×3200 合成 JPG 2.764 MiB，旧路径含二次小图 418/386/390 ms、原图 9.140 MiB，新路径 99/92/101 ms、原图 3.788 MiB。只测图片处理及本地文件写入，不含数据库、浏览器传输或 OSS。
- 前端执行 `pnpm exec vitest run src/api/catalog.test.ts src/utils/{catalogImageCache,imageUpload}.test.ts src/components/{WaybillViewer,AuthenticatedCatalogImage,ImagePreviewDialog,PurchaseShipmentsDialog,PurchaseReceiveFlow,PurchaseLogisticsDialog,DashboardPurchaseReceipts}.test.ts`，初次 48 通过、2 项新查看器测试因 jsdom 未实现 showModal 失败。补模拟并改用原生 WheelEvent 触发后，`pnpm exec vitest run src/components/WaybillViewer.test.ts` 2 项通过。上传控件 key 调整后复测 `pnpm exec vitest run src/components/{PurchaseShipmentsDialog,PurchaseLogisticsDialog}.test.ts` 11 项通过。累计 10 文件 50 个不同用例通过。修复模板格式和 key 类型后 `pnpm exec vue-tsc --noEmit`、`pnpm exec eslint src/api/catalog{,.test}.ts src/components/{AuthenticatedCatalogImage,ImagePreviewDialog,PurchaseItemImage,PurchaseShipmentsDialog,PurchaseLogisticsDialog,PurchaseReceiveFlow,DashboardPurchaseReceipts,WaybillViewer}.vue src/ui/useWaybillUpload.ts src/views/PurchasesView.vue src/utils/catalogImageCache.ts src/components/{WaybillViewer,PurchaseShipmentsDialog,DashboardPurchaseReceipts}.test.ts --max-warnings=0` 及最终受改文件复查均退出 0。
- 根目录执行 `node .local/erp153-ui.cjs`，Chromium 1440×960 和 390×844 使用模拟运单与独立临时回环上传接收器，未写真实业务数据。原图先模拟 503，重试后 2400×3200，桌面默认显示 585×780。原始尺寸、滚轮、拖动、旋转、全屏、Esc 返回焦点、上传处理与成功状态、单份缩略图、草稿预览不回传下载、会话变化关闭均通过。窄屏弹窗和底栏无溢出。共一次模拟上传、两次原图请求（含预期失败），无额外请求或脚本异常。临时接收器已停止。
- ERP-152 和 ERP-153 包内 117 份迁移资源逐字节相同。保留原包与启动脚本，沿用 mysql 配置，仅修改启动包路径。执行 `tmux send-keys -t jiugeng-mvp:backend C-c`，确认窗格退出、8080 释放后 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'`。运行包 `.local/releases/backend/erp153-waybill-20261216/backend.jar`，SHA256 `1db9a9e1cbc46b506bb02923f74a13296396c60db5fe4a49b044c3f13f38f9aa`。确认进程和 mysql，`curl --noproxy '*' -fsS http://127.0.0.1:8080/actuator/health` 为 UP，匿名取模拟原图 401，5173 的 /purchases/orders 为 200，Vite 查看器含“原始尺寸”。`git diff --check` 及新增文档引用检查通过。
- 待用户要求交接时执行累计 `pnpm quality`、`./mvnw clean verify`、完整浏览器及权限回归。未做线上或真实业务验证，未测线上上传总耗时，未批量改写历史图片。

## ERP-152 发货管理第三阶段与整体 UI（2026-12-16，本地已更新）

- PJM 追加本地任务 ERP-152，沿用 ERP-150/151 独占写槽、分支 `feature/ERP-150-shipment-ui-rich-notes` 和基线 `4df3755e1169e25301cae887312d195a048216cc`。累计 37 个路径，未暂存、提交、推送或交接发布。
- 两个非首页发货管理页按本页同一类型勾选、分单位汇总数量并合计箱数。待发货批量转入今日，今日或往日未发批量确认，逐行校验和反馈，仅重试未完成项。快速编辑数量、箱数、富文本备注，保留原关联、日期时间、版本、图片及物流快照。补充离开保护、滚动位置恢复、目标记录详情和操作历史检索。国内补充系统及客户订单号检索，国外有逐行物流的记录不再误命中旧批次仓库。未实施第四阶段。
- 复现从首页进入管理页后采购弹窗全局样式把表格变成 grid。独立命名管理表和备注样式，复测表头、合并日期、数量箱数及操作列对齐。调整两页工具栏、客户和物流分列、文件区、最晚发货日期和逾期提示。未改首页和采购业务。
- 后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest,CustomerOrderControllerTest package`，21 + 11 项通过，0 失败、错误或跳过。前端目录执行 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts src/views/DashboardMaintenanceView.test.ts src/components/FbaShipmentBatchEditor.test.ts src/views/ShipmentDispatch.test.ts src/components/CartonLabelExport.test.ts src/components/OrderShipmentDialog.test.ts`，6 文件 60 项通过。
- 前端执行 `pnpm exec vue-tsc --noEmit`、`pnpm exec eslint e2e/shipment-management.smoke.ts src/views/DashboardMaintenanceView.vue src/views/DashboardMaintenanceFormal.test.ts src/components/{CartonLabelExport,ShipmentQuickEdit,ShipmentRecordDialog,ShipmentBatchDialog,OrderShipmentDialog,FbaShipmentBatchEditor}.vue --max-warnings=0` 均退出 0。执行 `pnpm exec playwright test --config ../.local/erp152-pw.cjs`，使用 5173 开发服务，仅运行新增的发货管理冒烟文件，两项通过。仓库根执行 `node .local/erp152-ui.cjs` 和 `node .local/erp152-guard.cjs`，Chromium 合成接口验证 1440px 和 390px 布局、跨区清选、分单位汇总、详情与快编、订单来源跳转、导航保护及 20 行列表保存前后滚动位置同为 700px。未写真实业务数据。
- 后端 ERP-151 与 ERP-152 包中 117 个迁移文件逐字节相同，留存上版包和启动脚本。只重启 jiugeng-mvp 后端，确认运行 erp152-shipment-20261216、mysql、8080 健康 UP、5173 两个管理路由 HTTP 200 及 Vite 新页面标识。根目录 `git diff --check` 通过。
- 仍待迭代交接统一执行后端 `./mvnw clean verify`、前端 `pnpm quality`、完整视口及权限回归。批量每行独立提交，成功项不因其余项失败而撤销。重试信息仅在当前页面内存，刷新后须核对实际记录。尚未在真实业务数据上验收。

## ERP-151 发货管理第一、第二阶段（2026-12-16，已更新本地）

- PJM 将 ERP-151 并入 ERP-150，Codex 继续独占写槽。分支 `feature/ERP-150-shipment-ui-rich-notes`，基线 `4df3755e1169e25301cae887312d195a048216cc`。累计 28 个路径，未提交、未推送，未交接生产发布。
- 两张非首页管理表按国内、国外分区，各自保留筛选和分页，订单来源锁定国内。待发货默认待处理，今日发货按北京时间分今日待发、往日未发，已发货及归档独立查阅。国内显示客户和来源订单，国外单列物流，显示标签及装量。修正单位快照、失败后旧数据可操作、最后一页空白、资料请求阻塞、批量失败后不可修改与双向转单重试。外箱标禁止跨类型混导。ERP-151 未调整首页布局及历史数据。
- 后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest,LabelControllerTest package`，21 + 12 项通过并生成运行包。另执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=CustomerOrderControllerTest test`，11 项通过。共 44 项，0 失败、错误或跳过。
- 前端目录执行 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts src/views/ShipmentDispatch.test.ts src/components/FbaShipmentBatchEditor.test.ts`，3 文件 41 项通过。执行 `pnpm exec vue-tsc --noEmit` 和 `pnpm exec eslint src/views/DashboardMaintenanceView.vue src/views/DashboardMaintenanceFormal.test.ts src/ui/shipmentRetry.ts src/api/dashboard.ts src/components/FbaShipmentBatchEditor.vue --max-warnings=0` 均退出 0。
- 根目录执行 `node .local/erp151-ui.cjs`，Chromium 合成接口检查两页四种列表、数量箱数纵坐标、跨区清选、更多菜单、订单来源跳转，1440px 操作可见，390px 无整页横向溢出，0 脚本错误、0 业务写入请求。执行 `git diff --check` 通过。
- 本地 MySQL 服务沿用 V117。新旧后端包 117 个 SQL / Java 迁移文件逐字节一致，留存原包和启动脚本。只重启 jiugeng-mvp 后端，确认新包 erp151-shipment-20261216、mysql 配置及 8080 健康 UP。5173 两条管理路由 HTTP 200，已确认 Vite 提供本次页面逻辑。
- 迭代交接时合并执行后端 `./mvnw clean verify`、前端 `pnpm quality`、权限与业务回归、完整视口矩阵。未进行真实业务写入验收。未知结果的批量新增和转单重试保留在当前页面内存，刷新后应先核对列表。

## ERP-150 发货数量对齐、管理页与富文本备注（2026-12-15，本地已部署）

- PJM 分配 ERP-150，Codex 独占本地写槽。分支 `feature/ERP-150-shipment-ui-rich-notes`，基线 `4df3755e1169e25301cae887312d195a048216cc`。本轮未提交、未推送、未交接发布，未获生产部署授权。
- 首页今日和待发货国内行统一数量、箱数列位置。两个管理页整合工具栏、筛选重置、图片与客户商品、数量与箱数、发货信息、附件、状态及操作，保留日期合并、原有业务动作和订单来源。发货管理新增和编辑支持选区加粗、标红、清除格式、换行及预览，首页国内/国外与确认界面安全展示。V117 在两张发货表增加可空格式字段。备注仍为原文，原 500 字段长度、检索、导出图片和统计纯文本保持。未改订单来源的原始录入，按订单创建后可在发货管理中编辑格式。
- 后端工程执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest package` 退出 0，当前 DashboardControllerTest 20 项通过，0 失败、错误或跳过。覆盖非法标记、长度、代理对、清空格式、FBA 旧客户端、转入和转回等。日志 `/tmp/erp150-backend.log`。
- 前端执行 `pnpm exec vitest run src/components/ShipmentRemark.test.ts src/components/FbaShipmentBatchEditor.test.ts src/views/DashboardMaintenanceFormal.test.ts src/components/HomeShipmentBoard.test.ts src/views/ShipmentDispatch.test.ts`，5 文件 41 项通过。`pnpm exec vue-tsc --noEmit` 与 `pnpm exec eslint src/components/ShipmentRemark{,Editor}.vue src/components/ShipmentRemark.test.ts src/ui/shipmentRemark.ts src/views/Dashboard{,Maintenance}View.vue src/views/DashboardMaintenanceFormal.test.ts src/components/{FbaShipmentBatchEditor,HomeShipmentCard}.vue src/components/FbaShipmentBatchEditor.test.ts src/api/dashboard.ts --max-warnings=0` 均退出 0。
- 仓库根执行 `node .local/erp150-ui.cjs`，Chromium 1440×960 合成接口验证两个页签 20/20、40/1、50/50 的数量和箱数标题、数字左边界分别为 537.5、630.5px。两个管理页桌面列表宽度 1407px，表内无横向溢出，编辑格式可预览和清除。初测发现整段替换继承首字格式、返回首页对比不足、窄屏筛选操作被遮挡，修正后复验通过。390×844 今日管理页无整页横向溢出，宽表内部横滚。0 页面异常，0 业务写入。截图与脚本在忽略目录 `.local/erp150-*`。
- 本地原 MySQL 为 V116。先在 `.local/backups/erp150-before-v117/` 保留旧 jar、启动脚本、运行配置，容器内读取凭证并执行 `mysqldump --single-transaction --quick --no-tablespaces --routines --triggers --set-gtid-purged=OFF`，gzip 完整性和结束标记通过，备份 SHA256 `d0d8b8a5c106c63a00ff0b30d0a1c73c59b87f020a15c73a42d9a58fac34016e`。103 个既有 SQL 迁移内容一致，仅新增 V117。新包 `.local/releases/backend/erp150-shipment-20261215/backend.jar`，SHA256 `2e38177793f2b4c564ac714dbde86e4a38199707180766c26958e04e0a53c8f7`。
- 保留本地 mysql、数据及采集隔离，仅替换启动包。使用 `tmux send-keys -t jiugeng-mvp:backend C-c` 后旧进程已释放端口，首次 respawn 时窗格尚未退出，确认 pane_dead=1 后执行 `tmux respawn-pane -t jiugeng-mvp:backend -c "$PWD" 'exec .local/runtime/run-backend.sh'` 成功。只读查询 `select version, success from flyway_schema_history order by installed_rank desc limit 1` 为 117 / 1。8080 实际运行新包，`curl --noproxy '*' -fsS http://127.0.0.1:8080/actuator/health` 为 UP。5173 既有 Vite 提供当前源码，/home、/dashboard-maintenance/today-shipments、/dashboard-maintenance/pending-shipments 均 HTTP 200。
- `git diff --check` 及新增引用路径检查通过。待用户正式交接时执行累计 `pnpm quality`、`./mvnw clean verify`、全视口与受影响业务回归，重点覆盖长数字、多文件、权限、订单来源、备注保存/转单/导出。未做真实业务写入验收。

## ERP-141～149 发布完成（2026-12-15，PJM 最终回执）

本节为当前状态，覆盖下方交接时“未提交／待上线”的历史描述。

- 累计提交 `243a2e40f419fb57d9498d249a506d77f21c9c1c`，受保护 [PR #58](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/58) 已合并；线上应用 SHA：`b68aeb5aab04179c7dcafbc4e0727d25bef1475b`。
- [Production 49544331081 attempt 1](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/49544331081/attempts/1) 失败：12:52:47 UTC Maven Wrapper 下载 Maven 3.9.16 ZIP 失败，Maven 测试未开始，release skipped；不是应用测试、部署锁或迁移失败。源地址随后 GET200（9,395,475字节），quiet wget 日志不足以确认当时底层网络原因。
- 不修改业务代码、不绕过门禁，完整重跑全部 jobs，避免跨 attempt 混用组件。[attempt 2](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/49544331081/attempts/2) success；13:51:14–13:57:21 UTC，总6分07秒。实际 Deploy through restricted SSH command 为 success（非 skipped），13:55:02–13:57:18 UTC／北京时间21:55:02–21:57:18，耗时2分16秒。
- `release-checks-49544331081-2` 的 result.json：postdeploy `ok:true、issues:[]`，主机 revision 匹配，全部主机检查 true，含 backup_sql、backup_files、health、migrations；实际迁移清单包含 `V116__fba_shipment_batches.sql`，与目标集合匹配。这是远端部署后检查回执，不冒称另行人工 SQL 审计。
- 独立 no-cache 查询 HTTPS `erp.jiugengerp.cn/version.json` 与 IP `101.201.105.14:8081/version.json` 均 HTTP200、revision 等于上述完整应用 SHA；回执两个公网检查亦通过。
- 上传80块、状态查询1次、传输重试0；transfer 84.926秒、客户端 elapsed 124.326秒，activationAttempted/activationAcknowledged 均 true。短信 accepted 仅为供应商受理，未确认手机送达，不重复发送。
- 现有配置、本地持久服务与数据未改；不额外付费采集、不批量回填历史。保留正式交接的外部OSS专用探针、Safari/Windows实机、物理打印及生产真实业务写入验收边界。
- 本次后续仅文档归档，不为文档 main SHA 重复部署。原始发布回执已核读，脱敏本地副本位于 `.local/qa/erp141149/release-checks-49544331081-2/`。

## ERP-141～149 统一验证通过与发布交接（2026-12-15，Codex → PJM）

- 用户已明确授权统一测试通过后交给PJM发布线上。本节覆盖下方各任务“完整门禁待交接”的历史状态；分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，75项累计变更全部未提交/未暂存，70项应用/测试/迁移文件，无无关修改。正式交接消息发出后Codex释放独占写槽，PJM接管提交、受保护合并、生产发布和最终回执；Codex不跟踪线上发布。
- `frontend: pnpm quality`退出0，195文件993项测试、lint、类型和生产构建通过；后端 `./mvnw clean verify`最终20:13:45 BUILD SUCCESS，539项中538通过/1既有OSS条件跳过，0失败/错误；`frontend: pnpm exec playwright test`生产构建20项通过。定制模块矩阵15组最终通过，发货页面三尺寸3组通过，含200条完整显示、互斥选择、灰底、长备注、固定表头和国外录入；全API合成截获，无真实业务写入。实际PNG/PDF及预览适配的既有定向证据复用，最终源文件未再变。
- 发现并修复 `DevelopmentExports` 后台回滚异常：缺文件/项目删除后，原FAILED更新随事务回滚导致QUEUED堵塞；现在生成回滚后另事务条件落FAILED，下一任务继续。新增2项真实事务/后台回归，先复现再修复；`./mvnw -Dtest=DevelopmentExportsTest,VisualDevelopmentTest test`11项通过并最终重跑后端全门禁。`VisualDevelopmentTest`独立H2数据库避免后台测试上下文互抢。最终日志无该后台异常。
- 本地最终包 `.local/releases/backend/erp141149-verified-20261215/backend.jar`，SHA256 `98d72490cdac108adf6a5c1c79e84f56726740021e24a9fc1c68a94d983e5d61`。与此前本地包116份迁移资源名称/字节相同，无新增本地迁移；旧包/启动脚本备份、MySQL数据/配置/文件保留。原tmux backend重启，20:21:27直连健康UP、5173首页HTTP200，实际进程新包/mysql，前端当前源码生效。
- 相对生产基线存在V116新增FBA关联和类型字段，PJM发布需按原流程备份并核对迁移；既有OSS探针未配置而跳过、PDF大分块提示保留，非失败。import-contract未改不跑独立门禁，Safari/Windows实机及实物打印未覆盖。`git diff --check`、状态/最终差异/文档引用与应用指纹检查通过；无未解决的本轮验证失败。
- [完整交接与逐文件清单](../../deliverables/pjm/ERP141_149_RELEASE_HANDOFF_2026-12-15.md)；持久本地证据 `.local/qa/erp141149/`，清单SHA256 `a920ad8e0419770b53a96ac8384f94d35cdbcf74297ebd6edccf3890fcef94ca`。已实现/本地测试通过；提交、合并、上线和业务验收不在本节冒认。

## ERP-145 发货列表留白与国内备注布局（2026-12-15，本地生效）

- 用户要求最后一行与空白区明确区分，并将国内备注移入商品和数量间的空白。沿用Codex独占写槽、分支 `fix/ERP-141-development-ui`、HEAD `d0c4ca3d873996d517ad1fe985acbe1476085356`；累计71项未提交，无暂存或无关修改。本次仅修改HomeShipmentBoard、HomeShipmentCard及三份文档。
- `HomeShipmentBoard.vue` 两栏空白改浅灰 `#f3f5f8`，看板最小高度覆盖可用列表区，少量/空数据也显示真实空白；国外卡间/不足一行处同底色。`HomeShipmentCard.vue` 保留国内末行底边，桌面国内新增中间备注列，与商品资料和右侧数量并排，备注/特殊需求完整换行；1100px及以下转回下方排列，沿用更窄屏原布局。今日/待发货共用规则，32px日期区、吸顶、勾选和车辆按钮保留。
- 根目录 `node .local/erp145-remark-space-ui.cjs` 退出0（`/tmp/erp145-remark-space-browser.log`）：全API合成截获，1440×960两页签备注在品名与数量之间，空白浅灰/行白色且末行1px边界，相同记录行高及备注位置一致；1024/390两页签长备注无截断/横向溢出，车辆入口仍可见；桌面滚动标题吸顶，单条国内+国外空栏时看板填满748px可用列表。0页面异常/业务写入。`.local/erp145-remark-today-desktop.png`、`.local/erp145-remark-pending-390.png`已目视检查。
- 前端目录 `pnpm exec eslint src/components/HomeShipmentBoard.vue src/components/HomeShipmentCard.vue --max-warnings=0` 退出0（`/tmp/erp145-remark-space-lint.log`）；`git diff --check`及引用路径检查通过。PJM确认本地完成及71项未提交，Codex继续独占写槽。Vite5173本地生效，无后端/数据库/运行配置改动或重启；完整门禁和累计回归仍待正式交接，未提交、推送、合并或生产发布。

## ERP-145 国内今日 / 待发货行对齐（2026-12-15，本地生效）

- 用户反馈首页两处国内列表不一致。沿用Codex独占写槽、分支 `fix/ERP-141-development-ui`、HEAD `d0c4ca3d873996d517ad1fe985acbe1476085356`；累计71项未提交，无暂存或无关修改。上次ERP-149仅改变预览弹窗，国内列表仍共用HomeShipmentCard；本次定位到日期区今日16px、待发货被转入按钮撑至32px，导致同内容行高130/146px、图片与附件纵向偏移。
- `HomeShipmentCard.vue` 仅给国内日期区增加共享 `--ui-control-height` 最小高度32px，使今日与待发货对齐；保持长内容自然换行、今日勾选、待发货车辆按钮及权限/确认流程，国外卡片与导出不改。
- 根目录 `node .local/erp145-domestic-compare.cjs` 复现（`/tmp/erp145-domestic-before.log`）；修正后 `node .local/erp145-domestic-alignment-ui.cjs` 退出0（`/tmp/erp145-domestic-after.log`）：1440×960相同国内内容含有/无说明书两例，六个区域相对位置与整体尺寸在两个页签完全一致；390×844两页签无页面/卡片横向溢出，勾选及转入弹窗取消有效。全API合成截获，0页面异常/业务写入；两张 `.local/erp145-domestic-*-after.png` 已目视检查。前端目录 `pnpm exec eslint src/components/HomeShipmentCard.vue --max-warnings=0` 退出0（`/tmp/erp145-domestic-lint.log`）。
- `git diff --check`及引用路径检查通过；PJM确认本地完成、71项未提交与Codex继续独占写槽。Vite5173本地生效，无后端/数据库/服务重启；完整质量门禁及累计回归仍待正式交接，未提交、推送、合并或生产发布。

## ERP-149 单商品导出预览适配（2026-12-15，本地生效）

- 用户反馈单个国外商品导出竖图超出弹窗。沿用ERP-149独占写槽、分支 `fix/ERP-141-development-ui` 与HEAD `d0c4ca3d873996d517ad1fe985acbe1476085356`；本次仅修改 `DashboardView.vue` 预览容器、`styles/main.css` 对应样式及三份说明文档，累计71项未提交，无暂存/无关修改。
- 预览弹窗按视口限制宽高，标题/下载/关闭和缺图提示独立占位，图片区按剩余空间等比contain完整显示。移除按宽度强制放大竖图的旧规则；仅改变预览，PNG生成、原图尺寸和下载内容不变。
- 根目录 `node .local/erp149-export-preview-ui.cjs` 退出0（`/tmp/erp149-preview-browser.log`）：全API合成截获，1440×960验证国外1件/11件、国内1件，390×844验证国外1件；弹窗、图片及按钮均在视口内且无内部溢出，下载单商品PNG仍642×834，其他原图2322×2438/1600×400。0页面异常/业务写入；截图 `.local/erp149-preview-single-desktop.png`、`.local/erp149-preview-single-mobile.png` 已目视检查。此为问题定向验证，非完整视口矩阵。
- 前端目录 `pnpm exec eslint src/views/DashboardView.vue --max-warnings=0` 退出0（`/tmp/erp149-preview-lint.log`），`git diff --check`及引用路径检查通过。PJM已确认本地完成及71项未提交，Codex继续独占写槽。Vite5173源码本地生效，无后端/数据库/运行配置修改或服务重启；完整门禁与累计回归仍待正式交接，未提交、推送、合并或生产发布。

## ERP-148 / ERP-149 运单图片预览、国外导出与分区勾选（2026-12-15，本地生效）

- PJM确认ERP-148首页采购运单预览、ERP-149国外图片导出及互斥选择，括号文案归ERP-145同轮修正；继续Codex独占写槽。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，累计70项未提交、无暂存/无关修改；非正式交接或发布。
- ERP-148：`DashboardPurchaseReceipts.vue` 图片运单显示可点击文字，复用 `PurchaseItemImage.vue` 新可选label入口、ImagePreviewDialog与AuthenticatedCatalogImage原图鉴权/错误重试/关闭释放流程；进入弹窗才读取图片，不调用运单轨迹查询。`purchaseWaybills` 兼容只有历史waybillImageId而无单号的记录，真实运单优先。已有商品缩略图入口和单号物流详情保持。
- ERP-149：`HomeShipmentBoard.vue` 国内/国外吸顶标题各自带全选/半选，仅今日发货显示并排除未绑定记录；`DashboardView.vue` 勾选另一类自动清除原类，底部标明已选国内/国外数量，原总全选移除，导出图片/外箱标及一键发货共用该互斥选择。`shipmentExport.ts` 首先拒绝混选；国内沿用原1600px清单，国外分支按黄底字段列、白底商品列、黑网格、红色数量/箱数/标签/备注绘制，每组最多5件，超出续组，最后不足5件不伪造空商品。图片完整contain，名称样式/长标签/备注换行，备注含真实每箱装量及特殊需求；浏览器超大画布限制显式提示分批而非截断。国外文件名独立前缀，标题用今日发货及实际业务日期。HomeShipmentCard国外装量改为全角括号。
- 前端目录首次 `pnpm exec vitest run src/components/DashboardPurchaseReceipts.test.ts src/components/HomeShipmentBoard.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.test.ts` 28通过/1失败（`/tmp/erp148149-tests.log`），旧“混合两类一键发货”用例与新互斥规则冲突；将部分成功重试用例改为同类两项，保留原幂等键/只重试剩余项检查，并补互斥个选/全选测试。补充国外1/5/6/11件绘图及混选拒绝后，`pnpm exec vitest run src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.test.ts` 25项通过（`/tmp/erp149-tests-final.log`），复用未受修改影响采购7项/双栏2项，共34项通过。
- `pnpm exec vue-tsc --noEmit`退出0（`/tmp/erp148149-types.log`）；最终 `pnpm exec eslint src/components/PurchaseItemImage.vue src/components/DashboardPurchaseReceipts.vue src/components/DashboardPurchaseReceipts.test.ts src/components/HomeShipmentBoard.vue src/components/HomeShipmentCard.vue src/views/DashboardView.vue src/views/ShipmentDispatch.test.ts src/api/purchaseManagement.ts src/ui/shipmentExport.ts src/ui/shipmentExport.test.ts --max-warnings=0`退出0（`/tmp/erp148149-lint-final.log`）。
- 根目录 `node .local/erp148149-ui.cjs`通过（`/tmp/erp148149-browser.log`）：全业务API合成截获，1440×960检查6项国内/11项国外互斥全选、个选切换、标题全选及待发货隐藏，实际下载国外2322×2438 PNG为5+5+1组，国内1600×400 PNG保留原样。图片运单第一次注入500后原组件重试成功（原图2次请求），弹窗关闭正常；390×844仍可分区勾选，无页面横向溢出。0页面异常/业务写入（shipment-summaries的POST为截获的读取查询）。截图 `.local/erp148149-home.png`、`.local/erp148-waybill-preview.png`、`.local/erp149-selection-mobile.png`及实际 `.local/erp149-foreign-11.png`、`.local/erp149-domestic.png` 已检查；不是完整视口矩阵。
- 本地5173 Vite已生效，`/home` HTTP200；`git diff --check`及引用路径检查通过。PJM已收到完成状态并确认70项未提交、Codex继续独占写槽，不并行操作或发布。无后端/数据库/运行配置修改或重启，本地后端仍ERP-146/147包。完整质量门禁及累计回归待正式交接；未提交、推送、合并或生产发布。

## ERP-146 / ERP-147 外箱标命名与PDF矩形黑边（2026-12-15，本地生效）

- PJM按用户追加要求分配ERP-146命名简化、ERP-147矩形导出修复，并确认沿用ERP-141～145当前分支与Codex独占写槽。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；新增触及8个应用/测试文件，累计65项未提交、无暂存/无关修改。非正式交接或发布请求。
- ERP-146：`LabelFileName.java` 新单份规则为 `MMdd-数量单位-产品名称-外箱标.pdf`，保持非法字符/UTF-8长度处理。`LabelTypes.Snapshot.fileName` 在现有JSON快照保存生成时名称；`LabelService` 新附件及历史下载采用快照名称。旧快照缺此字段时保留原 `MM-dd..._100x100` 规则，旧批量名称也保持；新多商品合并包为 `外箱标_<短ID>.pdf`。不回填/重命名旧附件、旧快照或PDF内容，无数据库迁移，原幂等重试/生成替换语义不变。
- ERP-147：在白底合成PDF上复现透明PNG矩形边缘细线。`pdfTools.ts` 新增矢量矩形叠加，实心只填充、不描边，空心保留所选边框颜色；旋转/裁剪框沿用展示坐标变换。`PdfToolsView.vue` 在矩形前后分别提交相邻栅格图层，保持文字/图片/高亮与矩形叠放顺序，原PDF内容不栅格化。
- 后端目录 `./mvnw -Dtest=LabelFileNameTest,LabelControllerTest test` 14项通过（`/tmp/erp146-label-tests.log`），包括新名称、旧快照/附件/内容不改、旧请求重试、旧/新多商品合并名称与原生成权限/事务流程。`./mvnw -DskipTests package`退出0（`/tmp/erp146-local-package.log`），用于本地运行包，非完整后端门禁。
- 前端目录 `pnpm exec vitest run src/utils/pdfTools.test.ts src/views/PdfToolsView.test.ts src/components/CartonLabelExport.test.ts` 首轮37通过/1失败（`/tmp/erp146147-frontend-tests.log`），新PDF流断言使用normalizedEntries引入未序列化流导致失败；改读已保存Contents后，`pnpm exec vitest run src/utils/pdfTools.test.ts` 13项通过（`/tmp/erp147-pdf-tests-final.log`），复用未受改动影响25项，共38项通过。首次类型检查发现pdf-lib可选颜色不能显式undefined，已用条件属性修正；最终 `pnpm exec vue-tsc --noEmit`（`/tmp/erp147-types-final.log`）、`pnpm exec eslint src/utils/pdfTools.ts src/utils/pdfTools.test.ts src/views/PdfToolsView.vue --max-warnings=0`（`/tmp/erp147-pdf-lint-final.log`）均退出0。
- 实际文件验证：根目录 `node .local/erp147-pdf/check.cjs before`复现、`node .local/erp147-pdf/check.cjs after`通过（合成API、0页面错误、无业务写入）；`pdftoppm -r 144 -png -singlefile .local/erp147-pdf/after.pdf .local/erp147-pdf/after`及layered-ui输出目视无黑边，覆盖文字被矩形遮挡、后续文字保持在上层。PPM像素核对同一白底样例修复前214个灰黑像素、修复后0。`node .local/erp147-pdf/vector-check.cjs`和 `pdftoppm -cropbox -r 144 .local/erp147-pdf/rotated-layer-order.pdf .local/erp147-pdf/rotated`验证0/90/180/270度非零裁剪框、下层红色/中层白色/上层绿色及蓝色空心矩形，四页采样均正确，旋转页PNG已目视检查。证据均为合成PDF，未使用业务文件。
- 本地运行包 `.local/releases/backend/erp146147-label-pdf-20261215/backend.jar`，SHA256 `8f3ee955f8ebad793e249d074221520feb0646e074c48275565b4ebc17fadd3d`；与上一ERP-145包103份迁移文件名称/字节逐一相同，无迁移。原包保留，新目录保存previous-run-backend.sh/previous-erp-backend.env/previous-integrations.properties；仅启动脚本JAR路径改变，MySQL/本地文件存储/隔离配置保持。既有 `jiugeng-mvp:0.0` 顺序停止并重启，8080无竞争监听；`/actuator/health` HTTP200/UP，进程JAR路径和mysql profile已核验；5173首页/PDF工具均HTTP200。
- `git diff --check`和引用路径检查通过；PJM已确认收到本地实现/验证/服务更新结果，累计65项未提交，Codex继续独占ERP-141～147写槽。完整质量门禁、多视口及累计回归留用户要求的正式交接；未推送、合并或发布生产，业务验收待用户本地查看。

## ERP-145 同轮：国外装箱说明与附件分行（2026-12-15，本地实现）

- 按用户两张截图，`HomeShipmentCard.vue` 将国外今日/待发货“每箱 X 单位”从标签编码行移到箱数之后，沿用真实装量/单位与缺失提示。国外商品标、外箱标、已上传说明书改为逐行展示，固定名称列、文件名占剩余宽度并完整换行；说明书条件、绿色预览、国内及管理页文件布局不变。窄卡装量可随可用空间换行，箱数与单位保持同组。
- 沿用ERP-145同轮Codex独占写槽，分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，累计57项未提交、无暂存/无关变动。本次仅一个前端组件及既有文档，无业务/API/后端/数据库改动或服务重启。
- 前端目录 `pnpm exec eslint src/components/HomeShipmentCard.vue --max-warnings=0` 退出0（`/tmp/erp145-pack-files-lint.log`）；根目录 `node .local/erp145-pack-files-ui.cjs` 退出0（`/tmp/erp145-pack-files-browser.log`）。全API合成截获，今日/待发货1440×960验证装量在箱数右侧、标签行无重复装量，附件纵向独立、说明书有则三行/无则两行；390×844验证长文件名与装量换行、卡片及页面无溢出，0页面错误/业务写入。窄卡数量列改为等宽后复跑同脚本通过；截图 `.local/erp145-pack-files-today.png`、`.local/erp145-pack-files-pending.png`、`.local/erp145-pack-files-mobile.png`，已检查桌面与窄屏效果。
- 本地Vite已读取更新，`/home` HTTP200，`git diff --check`及引用路径检查通过；PJM已收到完成状态并确认Codex继续独占写槽，不并行操作或发布。未新增镜像样式单测、未运行完整门禁/视口矩阵，累计验证待正式交接；未提交、推送、合并或发布生产。

## ERP-145 同轮：首页提示文案移除（2026-12-15，本地实现）

- 按用户要求，`DashboardView.vue` 今日/待发货移除“发货安排不代表已确认发运”及相邻提示图标，顶部变为页签/刷新两列，不保留空说明行。新品/采购说明和发货操作逻辑不变；既有 `DashboardFormalView.test.ts` 断言随文案调整，UI标准同步覆盖旧规则。
- 沿用Codex独占写槽，分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，累计57项未提交、无暂存/无关修改。`git diff --check`通过；Vite热更新后 `GET /src/views/DashboardView.vue` HTTP200，旧文案已移除且采购提示保留。本次为小文案调整，不单独运行测试或视口矩阵，累计完整验证待正式交接；仅本地Vite更新，无后端/配置/数据库改动、服务重启或生产发布。

## ERP-145 同轮：国内 / 国外标题吸顶（2026-12-14，本地生效）

- 用户要求首页今日/待发货滚动时固定国内、国外标题及数量。PJM确认继续 ERP-145 同轮 Codex 独占写槽；分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，累计57项未提交、无暂存/无关修改，非正式交接或发布。
- 仅 `HomeShipmentBoard.vue` 样式：标题 `position:sticky; top:0; z-index:2`，保留原36px高度、实色背景及分隔线；栏容器改用 `overflow:clip`，避免原hidden容器截获吸顶滚动祖先。桌面两栏等高拉伸，短栏或空栏标题也保持到共同清单底部；600px以下继续上下排列，各标题只在所属区间吸顶，不互相覆盖。沿用原外层TableViewport单一滚动，不增加独立滚动条、不改业务逻辑或公共组件。
- 前端目录 `pnpm exec eslint src/components/HomeShipmentBoard.vue --max-warnings=0` 退出0（`/tmp/erp145-sticky-headings-lint.log`）。根目录 `node .local/erp145-sticky-headings-ui.cjs` 退出0（`/tmp/erp145-sticky-headings-browser.log`）：全API合成截获，1440×960下今日/待发货分别滚动250px、950px和底部，两个标题均贴列表顶部154px且前景可见；待发货滚动底部1247px，短国内栏标题仍固定。390×844下从国内滚至国外标题接替吸顶，无横向溢出；国内0项时桌面两个标题仍固定。0页面错误/业务写入，桌面与窄屏截图 `.local/erp145-sticky-headings-desktop.png`、`.local/erp145-sticky-headings-mobile.png` 已目视核验。仅针对本次滚动问题检查，未新增镜像样式单测或运行完整回归。
- 本地Vite读取当前源码，`/home` HTTP200，`git diff --check`及引用路径检查通过，无后端/API/数据库/配置变化或服务重启。PJM已收到完成状态，确认57项未提交并保留Codex独占写槽、不并行操作或发布。完整质量门禁、多视口及累计业务回归仍留用户要求的正式交接；未提交、推送、合并或发布生产。

## ERP-145 同轮：客户信息、说明书条件展示与国外卡片（2026-12-14，本地生效）

- 用户最新要求首页今日/待发货隐藏SKU，国内逐行显示客户与客户编码，国外不显示默认客户资料；仅展示已上传说明书，加强数量/箱数并重排国外卡片。PJM确认纳入ERP-145，覆盖此前国内隐藏客户的规则，但不恢复客户分组。Codex继续独占写槽，分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 不变；本轮新增触及 `ShipmentManuals.vue`、`ShipmentDocuments.test.ts`，累计57项未提交，无暂存/无关修改，非正式交接/发布请求。
- `HomeShipmentCard.vue` 国内在品名下显示“客户：… / 客户编码：…”，缺失显示未绑定/—，首页国内/国外均不再展示SKU字段。数量和箱数分为带标签的独立区，桌面22px/750字重，数量蓝色、箱数深色，窄卡20px；原值/单位保持。国外图片/品名/数量同头部，标签编码与每箱装量同组，备注浅底，店铺/目的仓/运输/货件/收货地址按明确字段排列，日期与文件分隔；今日日期并排、待发货保留红色最晚日期与车辆转入按钮。全部物流信息和长备注完整保留，继续50/50、国外两卡一行，批次/目的站点不显示。
- `ShipmentManuals.vue` 复用原当前商品SKU的 MANUAL 请求与鉴权预览，增加 loading/available/empty/error 状态事件；`ShipmentDocuments.vue` 仅 compact 首页模式据此隐藏未确认或无文件的说明书组，有文件后才显示名称和链接。隐藏期间子组件保持读取，无重复接口；失败显示独立“商品文件读取失败”提示，不误认为未上传。原管理页的说明书占位、加载/错误及预览行为保持。SKU切换清空旧可见状态、迟到结果不覆盖当前项；无说明书两列文件，有文件三列，窄国外卡说明书独占一行，防止文件名被挤成逐字竖排。
- 前端目录 `pnpm exec vitest run src/components/ShipmentDocuments.test.ts src/components/ShipmentFiles.test.ts src/views/ShipmentDispatch.test.ts` 首轮27通过/1失败（`/tmp/erp145-card-refine-tests.log`）：失败为脱离DOM的测试容器对动态v-show可见性断言。将新增说明书测试挂入DOM后，`pnpm exec vitest run src/components/ShipmentDocuments.test.ts` 4通过（`/tmp/erp145-manual-final.log`），复用其他未受修改影响24项，合计28项通过。覆盖当前SKU有/无文件、读取失败、迟到响应、原鉴权预览，以及客户展示/国外隐藏、数量值、转今日/一键发货/导出权限及重试等原流程。
- 前端目录 `pnpm exec vue-tsc --noEmit` 退出0（`/tmp/erp145-card-refine-types.log`）；`pnpm exec eslint src/components/HomeShipmentCard.vue src/components/ShipmentDocuments.vue src/components/ShipmentManuals.vue --fix` 退出0（`/tmp/erp145-card-refine-lint-fix.log`）；最终 `pnpm exec eslint src/components/HomeShipmentCard.vue src/components/ShipmentDocuments.vue src/components/ShipmentManuals.vue src/components/ShipmentDocuments.test.ts src/views/ShipmentDispatch.test.ts --max-warnings=0` 退出0（`/tmp/erp145-card-refine-lint-final.log`）。
- 根目录 `node .local/erp145-card-refine-ui.cjs`：全业务API合成截获，桌面1440×960两栏均687.5px、国外两卡同排；全量17件中仅2件绑定有说明书的SKU，首页只显示2组说明书；国内客户/客户编码与国外隐藏、SKU隐藏、22px/750数量样式、标签/装量/完整物流验证。17个待发货车辆按钮保持，打开转入确认后取消无写入。首轮目视发现窄卡文件名宽度过小，修正文件flex基准/窄卡说明书跨列后重复同脚本通过；390×844无页面/卡片横向溢出、0页面错误/写请求。最终日志 `/tmp/erp145-card-refine-browser-final.log`，截图 `.local/erp145-card-refine-today.png`、`.local/erp145-card-refine-pending.png`、`.local/erp145-card-refine-foreign.png`、`.local/erp145-card-refine-mobile.png` 已目视核验。合成完整物流及说明书样例卡307px，长资料按内容增高；未执行完整视口矩阵。
- 本轮仅3个前端组件、2个测试和3份既有文档变化，本地5173 Vite已读取更新，`/home` HTTP200，无后端/API/迁移/配置或重启。`git diff --check`、引用路径与文档链接校验通过；PJM已收到本地完成状态，确认57项未提交、Codex继续独占写槽，不并行操作或发布。完整门禁、多视口/全业务回归及前轮待验项继续留正式交接；未提交、推送、合并或生产发布，尚未业务验收。

## ERP-145 同轮：首页底部操作栏设计（2026-12-14，本地生效）

- 用户要求重做截图中的底部操作区；PJM确认纳入ERP-145，Codex继续独占写槽。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 不变，累计55项未提交，无暂存/无关修改。本次仅修改 `DashboardView.vue` 和3份既有文档，不是正式交接/发布请求。
- 左侧为全选/半选、明确已选数量及带箭头的管理入口，右侧依次为导出图片、导出外箱标PDF、一键发货；按钮统一32px并配图标，主发货蓝色，选中后的导出浅绿描边，禁用态浅灰且不再整体半透明。保留原选择/权限/禁用条件、所有入口和事件，`CartonLabelExport` 仍由原 labelIds 驱动，原发货确认和导出业务逻辑未改。
- 今日/待发货首页使用局部纵向弹性布局，顶部/底部占实际高度，中间原 TableViewport 独立滚动；仅该实例取消估算max-height上限，不改共享组件。避免窄屏底部多行按钮被72px预留高度挤出视口。700px以下导出两列、一键发货跨整行，管理入口与数量仍可见；新品/采购其他布局不受此弹性模式影响。
- 前端目录 `pnpm exec vitest run src/views/ShipmentDispatch.test.ts -t 'selects all eligible|requires selection|shows dispatch'`：3通过、12未选中，日志 `/tmp/erp145-home-footer-tests.log`，覆盖全选/半选、历史未绑定排除、权限和所选导出。`pnpm exec eslint src/views/DashboardView.vue --fix` 及最终 `pnpm exec eslint src/views/DashboardView.vue --max-warnings=0` 均退出0（`/tmp/erp145-home-footer-lint-fix.log`、`/tmp/erp145-home-footer-lint.log`）。未新增镜像样式测试或重复完整发货回归。
- 根目录 `node .local/erp145-home-footer-ui.cjs`：全业务API合成截获。1440×960底栏49px，三个按钮均32px；选择国内/国外各一项显示“已选2条”和半选，导出/发货启用，确认窗2项、取消无写入。390×844底栏121px，三个按钮底部均在视口内（最后829px），待发货管理入口与17项车辆图标保持；0页面异常/横向溢出/写请求。截图 `.local/erp145-home-footer-empty.png`、`.local/erp145-home-footer-selected.png`、`.local/erp145-home-footer-desktop.png`、`.local/erp145-home-footer-mobile.png` 已目视核验，日志 `/tmp/erp145-home-footer-browser.log`。仅针对新布局检查桌面/窄屏，不是完整视口矩阵。
- 本地5173 Vite已读取更新，`/home` HTTP200，无后端/API/迁移/配置变动或重启。`git diff --check`、引用路径与文档链接校验通过；PJM已收到本地完成状态，确认55项未提交、Codex继续独占写槽且不并行操作或发布。完整门禁、多视口/全业务回归及前轮待验项留正式交接统一执行；未提交、推送、合并或生产发布，尚未业务验收。

## ERP-145 同轮：首页顶部工具栏设计（2026-12-14，本地生效）

- 用户要求重做截图中的首页说明/刷新与四页签区域；PJM确认纳入ERP-145，Codex继续独占写槽。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 不变，累计55项未提交，无暂存/无关修改。本次修改 `DashboardView.vue`、既有 `DashboardFormalView.test.ts` 及3份文档，非正式交接/发布请求。
- 删除独立说明栏，在工作清单面板内合并一条顶部工具栏：左侧四个图标/文字/数量分段页签，当前项蓝底白字、零数量弱化；右侧保留简短情境说明和32px图标刷新。今日/待发货说明仍明确发货安排不代表已确认发运，新品/采购分别显示相应说明。页签ID、计数来源、切换、采购忙碌禁用及手动刷新逻辑保持；下方车辆图标、一键发货、导出和卡片未改。样式仅限定首页，不修改公共页签规则；1100px以下说明移至第二行，页签自身横向滚动、刷新独立可见。
- 前端目录 `pnpm exec vitest run src/views/DashboardFormalView.test.ts`：3项通过（`/tmp/erp145-home-header-tests.log`），覆盖四页签、真实计数/开发跳转、手动刷新与无定时轮询；仅更新刷新按钮定位。`pnpm exec eslint src/views/DashboardView.vue src/views/DashboardFormalView.test.ts --fix`、最终同两文件 `--max-warnings=0` 均退出0（`/tmp/erp145-home-header-lint-fix.log`、`/tmp/erp145-home-header-lint.log`）。本次无新增业务逻辑，未重复运行全门禁或此前发货回归。
- 根目录 `node .local/erp145-home-header-ui.cjs`：业务API全合成截获，1440×960桌面工具栏53px高；390×844针对性核对工具栏76px高、刷新32px高且在视口内，页签容器276px/内容504px可横向滚动。四页签切换/选中唯一、刷新和首页一键发货入口可见，0页面异常/页面横向溢出/写请求；不是完整视口矩阵。截图 `.local/erp145-home-header.png`、`.local/erp145-home-header-desktop.png`、`.local/erp145-home-header-mobile.png` 已目视核验，日志 `/tmp/erp145-home-header-browser.log`。
- 仅前端本地更新，原5173 Vite已读取当前代码，`/home` HTTP200，无后端/迁移/配置变动或服务重启。`git diff --check`、引用路径与文档链接校验通过。PJM已收到完成状态并确认55项未提交、Codex继续独占写槽，不并行操作或发布。完整门禁、多视口/全业务回归及前轮待验项仍留正式交接；未提交、推送、合并或生产发布，尚未业务验收。

## ERP-145 同轮修复：车辆图标与首页一键发货恢复（2026-12-14，本地生效）

- 用户明确要求恢复待发货“今日发货”车辆图标及首页今日发货“一键发货”；PJM 确认纳入 ERP-145，覆盖下方历史“最终确认仅管理页”的描述。Codex继续独占写槽，分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 未变，累计55项未提交，无暂存/无关修改，非正式交接或发布请求。
- `HomeShipmentCard.vue` 恢复原车辆 SVG，16×16、白色描边，国内/国外待发货均保留图标与文字、32px按钮高度。`DashboardView.vue` 底部恢复“一键发货”，按原管理权限和勾选状态启用；国内/国外共用选择、全选/半选及原 dispatch API。AccessDialog 展示已选商品、SKU、数量、箱数、备注并确认实际已发货；取消无写入，提交期间锁定确认/选择/导出，每项沿用独立版本和幂等键，成功项立即移除、失败只保留未完成项供原请求重试。完成后的列表刷新失败仍保留成功反馈，不重复确认成功项。
- 前端目录 `pnpm exec vitest run src/views/ShipmentDispatch.test.ts`：15项通过，日志 `/tmp/erp145-dispatch-restore-tests.log`。覆盖原转今日流程和车辆图标、国内/国外确认、取消/重复提交、跨两栏部分成功后重试剩余项、刷新失败反馈、权限、历史未绑定商品及导出/备注等回归。`pnpm exec vue-tsc --noEmit` 退出0（`/tmp/erp145-dispatch-restore-types.log`）；`pnpm exec eslint src/components/HomeShipmentCard.vue src/views/DashboardView.vue src/views/ShipmentDispatch.test.ts --max-warnings=0` 退出0（`/tmp/erp145-dispatch-restore-lint.log`）。
- 根目录 `node .local/erp145-dispatch-restore-ui.cjs`：1440×960 Chromium、全部业务接口合成截获。17条待发货车辆图标16×16且白色描边；今日发货未选择按钮禁用，选择国内/国外各一项后启用，确认窗2项、取消0写入；确认后两项移除、17变15并显示成功。0页面错误/横向溢出，两个确认请求仅在合成路由响应，未写真实业务数据。截图 `.local/erp145-restore-truck.png`、`.local/erp145-restore-dispatch.png`、`.local/erp145-restore-confirm.png` 已目视核验；日志 `/tmp/erp145-dispatch-restore-browser.log`。未跑完整视口矩阵。
- 本次仅上述2个应用文件、既有测试及3份文档更新，5173 Vite已读取当前代码，`/home` HTTP200；无后端/API/迁移/运行配置变更或服务重启，仍使用现有 compact-shipping 后端包。`git diff --check`、引用路径和文档链接校验通过。PJM已收到本地完成状态，确认累计55项未提交、Codex继续独占写槽且不并行操作或发布。完整门禁、多视口及前轮未验项留正式交接统一执行；未提交、推送、合并或生产发布，尚未业务验收。

## ERP-145 同轮修复：首页待发货操作与字段补齐（2026-12-14，本地生效）

- 用户追加4项：文件“标签”改“商品标”、最晚日期红色加粗、恢复待发货原“今日发货”按钮、补齐备注字段。PJM 已确认纳入 ERP-145，Codex 继续独占写槽；分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 未变，累计55项文件未提交，无暂存或无关修改，非正式交接/发布请求。
- `ShipmentDocuments.vue` 仅首页 compact 文案改为“商品标”，其他管理页保持“商品标签”。`HomeShipmentCard.vue` 最晚日期使用 `#b42318`、700字重，备注固定显示“备注：内容”，空值为“—”，特殊需求单独标识并保留换行。桌面国内/国外50/50和国外两卡一行保持。
- `HomeShipmentBoard.vue` 将待发货操作事件接回 `DashboardView.vue` 原 transfer-to-today API。国内/国外待发货均恢复“今日发货”按钮，管理权限可见，未绑定SKU/客户商品或非PENDING状态不可提交；沿用 AccessDialog 确认、原数量/箱数/备注、版本与幂等键、提交锁和结果未确认时原请求重试。确认弹窗不展示客户资料；成功后本地先移除待发货记录并刷新两列表，刷新失败仍保留成功反馈。最终发货确认仍在原管理页。
- 前端目录 `pnpm exec vitest run src/views/ShipmentDispatch.test.ts src/components/HomeShipmentBoard.test.ts src/components/ShipmentDocuments.test.ts`：3文件14项通过（日志 `/tmp/erp145-home-fixes-tests.log`），涵盖国内/国外转入、取消无写入、重复提交、失败原请求重试、刷新失败后的成功反馈、权限与历史未绑定记录，以及备注/文件文案。恢复并适配原首页转入测试，未删除原权限/失败断言。
- 前端目录 `pnpm exec vue-tsc --noEmit` 退出0（`/tmp/erp145-home-fixes-types.log`）；`pnpm exec eslint src/components/HomeShipmentCard.vue src/components/HomeShipmentBoard.vue src/components/ShipmentDocuments.vue src/views/DashboardView.vue src/views/ShipmentDispatch.test.ts --max-warnings=0` 退出0（`/tmp/erp145-home-fixes-lint.log`）。
- 根目录 `node .local/erp145-home-fixes-ui.cjs`：1440×960 Chromium，全部业务请求合成截获；两栏各687.5px同高起点，最晚日期计算样式 `rgb(180, 35, 24)`/700，文件名称和空备注正确。17条待发货按钮均可见，取消无写入，确认国外一项后剩16条；0页面异常/横向溢出，唯一转入请求在合成路由内响应，未改本地业务数据。截图 `.local/erp145-home-fixes-pending.png` 已目视核验，日志 `/tmp/erp145-home-fixes-browser.log`。未执行完整视口矩阵。
- 仅前端更新，原5173 Vite自动读取源码，`/home` HTTP200；后端/数据库/运行配置未改，继续使用下方 compact-shipping 运行包，健康HTTP200/UP，无需重启后端。`git diff --check`、本节引用路径和文档链接检查通过。PJM 已收到本地完成状态，确认55项未提交且Codex继续独占写槽，不并行修改或发布。完整门禁、全业务/多视口及前轮未验项继续留用户正式交接；未提交、推送、合并或生产发布，尚未业务验收。

## ERP-145 同轮紧凑修正：国内连续行、国外两列小卡（2026-12-14，本地部署）

- 本节覆盖下方 ERP-145 初版的客户/订单与批次分组、批次名称/站点录入及运行包描述。用户要求首页进一步压缩；PJM 已确认同任务追加、Codex 保持独占写槽，不并行修改/测试/重启。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 未变；累计55项文件未提交，无暂存或无关修改。当前仅本地迭代，不是正式交接或生产发布请求。
- `HomeShipmentBoard.vue` / `HomeShipmentCard.vue` 保持桌面左右50%，标题改为“国内 / 国外”，移除“自营FBA备货”。国内按商品连续行展示，不显示客户或客户编码、不按客户/订单分组；国外保持每行两张商品卡，取消批次/日期分组，不显示批次名称和目的站点。商品、数量、箱数、标签/每箱装量、蓝色备注、日期和文件保留，长内容自然撑高；国内52px、国外64px缩略图。`ShipmentDocuments.vue` 新增首页专用 compact 单行文件布局，原管理页默认文件布局不变。
- 现有今日/待发货管理统一维护，入口改为“新增国外发货”。`FbaShipmentBatchEditor.vue` 去掉批次名、目的站点及批次编辑/追加模式，仍支持一次录入多件商品；主体与可选店铺、仓库、运输、货件编号、收货地址/货代保留。今日发货最晚日期跟随计划日期，待发货仍可单独设置。`DashboardMaintenanceView.vue` 按行编辑物流信息并显示历史差异；图片导出同步取消批次/站点文字，国内导出行为保持。
- 后端 `DashboardTypes`、`DashboardRepository`、`DashboardService` 在现有 `fba_line` JSON 内保存可选逐行物流信息；没有覆盖时读取原批次信息。单行更新不影响同批其他商品，旧客户端省略信息时保留已存值；禁止主体与原关联不一致，双向转单和发货冻结快照保留逐行信息。`ShipmentBatchService` 允许批次名/站点为空，历史关联、旧字段及审计保留。本次修正无新增/变更迁移，旧批次API仅为兼容内部关联，不再决定首页分组。
- 后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest test`：19通过、0失败/错误，日志 `/tmp/erp145-compact-backend-tests.log`；覆盖无批次字段创建、主体校验、逐行编辑隔离、旧输入兼容、转单/发货保留。`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -DskipTests package` 退出0，日志 `/tmp/erp145-compact-package.log`，仅打包不代表完整后端门禁。
- 前端目录执行 `pnpm exec vitest run src/components/HomeShipmentBoard.test.ts src/components/FbaShipmentBatchEditor.test.ts src/components/ShipmentDocuments.test.ts src/views/DashboardMaintenanceFormal.test.ts src/views/DashboardFormalView.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.test.ts`：7文件35项通过，日志 `/tmp/erp145-compact-frontend-tests.log`。后续历史差异显示补充后执行 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts -t 'history'`：2通过、15未选中，日志 `/tmp/erp145-compact-history-final.log`。
- 前端目录 `pnpm exec vue-tsc --noEmit` 最终退出0（`/tmp/erp145-compact-types-final.log`）；修正测试组件包装器类型后无剩余类型错误。`pnpm exec eslint src/components/HomeShipmentBoard.vue src/components/HomeShipmentCard.vue src/components/ShipmentDocuments.vue src/components/FbaShipmentBatchEditor.vue src/components/HomeShipmentBoard.test.ts src/components/FbaShipmentBatchEditor.test.ts src/api/dashboard.ts src/views/DashboardView.vue src/views/DashboardMaintenanceView.vue src/views/DashboardMaintenanceFormal.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.ts --max-warnings=0` 退出0（`/tmp/erp145-compact-lint-final.log`）。最后两文件补验 `pnpm exec eslint src/components/HomeShipmentBoard.test.ts src/views/DashboardMaintenanceView.vue --max-warnings=0` 退出0（`/tmp/erp145-compact-last-lint.log`）。
- 根目录 `node .local/erp145-compact-ui.cjs`：1440×960 Chromium，业务接口全部使用合成截获。两栏各687.5px、顶部均202px；国内行113px，国外一行229px，约国内两行对应国外一行；国外首两卡同排、第三卡换行，11件国外/6件国内全部保留。首页无客户/批次/站点/自营FBA标签；新增国外表单无批次名/站点字段，选品保存通过。检查中发现移除条件后的裸 template 隐藏商品区域，已替换为正常容器并复验通过。0页面异常、0横向溢出，唯一写请求由合成路由接收，没有向本地业务库写演示数据。截图 `.local/erp145-compact-home.png`、`.local/erp145-compact-editor.png`，日志 `/tmp/erp145-compact-browser.log`；未跑完整视口矩阵。
- 更新本地运行包 `.local/releases/backend/erp145-compact-shipping-20261214/backend.jar`，SHA256 `131a9ab654bfc7623324d5ce32492422e4526c4095cbfb733e2e51aecfe5ba71`。与上一包比较116项迁移资源完全相同，无需重复应用迁移；上一运行包和私有启动/运行配置均保留，原 V116 迁移前数据库备份仍在。`.local/runtime/run-backend.sh` 仅切换jar路径，沿用mysql持久数据及采集隔离。发送 Ctrl-C 并确认旧后端退出后，执行 `tmux respawn-pane -t jiugeng-mvp:backend -c /Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp 'exec .local/runtime/run-backend.sh'`。8080唯一监听进程使用新包，直连 `/actuator/health` HTTP200/UP；5173的 `/home`、`/dashboard-maintenance/today-shipments`、`/dashboard-maintenance/pending-shipments` 均HTTP200。无数据、上传文件或凭证清理。
- `git diff --check`、本节引用路径及新增文档链接校验通过。PJM 已收到本地更新完成状态，确认仍为55项未提交、非正式交接，Codex继续独占 ERP-141～145 写槽，PJM不并行编辑/测试/重启或执行发布。完整 `pnpm quality`、`./mvnw clean verify`、多视口和全业务回归、全量首页性能及 ERP-141～144 原待验项（含开发异步导出日志）继续在用户正式交接时统一执行。未提交、推送、合并或生产部署，尚未业务验收。

## ERP-145 国内 / FBA 发货统一维护与首页等宽双栏（2026-12-14，本地部署）

- 用户明确授权按已确认方案开发并先部署本地；PJM 分配 ERP-145，批准在当前迭代追加，Codex 继续独占写槽，PJM 不并行修改、测试或重启。分支 `fix/ERP-141-development-ui`、HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356` 未变；保留 ERP-141～144 原32项修改，新增/修改22项应用与测试文件，累计54项未提交文件（含现有3份文档），无无关修改、无暂存文件。不是正式交接或发布请求。
- 国内 / 自营 FBA 共用原今日发货、待发货管理入口与权限。新增国外批次创建、批次信息编辑、追加商品；批次字段包含备货主体、名称、站点、店铺、目的仓、运输、收货地址/货代、参考编号。沿用已有客户商品关联作为自营主体商品来源，不创建海外客户订单；每行维护数量、箱数、标签编码、每箱装量和包装备注。日期与商品编辑保留原行为，国内记录不被推断为国外。
- V116 新增批次表及今日/待发货类型和行属性，历史行默认 DOMESTIC；发货流水保存 FBA 批次快照。创建/追加批次原子提交，原请求幂等重试；主体匹配、类型/批次不可随意切换、版本冲突、权限和参数校验覆盖。编辑、双向转单、归档及确认发货复用原路径；批次变化追加审计，已确认发货快照不随之后批次改名变化。维护页新增类型筛选和批次/标签搜索。
- 首页保留今日/待发货页签，国内在左、FBA在右，桌面可用宽度各50%；国外按批次和安排日期分组，每行两张商品卡，完整显示商品/数量/箱数/标签/装量/备注/文件，取消原10条截断。国内沿用真实订单与日期分组，不把同日期独立安排拼成订单。600px及以下整页单列，国外卡片仍两列（360px以下一列）；空栏有真实空状态。维护动作集中原管理页，首页保留选择导出、文件预览/打印和管理入口。图片导出增加 FBA 批次、站点、仓库、标签和装量文字；不新增单独国外管理页。
- 后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=DashboardControllerTest test`：18通过，0失败/错误，包含完整首页、批次回滚/重复提交/权限/筛选/追加版本、编辑兼容与双向转单、发货冻结快照。新增控制器最初未纳入领域异常映射导致2项错误，补入 DashboardExceptionHandler 后18项全部通过，日志 `/tmp/erp145-backend-tests.log`。`JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -DskipTests package` 退出0（仅打包，不冒充全门禁），日志 `/tmp/erp145-package.log`。
- 前端执行 `pnpm exec vitest run src/components/FbaShipmentBatchEditor.test.ts src/components/HomeShipmentBoard.test.ts src/views/DashboardMaintenanceFormal.test.ts src/views/DashboardFormalView.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.test.ts`：原5文件29项通过，导出字段扩展初有1项国内坐标断言失败；保留国内导出原行为后 `pnpm exec vitest run src/ui/shipmentExport.test.ts` 4通过。追加 `pnpm exec vitest run src/views/DashboardMaintenanceFormal.test.ts -t 'filters FBA'` 1通过/16未选中；默认主体加载不应算用户未保存修改的修正后 `pnpm exec vitest run src/components/FbaShipmentBatchEditor.test.ts` 3通过，复用其余未受影响结果，合计34项定向测试通过。日志 `/tmp/erp145-frontend-tests.log`、`erp145-export-tests.log`、`erp145-management-fba.log`、`erp145-batch-editor-final.log`（均在 `/tmp/`）。
- `pnpm exec vue-tsc --noEmit` 退出0（`/tmp/erp145-types.log`）；`pnpm exec eslint src/api/dashboard.ts src/components/FbaShipmentBatchEditor.vue src/components/FbaShipmentBatchEditor.test.ts src/components/HomeShipmentBoard.vue src/components/HomeShipmentBoard.test.ts src/components/HomeShipmentCard.vue src/views/DashboardMaintenanceView.vue src/views/DashboardView.vue src/views/DashboardMaintenanceFormal.test.ts src/views/DashboardFormalView.test.ts src/views/ShipmentDispatch.test.ts src/ui/shipmentExport.ts` 退出0（`/tmp/erp145-lint-final.log`）。
- 根目录 `node .local/erp145-ui.cjs`：1440×960 Chromium，全部业务接口使用合成截获；两栏各683.5px、顶部均204px，国外卡片各325.75px且首两张同排、第三张换行；同批11项全部保留，新增批次选品/录入/保存通过。0页面异常，唯一写请求在合成路由中接收，未往本地业务库写入演示批次。截图 `.local/erp145-home.png`、`.local/erp145-batch-editor.png`，日志 `/tmp/erp145-browser.log`。未运行完整视口矩阵。
- 迁移前经 Docker 本地 MySQL 执行 `mysqldump --single-transaction --quick --no-tablespaces --routines --triggers --set-gtid-purged=OFF`，凭证仅在容器中读取；校验退出0、gzip可完整读取及完成标记。备份位于忽略目录 `.local/backups/erp145-before-v116-20261214/`，目录700、备份/旧配置600；保留数据库、上版jar、启动脚本与运行配置，不复制到受控文档。数据库备份SHA256 `daf030a591273dd151aafe8f00d1d65e721478edf4aca7b745950b0fc057b6d5`。
- 运行包更新为 `.local/releases/backend/erp145-shipment-batches-20261214/backend.jar`，SHA256 `93513421d0768e872cc45b2a4d4c678ed69edd117be60fc5d5860348936450c8`。相对ERP-142仅新增V116，原115项迁移资源指纹未改变；旧包SHA256仍为 `311099a6b7354ecd9a8777cfb0865c4699c6fe185f1980e6c951f1dd32c1be7d`。`.local/runtime/run-backend.sh` 仅替换jar路径，继续原mysql配置/采集隔离。对 `jiugeng-mvp:backend` 发送 Ctrl-C 后确认旧监听退出，`tmux respawn-pane -t jiugeng-mvp:backend -c /Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp 'exec .local/runtime/run-backend.sh'` 启动新包；无竞争实例，无数据或文件清空。
- 本地SQL只读确认 Flyway `116 / success=1`，已有今日/待发货类型均有效；8080实际监听进程的jar路径与新包一致。直连本地 `/actuator/health` HTTP200、UP；Vite5173的 `/home`、`/dashboard-maintenance/today-shipments`、`/dashboard-maintenance/pending-shipments` 均HTTP200。初次Python健康探测误走环境代理得到502，改用仅针对本机的无代理直连后成功，未据此反复重启。
- `git diff --check`、新增代码/文档路径校验通过。PJM已同步本地部署状态；完整 `pnpm quality`、`./mvnw clean verify`、全视口/业务回归及 ERP-141～144原待验项（含异步导出日志）继续在用户正式交接时统一执行。首页全量活动清单的大数据量性能在该阶段复核。没有提交、推送、合并或生产发布，尚未业务验收。

## ERP-144 供应商信息卡片展示（2026-12-13，本地实现）

- 用户要求供应商信息也使用卡片；PJM 分配 ERP-144 并确认并入当前迭代，Codex 继续独占写槽，PJM 不并行编辑/测试/重启。沿用 `fix/ERP-141-development-ui`，HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；保留 ERP-141～143 原29项变更，本轮新增 `frontend/src/components/SupplierInfoCard.vue`、修改 `frontend/src/views/SuppliersView.vue` 及其测试、更新现有3份文档，累计32项未提交文件，无无关或暂存修改。
- 供应商宽表改为自适应卡片：名称/分类/启停、联系图片或首字标记、联系人/电话/微信/采购来源分层；蓝色备注紧随名称区直接显示、长内容自然换行。复用 SupplierImage、SupplierContactValue、RowMoreActions，保留图片预览、电话/微信复制、外链和名称详情入口。详情、编辑常驻，复制、启停、删除保留独立权限和原业务保护。
- 单卡勾选、本页全选及半选、清空/勾选导出、搜索/筛选、服务端分页和固定底栏沿用原处理；共享 TableViewport 承载卡片纵向滚动。无后端/API/数据库迁移改动，原编辑、状态影响确认和删除关联检查组件不变。
- 前端 `pnpm exec eslint src/components/SupplierInfoCard.vue src/views/SuppliersView.vue src/views/SuppliersView.test.ts --fix` 退出0；最终不带 `--fix` 同3文件检查退出0。`pnpm exec vue-tsc --noEmit` 退出0，日志 `/tmp/erp144-types.log`。为确认操作与权限迁移，`pnpm exec vitest run src/views/SuppliersView.test.ts` 初次7通过/1失败（自定义编辑器测试替身缺少组件名，无法按名称读取props）；补齐替身名称后 `pnpm exec vitest run src/views/SuppliersView.test.ts -t 'separate read'` 1通过/7未选中，复用未受影响7项结果，合计8项通过。日志 `/tmp/erp144-tests.log`、`/tmp/erp144-permissions-retest.log`。
- 根目录 `node .local/erp144-ui.cjs`：1280×800 Chromium全接口合成截获，6张卡片3列（卡宽412px），长名称换行、勾选/全选/清空、详情、编辑回填、停用影响提示和关联存在时禁删通过。脚本初次等待详情数据不足、随后关闭按钮定位歧义，仅修正脚本等待/定位后复验通过；0页面异常、0文档横向溢出、0写请求，未读写真实供应商业务数据。截图 `.local/erp144-suppliers.png`，日志 `/tmp/erp144-ui.log`；未执行完整视口矩阵。
- 原Vite5173已读取当前源码，`curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:5173/suppliers` 返回200；不重启后端、不更改ERP-142运行包或mysql配置/数据。`git diff --check` 与代码/文档路径检查通过。PJM 同步仅本地实现状态，不是正式交接或发布请求；完整门禁、供应商多尺寸/全流程回归及 ERP-141～143 未验项（含导出异步日志）继续留到用户正式交接统一处理。未提交、未上线、未业务验收。

## ERP-143 同轮追加：客户编辑抬头与地址摘要卡片（2026-12-13，本地实现）

- 用户追加要求压缩客户编辑中的发票抬头、收货地址占用；PJM 确认纳入 ERP-143 同轮 UI 扩展，Codex 保持独占写槽。仍在 `fix/ERP-141-development-ui`，HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；保留此前28项变更，本轮新增 `frontend/src/components/CustomerEntryEditor.vue`，继续修改 `CustomerManagementView.vue`、其测试及现有文档。累计29项文件未提交，无无关修改，无提交/推送/生产授权。
- 原完整字段组改成两列摘要卡片（窄屏单列）：抬头名称/税号/银行，收货人/电话/地址/默认标记；添加入口放组标题右侧，编辑/移除留在卡片内。未填写抬头不再默认铺空白表单；历史部分填写资料保留并可修正。
- 单项编辑复用 AccessDialog，新增/编辑草稿独立拷贝，“确认”只更新父客户表单，最终仍由客户“保存”一次提交。全部原字段、电话校验、地址本地识别、50项上限、取消/未保存确认及默认地址唯一性保持；移除默认地址给剩余首条补位。父级保存校验折叠后的必填/电话字段，遇到不完整历史记录打开对应编辑器；子弹窗未关闭时阻止父级保存与路由离开，Escape只处理顶层。已有默认地址不能在子窗直接取消，改由另一地址“设为默认”切换。
- 前端 `pnpm exec eslint src/components/CustomerEntryEditor.vue src/views/CustomerManagementView.vue src/views/CustomerManagementView.test.ts --fix` 最终退出0。`pnpm exec vue-tsc --noEmit` 初次发现测试DOM类型和可选数组赋值问题，补充具体DOM类型及空数组兜底后退出0；中间新增默认锁定变量未被模板引用的lint错误已修正，无剩余失败（`/tmp/erp143-edit-types.log`）。
- 为确认草稿隔离与隐藏字段校验，执行 `pnpm exec vitest run src/views/CustomerManagementView.test.ts -t 'card|invoice details|independent titles|deliberate discard|address|entry drafts'`：11通过/15未选中；锁定既有默认选项后 `pnpm exec vitest run src/views/CustomerManagementView.test.ts -t 'default in address|delivery addresses'`：2通过/24未选中，复用未受影响9项结果。日志 `/tmp/erp143-edit-tests.log`、`/tmp/erp143-edit-default-retest.log`。
- 根目录 `node .local/erp143-edit-ui.cjs`：1280×800 Chromium合成接口，2张抬头卡片各135px高；无摘要输入框，独立子编辑器、Escape继续填写、未展示的银行账号保留、默认地址唯一和仅父保存一次写入通过。补齐识别文本框局部样式后同脚本复验通过。0页面异常、0文档横向溢出，唯一写请求由合成路由截获，没有真实业务写入。截图 `.local/erp143-edit-summary.png`、`erp143-edit-invoice.png`、`erp143-edit-address-cards.png`、`erp143-edit-address.png`；日志 `/tmp/erp143-edit-ui.log`。未跑完整视口矩阵。
- 原Vite5173已加载当前源码，客户信息页HTTP200；不重启后端、不修改API/数据库/私有配置。`git diff --check`及新增入口/文档路径检查通过。PJM同步仅为本地状态，完整门禁、客户全流程、多尺寸与前轮异步导出日志复核仍在用户正式交接时统一执行；未发布、未业务验收。

## ERP-143 客户信息卡片展示（2026-12-13，本地实现）

- 用户要求客户信息改用卡片；PJM 分配 ERP-143 并确认并入当前本地迭代，Codex 继续独占写槽。分支 `fix/ERP-141-development-ui`，HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；保留 ERP-141/142 原25项变更，本轮新增/修改客户相关3项应用文件及现有状态/UI文档，累计全部未提交，无无关修改。
- 新增 `frontend/src/components/CustomerInfoCard.vue`，`CustomerManagementView.vue` 客户信息分支从宽表改为自适应卡片网格。名称、默认标记/启停、联系人/电话/微信/1688账号分层；默认收货地址优先，其他地址可展开，备注蓝色保留换行。客户商品成为卡片常驻入口，编辑及共享更多菜单沿用权限，外箱标模板、设为默认和微信名片预览均保留。客户商品页继续使用原表格；既有编辑/保存、版本、未保存保护和服务端查询/分页不变，无后端/API/迁移改动。
- 前端目录 `pnpm exec eslint src/components/CustomerInfoCard.vue src/views/CustomerManagementView.vue src/views/CustomerManagementView.test.ts --fix` 退出0；`pnpm exec vue-tsc --noEmit` 退出0（`/tmp/erp143-types.log`）。为核对卡片操作迁移及历史地址显示，执行 `pnpm exec vitest run src/views/CustomerManagementView.test.ts -t 'card|invoice details|independent titles|deliberate discard|address|wechat'`：8通过/15未选中，退出0（`/tmp/erp143-tests.log`）；不是完整客户回归。
- 根目录 `node .local/erp143-ui.cjs`：1280×800 Chromium合成6客户，3列布局、长名称换行、多地址展开、更多菜单、编辑回填及带客户参数的商品链接通过；0页面异常、0横向文档溢出、0写请求。初次看到更多按钮采用原生样式，局部补齐32px描边按钮后复验通过；截图 `.local/erp143-customers.png`，日志 `/tmp/erp143-ui.log`。全部 API 截获，未读取或写入真实客户数据；未执行多视口矩阵。
- 本地原Vite5173读取当前源码，`/customers/info`可打开；没有重启后端、改变mysql数据或替换ERP-142运行包。已同步PJM本地完成状态，仍不提交/推送/合并/生产部署。
- `git diff --check`、新增代码及文档引用路径检查通过。完整 `pnpm quality`、客户全流程与800px/360px UI验证留到用户正式交接时，与ERP-141/142累计验收；前轮导出异步日志复核待办仍保留。当前仅本地实现及必要局部验证，未发布/未业务验收。

## ERP-142 候选评估简化与新品开发衔接（2026-12-12，本地实现）

- 用户追加要求简化候选池评估并与新品开发打通；PJM 已分配 ERP-142，允许继续使用 ERP-141 当前迭代分支和 Codex 独占写槽。分支 `fix/ERP-141-development-ui`，HEAD/基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；ERP-141 原改动保留，累计变更全部未提交，无无关修改。未请求提交、推送、合并或生产部署。
- 新候选默认简要评估：保留名称、负责人、站点，填写机会依据、开发方向和风险初判；评分、成本、详细需求/调查收进“补充资料（选填）”。无需单独开始评估或风险复核即可提交，最终审核权限、版本冲突、自审确认、锁定和追加历史保持；已记录的疑点/整改/阻断和无效授权仍阻止提交。旧详细评估在可编辑状态保存简要评估后启用简化流程，不清空原资料；已送审或已通过历史记录保持既有审核规则。
- 审核通过沿用模块公开事件创建独立开发项目，随后前端跳转；已有项目不重复创建或覆盖。目标站点/开发方向及可编辑规格、验收要求带入，完整原始文档保留于来源快照。超过目标长度/数量或不完整的明细不强行截断，在开发“来源评估”内查看并显示转入数量；参考链接保留，不自动复制竞品图片。删除开发后重建改为读取候选工作台快照。审核响应丢失时先读回当前状态，不盲目重发审核。
- 主要应用文件：后端 `launch/LaunchRules.java`、`launch/LaunchWorkspace.java`、`selection/CandidateWorkbench.java`、`development/VisualDevelopment.java`；前端 `CandidateAssessmentDialog.vue`、`schema.ts`、`CandidateWorkbenchView.vue`、`candidateWorkbench.css`，新增 `DevelopmentSource.vue` 并接入开发详情及类型；相关5个前端测试文件及 `LaunchWorkbenchTest` 覆盖本轮与累计行为。

必要定向验证（非迭代完整门禁）：

- 后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=LaunchWorkbenchTest,VisualDevelopmentTest,DevelopmentControllerTest package`：退出0，9+9+2共20项通过、0失败/错误/跳过；日志 `/tmp/erp142-backend-tests.log`。包括简要流程、权限、自审、已知风险阻断、旧完整评估、资料转入、重复创建和删除后重建。日志出现开发导出后台线程 `UnexpectedRollbackException`，对应导出/下载测试仍成功；未修改导出模块，统一门禁时须复核该异步日志，不将退出0解释为日志完全无异常。
- 前端目录执行 `pnpm exec vitest run src/components/launch/CandidateAssessmentDialog.test.ts src/components/development/DevelopmentSource.test.ts src/views/CandidateWorkbenchView.test.ts src/views/DevelopmentWorkbenchView.test.ts src/views/VisualDevelopmentView.test.ts`：初次34通过/3失败（只读提示和按钮文案断言）；修正只读提示及针对按钮的断言后，`pnpm exec vitest run src/components/launch/CandidateAssessmentDialog.test.ts src/views/CandidateWorkbenchView.test.ts` 17/17通过。未受改动影响的另20项结果复用，合计37项通过。日志 `/tmp/erp142-frontend-tests.log`、`/tmp/erp142-frontend-retest.log`。最后收紧添加按钮断言，`pnpm exec vitest run src/views/CandidateWorkbenchView.test.ts` 5/5通过（`/tmp/erp142-candidate-list-final.log`）。
- `pnpm exec vue-tsc --noEmit` 退出0。`pnpm exec eslint src/components/launch/CandidateAssessmentDialog.vue src/components/launch/schema.ts src/components/launch/CandidateAssessmentDialog.test.ts src/components/development/DevelopmentSource.vue src/components/development/DevelopmentSource.test.ts src/views/CandidateWorkbenchView.vue src/views/DevelopmentWorkbenchView.vue src/api/visualDevelopment.ts --fix` 退出0；提示修正后补跑 `pnpm exec eslint src/components/launch/CandidateAssessmentDialog.vue src/views/CandidateWorkbenchView.test.ts --fix` 退出0。
- 仓库根 `node .local/erp142-ui.cjs`：1280×800 Chromium真实组件、全部 API 截获为合成数据，编辑→保存→提交→自审确认→通过→关联开发→来源资料通过；仅有 SUBMIT/APPROVE 两次合成动作，0页面异常、0文档横向溢出。控件高度修正后同脚本复验通过，输入/单选40px；截图 `.local/erp142-assessment.png`、`erp142-editor.png`、`erp142-source.png`。没有真实业务数据写入、外部采集或付费请求，未运行完整视口矩阵。
- `git diff --check` 通过；文档引用和代码入口路径已核验。

本地运行与待办：

- 已提前同步 PJM；PJM 确认继续独占写槽、不并行操作。更新 tmux `jiugeng-mvp:backend`，运行包 `.local/releases/backend/erp142-candidate-development-20261212/backend.jar`，SHA-256 `311099a6b7354ecd9a8777cfb0865c4699c6fe185f1980e6c951f1dd32c1be7d`；上一 ERP-141 包及 `previous-run-backend.sh` 保留。115项迁移资源（102 SQL+13 Java）摘要完全一致，无数据库迁移；沿用 mysql 配置、业务库/上传文件及采集隔离。
- 启动脚本 `bash -n .local/runtime/run-backend.sh` 通过。停旧进程后在同 pane 重启，8080 `/actuator/health` 为 UP，5173 `/selection/candidates` HTTP200；进程参数仅核对并确认 mysql profile和 ERP-142 jar，未输出私有配置。Vite沿用当前源码。当前仅本地实现及定向验证，未合并、未上线、未业务验收。
- 用户正式交接时对 ERP-141/142 累计 diff 统一执行 `pnpm quality`、`./mvnw clean verify`、必要业务回归与UI矩阵，复核上述异步导出日志；当前不运行完整门禁。旧详细评估切换简要需一次显式保存，已有开发不被新来源覆盖，超长内容须在来源资料核对后整理。

## ERP-141 同轮追加：项目删除与新建精简（2026-12-12，本地未提交）

本节覆盖下节首轮“仅前端/不重启后端”的范围。用户追加要求已由PJM确认并入ERP-141，Codex保持独占写槽。仍在 `fix/ERP-141-development-ui`，基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`；累计12项文件均属本轮，全部未提交，无无关修改或暂存文件。

- 项目详情对有 `development.write` 权限的用户显示“删除项目”，支持草稿、开发中、暂停、终止、完成；确认文案说明移出列表、页面不可恢复、解除候选关联且不影响产品。上传/提交期间禁用；取消不写入，未知结果仍使用原请求核对。
- `VisualDevelopment.command` 在项目行锁内处理逻辑删除、修订递增、候选解除和追加删除历史；设计/样品/交接快照与文件保留，关联产品/SKU不删除。删除后的详情、文件和交接包入口不可访问；相同删除请求响应丢失后可安全重试，仅同一操作者与完整指纹一致才返回成功。不同请求、载荷、项目或操作者不可复用回执；过期修订返回409。
- 新建首个弹窗仅项目名称、负责人、站点；不再发送goal。详情的开发目标编辑及历史目标保持。
- 本次额外涉及后端 `development/VisualDevelopment.java`、`VisualDevelopmentTest.java`、`DevelopmentControllerTest.java`；前端延续下节文件。无迁移、生产配置或其他模块改动。

必要定向检查：后端目录 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=VisualDevelopmentTest,DevelopmentControllerTest package` 退出0，9+2=11项通过、无跳过/失败；包含各状态、旧修订/未授权、删除重试隔离、候选解除后重新建立、保留方案/样品/交接/文件和产品关联。日志 `/tmp/erp141-delete-backend.log`。前端目录 `pnpm exec vitest run src/views/DevelopmentWorkbenchView.test.ts src/views/VisualDevelopmentView.test.ts` 2文件18项通过；`pnpm exec vue-tsc --noEmit` 及`pnpm exec eslint src/views/DevelopmentWorkbenchView.vue src/views/DevelopmentWorkbenchView.test.ts src/views/VisualDevelopmentView.test.ts --fix` 通过。`git diff --check`通过。

本地更新：115项迁移资源与上一运行JAR逐字节相同，无新迁移；核实原运行profile为mysql。保留旧ERP-139包及 `.local/releases/backend/erp141-development-delete-20261212/previous-run-backend.sh`，启动器只替换JAR路径，私有env/数据/上传文件/隔离配置未改。新包 `.local/releases/backend/erp141-development-delete-20261212/backend.jar`，SHA256 `06859c56d88a18d3035f12f7f75cb6dc71e5cf88a2f92c678e222a2b50b1e9c7`。通过tmux `jiugeng-mvp:backend`停止旧进程；首次respawn时pane尚在退出，等待确认pane_dead=1后重试成功，未启动竞争实例。健康接口返回UP，并核对8080进程实际加载新包及mysql；5173返回的Vite组件包含删除入口且不含首屏目标字段。没有为验收删除本地真实项目。

待正式交接：累计前端 `pnpm quality`、后端 `./mvnw clean verify`、相关浏览器与多尺寸回归。没有提交/推送/生产发布或线上追踪。

## ERP-141 新品开发 UI 整改（2026-12-12，本地未提交）

- 用户要求先修改并更新本地。PJM 经 OpenClaw 分配 ERP-141、交还 Codex 独占写槽；基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`，分支 `fix/ERP-141-development-ui`。无本轮提交、推送或生产发布授权；当前全部未提交。
- 工作台修复搜索框被公共宽度规则压缩；项目卡片分层展示阶段、负责人、计划日与下一步，列表模式按列对齐；状态筛选、排序和视图切换统一密度与选中态。
- 详情增加当前阶段说明及资料数量，设计版本采用图片/规格验收两列；版本状态、文件分类、上传说明与编辑分组更清晰。页签具备 tablist/tab/tabpanel、方向键与 Home/End；仅切换视图，不推进业务。日期展示/默认收样日复用北京时间工具。
- 编辑框和单选统一40px，主操作/危险/禁用态明确；保留原权限、未保存保护、未知结果原请求重试。加载、无匹配、错误和历史空态区分，清除筛选不改变视图模式。上传分类与重试遵守父级 busy 禁用。
- 修改文件：`frontend/src/views/DevelopmentWorkbenchView.vue`、同目录 `DevelopmentWorkbenchView.test.ts` / `VisualDevelopmentView.test.ts`、`frontend/src/components/development/DevelopmentEditor.vue` / `DevelopmentUpload.vue`、`frontend/src/styles/visualDevelopment.css`，以及本状态、接手指南和 UI 规范。无后端、迁移、生产配置或其他任务改动。

必要定向验证（不是迭代统一验收）：

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| frontend | `pnpm exec vitest run src/views/DevelopmentWorkbenchView.test.ts src/views/VisualDevelopmentView.test.ts` | 2文件10项通过；过滤与空态、只读权限、重复提交、原请求恢复、页签切换无业务写入 |
| frontend | `pnpm exec vue-tsc --noEmit` | 通过 |
| frontend | `pnpm exec eslint src/views/DevelopmentWorkbenchView.vue src/components/development/DevelopmentEditor.vue src/components/development/DevelopmentUpload.vue src/views/VisualDevelopmentView.test.ts src/views/DevelopmentWorkbenchView.test.ts --fix` | 通过；设计布局追加后单独对工作台再次 lint 通过 |
| 仓库根目录 | `node .local/erp141-ui.cjs` | Chromium 1280×800真实组件/合成接口：卡片、列表、设计、图库、编辑检查通过；搜索宽度≥120px；6个编辑控件外框均40px；无修改保存禁用；无pageerror、无业务写请求、页面宽1280px |
| 仓库根目录 | `git diff --check` | 通过；最终文档补充后复验通过，新增交接链接与所列代码路径存在性检查通过 |

浏览器首次高度断言误把日期控件38px内部输入当作外框，修正检查目标为40px日期组件外框后通过，未修改共享日期组件。截图与只读合成脚本在忽略目录 `.local/erp141-*`，不代表真实业务验收。

PJM 已确认收到本地更新同步，记录为“非发布交接”；Codex继续独占本轮写槽，PJM不并行编辑/测试/切分支/重启，也不提交或部署。

本地更新：沿用 `jiugeng-mvp` 的5173 Vite，自动读取本轮源码；未重启后端、未清理数据或触发迁移。8080健康UP、5173 HTTP200。待用户交接时统一执行前端 `pnpm quality`、完整受影响交互回归和多尺寸（含窄屏/手机）验收，尤其长名称、多文件、样品及交接页、焦点恢复与上传失败重试。本轮没有执行后端完整门禁或生产检查。

## ERP-139 / ERP-140 已发布：最终回执（2026-12-12，PJM）

本节覆盖下方“未提交／待发布”的历史阶段描述。

- 22项文件原子提交 `903312952d0caba7adbd86d947529e9d570c0017`，15项应用指纹及清单摘要与正式交接一致。[PR #56](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/56) 五项保护检查通过并合入，应用 SHA `3aff78c1caff6de30df4dc880dc70ba9dbdee85d`。
- [精确候选预检 48974045160](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48974045160) 成功，回执候选SHA一致、`ok:true, issues:[]`。只读静态复核未发现发布阻断，未替代CI。
- [Production 48974350848](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48974350848) completed/success；实际 `Deploy through restricted SSH command` success、非skipped，12:33:50–12:36:00 UTC（20:33:50–20:36:00 CST）。12:35:50 UTC日志记录数据库备份完成及Deployment verified。
- 完整工作流6分17秒，deploy步骤2分10秒；上传83,092,917字节，transfer79.564秒、客户端elapsed119.43秒，80块、1次状态查询、0重试。Maven/pnpm缓存实际恢复。
- 发布后回执 `ok:true, issues:[]`；11项主机检查通过（备份、健康、服务、版本、锁、磁盘、目录及迁移集合等），三项供应商配置均configured；无迁移、主机工具、生产环境或预算变更。
- 独立无缓存读取 `https://erp.jiugengerp.cn/version.json` 与 `http://101.201.105.14:8081/version.json`，均HTTP200且为上述应用SHA。
- 短信 `accepted` 只代表供应商受理，不代表手机送达；未人工重复发送。回执和日志位于忽略目录 `.local/erp139140-release/`。
- 保留本地持久服务、数据与采集隔离；没有真实客户/订单写入验收，没有付费采集或额外OSS探针。业务接受与部署成功分开；本地合成浏览器验收边界仍有效。
- 本次收尾仅文档归档，不为文档main SHA重复部署应用。

## ERP-139 / ERP-140 统一验证通过，正式交接发布（2026-12-12）

用户已授权提交远端 main 并部署。分支 `feature/ERP-139-product-customer-links`，基线/HEAD `113376010b60720f648eef01a3a4145c5ee14277`，全部未提交。产品关联客户、客户订单两位小数输入累计变更通过后端 `./mvnw clean verify`（522通过、1既有外部OSS条件跳过）及前端 `pnpm quality`（192文件940项、lint/type/build通过）。Chromium三种视口9项真实组件合成检查通过；最后搜索标签布局微调后补充lint、5项测试、类型/构建及9项浏览器复验通过。

无迁移、生产配置或无关变更。正式交接消息后PJM独占写槽，负责提交/受保护合并/部署/双入口版本和最终回执；Codex不追踪线上发布。尚未声称已上线。完整文件、指纹、命令和限制见[正式交接](../../deliverables/pjm/ERP139_ERP140_RELEASE_HANDOFF_2026-12-12.md)。下方本地阶段“待统一验证”已由本节覆盖。

## ERP-140 客户订单金额输入（2026-12-11，本地未提交）

PJM 已确认并入 ERP-139 当前分支迭代，Codex 保持独占写槽。客户订单不含税单价改为保留小数输入的金额控件，失焦/保存补足2位；数据库补零值正确回显，历史未修改的高精度值保留。前端10项定向检查、类型及lint通过；本地Vite自动读取新代码，无后端/迁移/生产改动。完整验收在正式交接统一执行。详见 [ERP-140 本地记录](../../deliverables/pjm/ERP140_ORDER_UNIT_PRICE_LOCAL_2026-12-11.md)。

## ERP-139 产品关联客户（2026-12-11，本地未提交）

PJM 已分配 ERP-139 并授予 Codex 独占本地写槽。分支 `feature/ERP-139-product-customer-links`，基线 `113376010b60720f648eef01a3a4145c5ee14277`。新增产品/SKU“关联客户”页签，新 SKU 默认勾选默认客户；历史按客户商品真实关系回显，已有关系和价格不覆盖。同步创建采用产品公开事件到客户模块，事务全成或全退，重复保存不重复建档；无迁移/生产配置变更。

后端26项及后续25项定向检查通过；前端16项、类型和5文件 lint 通过。已更新本地 ERP-139 运行包，8080健康UP、5173可访问；持久数据和上一运行包保留。完整门禁与浏览器验收在用户正式交接时统一进行，当前未提交/未发布。详见 [ERP-139 本地记录](../../deliverables/pjm/ERP139_PRODUCT_CUSTOMER_LINKS_LOCAL_2026-12-11.md)。

## ERP-138 统一验证通过，正式交接发布（2026-12-09）

用户已授权提交远端 main 并上线。后端 `./mvnw clean verify`：519通过、1既有外部OSS条件跳过、0失败/错误；前端 `pnpm quality`：191文件933项通过，lint/type/build通过。Safari合成真实组件完成三种视口的针对性检查、删除反馈、客户订单号默认值及生成后附件更新核验；无业务数据写入。`git diff --check`通过。

分支 `fix/ERP-138-shipment-carton-labels`，基线/HEAD `2d8685bd59242963b564368839b23aebce9500cb`；全部未提交，16项应用文件及本轮文档均属ERP-138，无无关修改。无迁移/生产配置变更，本地持久服务保留。正式消息交接后PJM独占写槽，负责提交/受保护合并/部署/双入口版本及最终回执；Codex不追踪线上发布。详见[正式交接](../../deliverables/pjm/ERP138_RELEASE_HANDOFF_2026-12-09.md)。下方本地阶段“未授权／待统一验证”仅为历史记录；尚未声称已合并或上线。

## ERP-138 首页日期对齐与外箱标签管理（2026-12-09，本地实现）


### 同轮追加：重新生成替换附件、客户订单号（2026-12-09）

- 重新生成时，在同一事务中替换当前发货/客户商品的旧自动生成外箱附件；通过历史导出ID派生的确定性附件ID识别，不按文件名猜测，不误删手动上传文件。导出历史PDF保留，新内容可直接从列表打印，旧请求重试不恢复旧附件。
- 合同号读取 OrderFulfillment 公开边界 `customerOrderReference`，取客户订单当前 `externalNumber`（旧记录兼容 `contractNumber`），不使用系统 `orderNumber`。历史导出曾带入相同系统订单号时清空该默认值；前端当前客户订单号优先，仍允许手动修改。
- 必要定向检查：`./mvnw -Dtest=LabelControllerTest,LabelFileNameTest package` 11项通过；`pnpm exec vitest run src/components/CartonLabelExport.test.ts` 9项通过；`pnpm exec vue-tsc --noEmit`、相关2文件eslint通过。曾有1项文案断言随提示调整更新后通过，无剩余失败。
- 本地运行包更新为 `.local/releases/backend/erp138-carton-replacement-20261209/backend.jar`；保留上一包和启动脚本，无迁移。完整门禁及UI验收仍在正式交接统一做，未提交/未发布。

- PJM 已分配 ERP-138、授予 Codex 独占写槽；基线 `2d8685bd59242963b564368839b23aebce9500cb`，分支 `fix/ERP-138-shipment-carton-labels`。全部未提交，本轮未获发布指令，不推送、不部署。
- 首页今日/待发货合并计划日期改为垂直居中。新生成的逐发货外箱附件及单商品导出下载名称为 `MM-dd-数量单位-产品名称-外箱标_100x100.pdf`，日期取发货计划日期、名称取生成快照，数量不补无意义小数，SET 显示套；清理文件名非法字符并限制长度。多商品合并 PDF 保留批量文件名，各商品关联附件分别命名，既存附件不批量改名。
- 今日发货管理每个外箱标签旁增加红色删除入口，复用确认弹窗，确认及请求期间防重复点击；成功反馈并刷新同发货附件，失败保留列表。后端沿用 shipments.manage 权限、ACTIVE 状态锁及发货/产品/SKU/客户商品/文件类型匹配检查，删除追加审计。只移除该附件关联，其他标签及不可变生成历史保留；不扩展为对象存储清理。
- 定向验证：前端 `pnpm exec vitest run src/components/ShipmentFiles.test.ts src/components/CartonLabelExport.test.ts` 2 文件16项通过；`pnpm exec vue-tsc --noEmit` 通过；7个变动前端文件 `pnpm exec eslint ... --max-warnings=0` 通过。后端 `./mvnw -Dtest=LabelControllerTest,LabelFileNameTest test` 11项通过；文件名补充200字符边界后 `./mvnw -Dtest=LabelFileNameTest package` 2项通过并打包。没有迁移/生产配置变更。
- 本地运行包更新至 `.local/releases/backend/erp138-shipment-carton-labels-20261209/backend.jar`，旧运行包及启动器副本保留，MySQL 数据及本地对象存储隔离配置保持。健康检查与前端 HTTP200 见本轮记录。
- 待本轮用户要求正式交接时统一执行受影响完整门禁、浏览器/UI验收；当前未声称完整回归、业务验收或已上线。详见 `deliverables/pjm/ERP138_LOCAL_2026-12-09.md`。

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

## ERP-132～137 正式发布交接（2026-12-09）

用户已授权统一测试后提交main并上线。后端clean verify：517项，516通过/1既有OSS专用探测跳过；前端quality：191文件928项通过，lint/typecheck/build通过。Safari真实组件合成数据三尺寸检查及生成→文件即时更新→PDF预览→系统打印窗口通过；未写业务数据，未触发付费采集。`git diff --check`通过；6份Markdown的227个本地链接检查0缺失。完整UI范围和未验证边界见正式交接，不扩大为生产/Chrome/物理打印验收。

分支`fix/ERP-132-133-files-monitor-images`，基线`85d13ba2422f36afaa8940e4050d2a90034a0147`，当前全部未提交，无无关修改。没有新迁移/生产配置变更，保留现有Apify预算和public来源。本地ERP137后端及Vite继续运行。详见[正式交接](../../deliverables/pjm/ERP132_137_RELEASE_HANDOFF_2026-12-09.md)。下方待统一验证文字为历史阶段记录，生产成功须由PJM另记。

## ERP-136 / ERP-137 客户地址与外箱标签（2026-12-09，本地未发布）

PJM确认并入ERP-132–135本地迭代，分支/基线和Codex独占写槽不变。地址移除按钮修正；客户订单内可新增地址并保存选用；外箱标自动带出发货安排收货人、地点简称及合同/订单号，确认生成后每条发货记录分别关联对应PDF并刷新文件列表，可复用预览打印。旧历史不自动回填。

当前本地运行包 `.local/releases/backend/erp137-address-carton-label-20261209/backend.jar`，8080 health UP、5173 HTTP200；旧包/启动脚本已保留，数据库与私有配置保持。

前端定向29项、类型/ESLint通过；后端定向11项（含模块边界）通过，package成功。Safari本地地址布局及嵌套弹窗只读检查通过；完整门禁、多尺寸及实际打印验收待交接。无迁移、无生产/付费采集操作；全部未提交。文件、命令及边界见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md#erp-136--erp-137-同轮追加2026-12-09)。

## ERP-134 / ERP-135 首页日期合并与监控多图（2026-12-09，本地未发布）

PJM确认并入当前ERP-132/133迭代，Codex继续独占写槽，分支 `fix/ERP-132-133-files-monitor-images`、基线 `85d13ba2422f36afaa8940e4050d2a90034a0147`。首页同订单同日期合并、逐项操作保持；产品监控保存全部有效图并展示图库/张数/切图，接入受控图片权限和历史变化。旧记录仅首图，完整图库等待下次正常采集；本次未触发付费任务或修改预算。

本地新包 `.local/releases/backend/erp135-monitor-gallery-20261209/backend.jar` 已运行，后端health UP、Vite5173 HTTP200，旧包/启动脚本保留。前端定向6文件25项、类型检查/修改文件ESLint通过；后端定向28项通过及package成功。全门禁和多尺寸UI验收待交接，未提交/推送/发布。详细命令及边界见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md#erp-134--erp-135-同轮追加2026-12-09)。

## ERP-132 / ERP-133 文件状态与监控图片（2026-12-08，本地未发布）

本地运行包已更新为 `.local/releases/backend/erp133-monitor-images-20261208/backend.jar`，后端 health UP、Vite5173 HTTP200；旧包/启动脚本保留，无迁移。

PJM授权Codex独占写槽，分支 `fix/ERP-132-133-files-monitor-images`，基线 `85d13ba2422f36afaa8940e4050d2a90034a0147`。已上传发货文件名绿色加粗，空状态不变。线上只读排查确认Apify有主图，6个监控镜像尚未生成；数据库SYSTEM时间比应用JDBC UTC快8小时，DB默认首次调度时间导致延迟。修复显式时间写入及未启动镜像恢复，不改业务时间/失败退避/活动租约/监控预算，无生产写入或付费抓取。

图片链路17项定向测试通过，补充Apify主图断言后5项通过；完整门禁及UI统一验收待用户请求交接。未提交/未上线，线上恢复待发布后验证。详见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md)。

## ERP-129/130/131 已发布（2026-12-08）

当前结论为实际部署成功，下方未提交/待发布段落仅为阶段历史。

- 功能提交 `a69a1a882504022d28c37768036f131838572501`，受保护 [PR #51](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/51) 五项检查通过并合入。应用SHA `5c2855719c8adcd913d73319bd603a2af6e383c6`。
- [Production 48009055708](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48009055708) success；实际Deploy through restricted SSH command成功（07:19:20–07:21:39 UTC，即15:19:20–15:21:39 CST），不是skipped。工作流创建至结束6分18秒、deploy步骤2分19秒；客户端elapsed127.412秒、transfer86.74秒、statusQueries1、retries0，不将不同计时口径混用。
- 精确候选与上传前预检通过；发布后result `ok:true, issues:[]`，双入口校验通过。PJM再次以随机查询参数独立读取HTTPS域名和IP8081/version.json，均HTTP200且等于应用SHA。
- 快递100、Apify、amazon_public均configured，发布后检查包含文件/进程匹配。本次未改生产env/工具/凭据、未新增迁移；保留此前daily US$3、product US$0.03及public来源设置。预检合法上限不替代新的精确数值直查，本次未另用管理通道打印四项实际值。
- 成功短信accepted，仅代表供应商受理，不代表手机送达；未人工重发。回执位于Git忽略目录 `.local/erp129131-rollout/receipts/`，不提交运行环境或业务数据。
- 自动CI及本地完整门禁通过；本地Safari合成PDF/PNG预览打印已验证。生产已登录真实发货数据的四入口预览/打印、Chrome原生打印及物理打印机尚未独立验收，不扩大结论。没有写生产业务数据进行测试。
- 仅文档归档不触发额外Production或短信。本地持久服务、数据库、上传文件和采集隔离均未改动。

## ERP-129/130/131 正式发布交接（2026-12-08）

用户已授权“发布到线上”。累计后端 clean verify：508通过/1既有OSS专用探测跳过；前端 quality：906项通过；Safari合成PDF/PNG预览与系统打印窗口验证通过，补修文件名左对齐后ESLint/build通过。临时Vite验收入口及浏览器标签已清理，无业务数据写入；Chrome原生打印/物理打印机未验，详见边界说明。

分支 `fix/ERP-129-homepage-periodic-refresh`，基线 `00e7238c30140ccdfc4d7f8965d965ad9f49f094`，累计改动全部未提交、无无关文件。PJM接管提交、受保护合并main、部署和最终回执；不新增生产配置/迁移，保留现有产品监控US$3及上新public配置。Codex未触发线上发布。完整文件清单、命令、结果与风险见[发布交接](../../deliverables/pjm/ERP129_131_RELEASE_HANDOFF_2026-12-08.md)。下方待统一验证段落为历史阶段记录。

## ERP-131 首页发货按创建时间倒序（2026-12-08，本地实现及服务更新）

PJM 已将 ERP-131 并入 ERP-129/130 同轮本地迭代；Codex 继续独占写槽，分支 `fix/ERP-129-homepage-periodic-refresh`、基线 `00e7238c30140ccdfc4d7f8965d965ad9f49f094`。工作区全部为本轮未提交修改，未提交/推送/发布。

- 原因：首页 `DashboardRepository.homeToday/homePendingShipments` 分别按最晚发货时间、计划发货日期排序，与待发货管理页的创建时间倒序不一致。两条首页 SQL 改为 `ORDER BY created_at DESC,id LIMIT 10`；先排序后截取，创建时间相同以 ID 稳定排序。原状态/日期筛选、总数及截断提示不变；未改管理页其他排序。
- `DashboardControllerTest.homeShipmentsUseCreationTimeBeforeLimitingWithStableTies` 覆盖两类各11条记录，创建时间与发货/更新时间反向、最新10条截取、总数/截断标志及同时间稳定顺序。后端目录执行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q '-Dtest=DashboardControllerTest#homeShipmentsUseCreationTimeBeforeLimitingWithStableTies' package`：退出0，1项通过，无失败/错误/跳过；首次运行发现测试夹具的今日最晚时间跨日，修正夹具后重跑通过。日志 `/tmp/erp131-home-sort-build.log`。不代表全量门禁通过。
- 本地运行包更新为 `.local/releases/backend/erp131-home-created-sort-20261208/backend.jar`，SHA256 `dd2e8b51624c8af4c92aa30fd53853adf5a70ee588b9a6635aefc5ee8c88e5ba`；旧 ERP-127/128 包保留，原启动脚本备份为同目录 `run-backend.before.sh`。在既有 `jiugeng-mvp:0.0` 优雅停止后重启，保留 MySQL、私有配置、采集隔离和上传文件；无新增迁移，启动显示 No migration necessary。运行进程确认新包路径/mysql，GET `/actuator/health` 为 UP，Vite5173 HTTP200。
- `git diff --check` 通过；待本轮用户请求交接时统一执行后端 `./mvnw clean verify`、前端 `pnpm quality` 和累计界面验收。没有生产部署操作。

## ERP-130 发货文件合并展示与预览打印（2026-12-08，本地实现，待统一验收）

PJM 将 ERP-130 并入 ERP-129 同轮迭代，Codex 继续独占写槽；沿用 `fix/ERP-129-homepage-periodic-refresh`、基线 `00e7238c30140ccdfc4d7f8965d965ad9f49f094`，未切换分支。所有改动未提交、未发布；没有生产操作。

- 今日发货、待发货管理及首页对应列表统一“标签 / 说明书”单元格，共用 `ShipmentDocuments.vue`，三类文件纵向紧凑排列，文件名蓝字可点击。管理页补齐待发货文件及说明书入口；今日发货原上传条件保持，其他入口只读。管理页读取说明书可使用已停用产品的现有档案，但新增发货的产品选择仍过滤已停用项。
- `ShipmentFiles.vue`、`ShipmentManuals.vue` 默认打开 `ShipmentDocumentPreview.vue`：通过原下载端点鉴权取 Blob，不暴露凭据或外部文档服务；点击后才读取原文件。PDF/PNG/JPG/TXT 使用安全限定格式预览及打印，保留新窗口打开和下载。ZPL 明示使用标签打印软件；Office 等不支持格式保留原文件下载，不将指令文本当标签打印。
- 加载失败可重试，加载完成前不能打印；重复点击不重复打开；切换记录/关闭取消在途请求、忽略迟到响应并释放对象 URL。说明书仍精确绑定 SKU，不猜测历史父体记录的文件。后端接口、权限及数据库无变更。
- 定向检查（均在 `frontend`）：`pnpm exec vitest run src/components/ShipmentDocumentPreview.test.ts src/components/ShipmentFiles.test.ts src/components/ShipmentDocuments.test.ts src/components/DashboardShipmentRow.test.ts`：4 文件、13 测试通过。`pnpm exec vue-tsc --noEmit`：通过（先修正新增测试的 DOMWrapper 类型错误，再通过）。`pnpm exec eslint src/api/catalog.ts src/api/dashboard.ts src/components/ShipmentDocumentPreview.vue src/components/ShipmentDocumentPreview.test.ts src/components/ShipmentDocuments.vue src/components/ShipmentDocuments.test.ts src/components/ShipmentFiles.vue src/components/ShipmentFiles.test.ts src/components/ShipmentManuals.vue src/components/DashboardShipmentRow.vue src/components/DashboardShipmentRow.test.ts src/views/DashboardMaintenanceView.vue --max-warnings=0`：通过。`git diff --check`：通过。
- 待用户正式交接时统一执行 `pnpm quality`、首页/管理页完整受影响回归，以及桌面/窄屏长文件名布局、真实 PDF/图片在 Safari/Chrome 中预览及打印验证。单测中的打印调用为模拟，不代表物理打印机或浏览器 PDF 插件验收；浏览器原生打印支持差异可通过“新窗口打开”兜底。

## ERP-129 首页取消定时刷新（2026-12-08，本地实现，待统一验证）

PJM 已授予 Codex 独占本地写槽；分支 `fix/ERP-129-homepage-periodic-refresh`，基线 `00e7238c30140ccdfc4d7f8965d965ad9f49f094`，开始时工作区干净。移除 `frontend/src/views/DashboardView.vue` 中每60秒刷新首页四个页签的定时器及清理代码；首次加载、手动刷新、窗口重新获得焦点时的既有刷新、采购页签切换/搜索/分页、发货和收货成功后的刷新保持。未改后端采集调度或生产配置。

`frontend/src/views/DashboardFormalView.test.ts` 补充四页签各停留两分钟不增加列表请求、手动刷新仍更新列表的行为回归。`git diff --check` 通过；Python urllib 绕过代理 GET `http://127.0.0.1:5173/src/views/DashboardView.vue` 返回200，响应源码已无 `refreshTimer` 和 `60_000`。按迭代验证约定，本次不运行全量门禁或浏览器矩阵；新增回归、既有首页发货/采购收货回归及前端完整门禁待用户请求交接时合并验证。修改全部未提交、未发布；本地 Vite 使用当前源码。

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

## ERP-127/128 正式发布交接（2026-12-08）

用户已授权提交远端main并部署，包含每日US$3及上新网页采集配置。累计后端clean verify通过（507通过/1专用OSS探测跳过）、前端quality通过（898项）、全发布工具64项通过；补修运单390宽度溢出，最终ESLint/build通过。29项均为本任务未提交修改，无无关文件；分支/基线不变。PJM接管提交、合并、发布及最终回执，Codex不跟踪线上发布。

必须先升级审定10项主机工具，再供应Apify=true/daily=3/product=0.03/public=true，随新应用一次激活，不能扩大预算后重启旧应用；上线核对实际进程值及产品/上新来源，回滚同步恢复旧配置。完整命令、文件清单、风险和操作顺序见[正式交接](../../deliverables/pjm/ERP127_128_TRACKING_MONITORING_LOCAL_2026-12-08.md#正式发布交接2026-12-08-1129-cst)。生产尚未由本交接核实，以下本地待验证/待授权段落为阶段历史。

## ERP-127/128 物流识别与产品监控预算（2026-12-08，本地未发布）

PJM 指派 Codex 独占写槽，分支 `feature/ERP-127-128-tracking-monitoring`，基线 `878c1400ead7973d93e80d29d7f6c05bcaedba77`；全部未提交。已修复壹米滴答/安能别名、管理运单自动识别及按单号查询；Apify仅用于产品监控，上新/新品详情恢复public，旧任务来源切换保留历史并隔离过期任务。用户确认daily US$3、单次US$0.03、不自动充值；生产当前仍daily1/public关闭，未修改线上。

真实只读调查发现预留0.98而供应商运行计费约0.3736，上新占预留0.74，不能解释为账号余额为零。新发布policy要求Apify/public均启用，主机预检同步支持3并检查public文件/进程值；须先安装审定工具和供应配置，不能直接沿用旧预检。后端61项、前端28项、工具43项定向回归通过；本地服务已更新health UP，采集仍关闭避免双环境扣费；完整迭代门禁待正式交接。[实施、证据、精确命令及发布顺序](../../deliverables/pjm/ERP127_128_TRACKING_MONITORING_LOCAL_2026-12-08.md)。

## ERP-122–126 发布及 Apify 启用闭环（2026-12-08）

当前应用已上线并启用生产 Apify；下方“未提交／待安装／待发布／pending_activation”等段落仅为阶段历史，以本节为准。

- 累计 [PR #47](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/47) 已合入；应用与双公网入口版本均为 `9399ad09f8091be46ed6c9ff7e66952b7ee7ef46`。
- [Production 47971059537](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47971059537) completed/success，实际 Deploy through restricted SSH command 成功（02:32:17–02:34:26 UTC）。release result `ok:true, issues:[]`，备份、健康、迁移检查全通过，V115存在；HTTPS与IP8081启用后独立复核均HTTP200同SHA。
- 上传83,054,266字节，transfer78.901秒，发布客户端elapsed117.48秒；80块、1次状态查询、0次重试。上述不是整个工作流总耗时；缓存命中本次未单独核验，不据此推断。短信accepted仅表示供应商受理，不表示手机送达；未重复发送。
- 主机十工具已受控安装、候选新CLI及Production预检通过。生产供应商配置存在性、格式及运行加载均有检查，不代表每次外部API必定成功。
- Apify云助手 `t-bj075fcll1faqkg` 于10:39:39–10:40:07 CST完成（回执27秒、Exit0），持部署锁且无receiver活动；V115及新host_checks/assess先通过。备份 `/srv/jiugeng/recovery/erp125-activate-20261208T023940Z/backend.env.before`；仅开关false变true，其他env字节不变、root0600，受控重启一次。原产物保留 `/srv/jiugeng/releases/9399ad09f8091be46ed6c9ff7e66952b7ee7ef46`。
- 运行进程enabled=true，每日US$1、商品US$0.03、店铺US$0.50、3页；新检查ok=true，11项checks全true，apify/kuaidi100均configured，ACTIVATION_OK。生产UTC12/8预算启用前后均0.0000/0条，未手动发起付费抓取。本地保持disabled，当日预算0，历史7条均SUCCEEDED，不跨日结转12/7预算；免费额度耗尽停止，不充值。
- 脱敏证据仅留本地忽略目录：`.local/erp126-rollout/production-receipts/`、`.local/erp126-rollout/apify-activation-output.txt`。凭据、号码、配置全文不入Git。启用验证不冒称生产真实抓取或物流真实轨迹验收，仍受每日预算及已有业务验收边界约束。
- 本轮最后只归档文档，不修改应用，不为文档SHA重发Production或短信。主机操作槽已明确交还PJM，后续本地开发写槽另行协调。

## ERP-126 获准发布并完成统一门禁（2026-12-08）

用户授权上线。分支 `feature/ERP-126-provider-config-contract`，基线 `b5dba64a4a44c4bb22c6db00ad72f9137c098b9c`，13个本任务文件未提交；完整发布工具测试62项通过，shell语法/actionlint/diff检查通过，应用和工作流未改。PJM接管提交/合并/发布；Codex在另行独占主机槽内协助安装10项审定工具，安装及新CLI候选预检均尚未执行，不能提前合并或沿用旧预检结论。见[发布交接追加](../../deliverables/pjm/ERP126_PROVIDER_CONFIG_CONTRACT_LOCAL_2026-12-08.md#正式发布交接2026-12-08)。下方本地待授权/待全工具门禁为历史阶段。

## ERP-126 配置契约与前置检查（2026-12-08，本地未发布）

PJM指派独立任务并授予本地写槽：`feature/ERP-126-provider-config-contract` / 基线 `b5dba64a4a44c4bb22c6db00ad72f9137c098b9c`，工作区从干净状态开始，全部未提交，不并入当前ERP-122/125发布。现有预检缺少供应商配置维度，本轮增加随SHA/发布包携带的非敏感policy，缺项/非法值/文件安全/外部覆盖检查，发布后核对实际进程加载，显式输出待启用状态。无生产修改、重启或付费请求；新增主机辅助文件需未来受控安装，旧预检绿色不代表已覆盖新能力。

受影响工具测试41项通过（provider9、release_checks18、release_efficiency14），`git diff --check`和新增文档链接路径通过。应用未改，累计完整工具门禁和生产安装/预检待正式交接；当前不宣称已部署或从此不会失败。文件清单、确切命令、首次升级顺序及限制见[ERP-126本地记录](../../deliverables/pjm/ERP126_PROVIDER_CONFIG_CONTRACT_LOCAL_2026-12-08.md)。

## ERP-124/125 生产配置阻塞解除（2026-12-08，Codex协助）

用户授权协助处理发布阻塞，PJM授予独占配置槽并暂停提交/合并/主机操作。分支 `feature/ERP-122-shipment-supplier-ui`，候选提交 `5ee437e9c993a4f582eaf650df8699fcb1eafd1c`，PR #46尚未合并。阻塞为生产缺少供应商凭据及先前外部Spring配置建议不兼容现有预检；不是已执行部署后的应用故障。PJM已将生产说明改为供应商专用环境变量，配置前候选预检 `47874985671` 返回 `ok:true, issues:[]`，CI `47874993844` 五项通过。

2026-12-08 09:46:53–55（北京时间），通过已登录阿里云云助手，在现有部署锁内备份并原子更新 `/etc/jiugeng/backend.env`，仅新增快递100与Apify专用变量；未增加外部Spring/JVM覆盖。传输使用服务器临时证书加密，凭据未写入仓库或输出。配置/备份均root所有、0600；原有非供应商配置逐行比较一致。备份保留于 `/srv/jiugeng/recovery/erp125-provider-20261208/backend.env.before`。云助手执行 `t-bj075f7w5m2kl4w` ExitCode 0；输出 `CONFIG_INSTALLED=OK NON_PROVIDER_SETTINGS_UNCHANGED=true`，三项凭据均仅验证present。

非敏感参数：Apify `enabled=false`，每日US$1，商品单次US$0.03、店铺单次US$0.50、店铺3页。执行 `systemctl is-active jiugeng mysql caddy` 均active；`curl --noproxy '*' --max-time 5 -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。本步骤无重启、迁移或收费调用，主机工具未变。当前UTC日已为12月8日；本地继续禁用，12月7日预算不跨日结转。

本条仅解除部署前配置缺失，不声明新功能上线。PJM接管后需复核预检、合并部署并确认V115成功；随后协调管理员在锁内启用生产Apify、重启并验证实际配置/预算台账，最终回执应区分部署成功与监控启用。此条由PJM接管归档；仅文档改动，复用应用CI证据，`git diff --check`通过，无其他未提交文件。

## ERP-122/125 配置兼容修正（2026-12-08，PJM接管）

PJM依据用户再次明确要求接管本轮累计发布。原交接建议的 `SPRING_CONFIG_ADDITIONAL_LOCATION` 被现有存储备份预检拒绝；已改生产说明和示例为供应商专用 `ERP_*` 环境变量，不放宽主机规则、不修改应用配置摘要。新增 `ProviderEnvironmentTest` 实际实例化两家供应商组件，验证凭据、开关及全部预算/分页值（使用非默认值避免假通过），禁用开关也验证通过；无网络请求。命令：后端 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./mvnw -q -Dtest=ProviderEnvironmentTest test`，退出0。

现有前后端完整门禁证据继续有效（本轮未修改应用实现）；新增测试纳入远端CI。主机规则回归增补供应商环境放行及外部Spring配置拒绝。生产配置尚未供应：本会话无浏览器/CUA工具、无共享管理终端，现有SSH只有受限发布通道，旧root bootstrap私钥不存在。不得将本地绑定成功冒称生产配置已生效。生产管理员通道恢复前不合并触发部署，不绕过预检。候选提交/PR及预检进度另记。

<a id="erp-122-125-release-handoff"></a>

## ERP-122/123/124/125 正式发布交接（2026-12-07）

用户已明确授权提交远端 main 并部署。分支 `feature/ERP-122-shipment-supplier-ui`，基线 `2871502fea906b59d71ba9cee87737d9aaa142bc`，累计修改全部未提交；PJM 已确认范围，正式交接后接管提交、合并、部署及最终回执，Codex 不跟踪线上发布。

统一检查：后端 `./mvnw clean verify` 497项/0失败0错误/1既有OSS探针跳过；前端 `pnpm quality` 184文件887项及lint/类型/构建通过；Playwright 20/20（含物流弹窗1280/800/360）。复用未变化发布工具52项、actionlint/shell语法通过结果。SVG格式告警已修复，全量前端随后重跑通过。完整命令、文件清单、范围及限制见[正式交接](../../deliverables/pjm/ERP122_125_RELEASE_HANDOFF_2026-12-07.md)。

本地Apify已禁用并重启后端health UP，以避免本地/线上共用账户重复预算；原结果、数据库和附件保留。2026-12-07 UTC已预留US$1.0000，生产同日启用前须按运维说明承接预算；跨UTC日且本地保持关闭则不需结转旧日。生产私有配置、V115备份和预算切换由PJM负责，免费用尽停止且不充值。未合并/未部署/未业务验收，不能将本条当上线声明。下方旧段落的“未获发布授权/统一门禁待执行/本地继续抓取”均为历史阶段。

<a id="erp-124-125-local"></a>

## ERP-124/125 物流查询与 Apify 监控（2026-12-07，本地）

PJM 已指派两项任务并允许与 ERP-122/123 累计迭代同分支继续，Codex 独占写槽；基线 `2871502fea906b59d71ba9cee87737d9aaa142bc`，全部未提交。采购列表运单号点击物流弹窗、首页备注后物流列已实现并通过本地浏览器验证；快递100真实请求返回暂无轨迹，成功时间线尚缺真实样本。上新/产品监控接入 Apify，受限专用令牌及本地配置已就绪，真实商品/店铺抓取和本地队列入库通过；用户确认本地每日 US$1、不充值，已将联调预留计入台账。预算保护、运行号复用、部分更新保留旧值、店铺窗口不判断下架、跨来源商品去重已实现。

22 项后端、27 项前端定向测试、类型检查和 eslint 通过；全量应用门禁及视口矩阵待用户迭代交接。V115 前本地数据库已备份，新 JAR 健康检查 UP；原数据/附件和此前22个改动文件保留。当前31个店铺无法在 US$1/日预算下保证全部每日更新，额度不足有明确提示。未提交/推送/合并/部署；生产供应商配置须由 PJM 在未来授权发布时单独配置。完整文件归属、命令、运行包摘要及待验边界见[ERP-124/125 实施记录](../../deliverables/pjm/ERP124_125_INTEGRATIONS_LOCAL_2026-12-07.md)。

<a id="erp-123-local"></a>

## ERP-123 发布效率与结果闭环（2026-12-07，本地实现）

PJM 已确认 ERP-123 并入 ERP-122 本轮，Codex 独占写槽；保留此前 11 个脏文件，仍在 `feature/ERP-122-shipment-supplier-ui` / `2871502fea906b59d71ba9cee87737d9aaa142bc`。本轮没有提交/发布授权，全部未提交。实现：上传复用 SSH、正常只查一次偏移并保留断线续传；Production Maven/pnpm 缓存及三组独立门禁并行，同 SHA/run/attempt 逐文件校验后组装；独立完成回执区分流程结论、实际部署、双入口版本和短信状态。PJM 已接受所有终态补最终结果、远程等待不占本地写槽，归档另行协调。

52 项发布工具测试、actionlint、shell 语法、文档路径及 diff 检查通过；9 个主机工具与 HEAD 一致，无服务器安装或重启需求。尚未跑远端流程或实测吞吐，不承诺具体提速。跨 PR/main CI 构建包复用暂缓，完整门禁保留。完整文件/命令/边界见[ERP-123 本地实施记录](../../deliverables/pjm/ERP123_RELEASE_EFFICIENCY_LOCAL_2026-12-07.md)。ERP-122 累计应用全量门禁及 UI 验收仍待用户请求正式交接时执行。

<a id="erp-122-local"></a>

## ERP-122 供应商与待发货排序、首页今日发货（2026-12-07，本地待统一验收）

用户追加按钮样式调整（同轮）：首页“今日发货”最终按用户追加要求对齐待接收“确认收货”样式：32px绿色底白字、5px/10px内边距、4px圆角、13px文字，保留16px发货图标（替代上轮浅蓝样式），保持紧凑间距、清晰悬停/键盘焦点/禁用状态。修复行操作 td 误用 `.shipment-home-actions`（全局 display:flex 工具栏类），改独立单元格类恢复表格垂直居中。只改样式/装饰，不改转入逻辑；Vite 当前源码热更新，未重启后端。`git diff --check`通过；本次未追加测试或重跑完整门禁，视觉验收留待用户本地确认及迭代交接。下方13项定向结果覆盖此前未改变的业务逻辑。

PJM 已明确授予 Codex 本地独占写槽，并承诺 ERP-121 后续仅远程核验、不编辑/切分支/测试/重启共享环境。当前分支 `feature/ERP-122-shipment-supplier-ui`，基线 `2871502fea906b59d71ba9cee87737d9aaa142bc`；本轮全部未提交，未获本轮发布授权。后续会话必须重新核对写槽与工作区，不能把本段当作永久授权。

- 供应商列表和待发货管理改为后端 `created_at DESC,id` 排序，最新创建在前、同时间以 ID 稳定排序，跨页及筛选保持该顺序；更新旧记录不改变创建顺序。首页待发货原日期优先排序保持不变。
- 首页待发货增加白底蓝字“今日发货”行操作，沿用 `dashboard.shipments.manage` 权限及既有 transfer-to-today 接口；历史未绑定客户商品的记录禁用并提示补选。确认框显示品名、客户、数量、箱数、备注，按原数据转入今天的安排，不确认出库。
- 提交期间锁定按钮与关闭；失败保留原请求内容和幂等键重试；成功提示并立即移除待发货缓存行。随后列表刷新失败仍保留成功反馈，避免误认为需要再次执行。确认框打开/提交期间暂停首页自动刷新。

涉及文件：后端 `dashboard/DashboardRepository.java`、`supplier/SupplierRepository.java` 及各自 `ControllerTest`；前端 `views/DashboardView.vue`、`components/DashboardShipmentRow.vue`、`api/dashboard.ts`、`views/ShipmentDispatch.test.ts`。没有数据库迁移、权限模型或库存逻辑变更。文档同步本状态、接手指南及交付物总账；最终 `git status --short` 仅本轮改动，无其他任务文件。

局部验证（2026-12-07；尚未到用户要求交接的完整门禁节点）：

- `frontend`：`pnpm exec vitest run src/views/ShipmentDispatch.test.ts`，11/11 通过，覆盖新增确认/取消、连点、同键重试、刷新失败保留成功、权限与旧记录保护，以及原发货/统计回归。首次运行缺少 jsdom 原生 dialog 桩，补齐后通过。
- `frontend`：`pnpm exec eslint src/views/DashboardView.vue src/components/DashboardShipmentRow.vue src/views/ShipmentDispatch.test.ts src/api/dashboard.ts --max-warnings=0`，通过；`pnpm typecheck`，通过。首次类型检查发现请求键默认值被推断成 UUID 模板类型，明确为 string 后通过。
- `deliverables/backend/sprint-0/jiugeng-erp-backend`：`./mvnw -q '-Dtest=SupplierControllerTest#supplierPagesUseCreationTimeDescendingRatherThanNameOrUpdateTime,DashboardControllerTest#pendingManagementPagesUseCreationTimeDescendingRatherThanPlannedDateOrUpdateTime' package`，2/2 通过且 JAR 打包成功。测试用逆序名称/计划日期、反向更新时间及每页一条验证服务端排序；首次供应商测试缺少合法联系字段，补合成微信号后通过。
- 仓库根目录：`git diff --check`，通过；新增文档路径检查通过。完整 `pnpm quality` / `./mvnw clean verify`、浏览器多视口及业务验收待用户要求交接时统一执行，未宣称全量验证完成。

本地运行：原 tmux `jiugeng-mvp` 后端 8080 已切至 `.local/releases/backend/erp122-shipment-supplier-20261207/backend.jar`，SHA-256 `5caefe2d1ca8f0edc02aea452149d7db4311332a6e024f3bd11df00cb85975df`；进程命令核实 mysql profile 与该路径。新旧 JAR 的 114 项迁移资源名称及内容摘要完全一致，不新增迁移；旧 ERP120 JAR 保留，旧启动脚本备份在新包目录 `run-backend.previous.sh`，原运行配置、数据库和附件保留。

`curl --noproxy '*' --max-time 3 -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`；前端 `http://127.0.0.1:5173` 返回 HTTP 200、Vite 使用当前源码。首次 Python urllib 轮询未取得成功，随后上述绕过代理的 curl 与实际进程核验通过；不把初次探针超时当作服务启动失败。本轮未提交/推送/合并/发布，PJM 尚未独立验收。

## ERP-121 发布可靠性与短信通知（2026-12-07）

用户已授权测试后交PJM合入main并部署。分支 `feature/ERP-121-release-preflight-notification`，基线 `f5fcb59ed9276b25cfa4758d6955671c77a43f0b`；当前未提交。自动预检、真实版本联合校验、同SHA避免重复激活、成功短信及异常隔离已实现。36项发布工具测试、actionlint/shellcheck/语法检查通过；未改应用代码，完整应用门禁由Production运行。

经PJM逐次只读复核，主机工具已锁内备份安装，实际受限SSH预检11项全通过、9工具摘要匹配、101 SQL＋13 Java＝114迁移完全匹配。原线上应用SHA未变，未重启业务服务。专用短信角色及root-only配置已就绪，IMDSv2临时凭据校验成功；尚未发送短信。**这不是ERP-121已合并/部署声明**。最终提交及发布仍由PJM；正式交接后释放独占槽。详见[ERP-121交接](../../deliverables/pjm/ERP121_RELEASE_RELIABILITY_2026-12-07.md)及[生产流程](../../infra/production/README.md#erp-121-preflight-verification-and-notification)。以下历史状态不覆盖本节。

## DEL-063 实际应用发布成功（2026-12-07）

[PR #42](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/42) 已受保护合入，应用main及线上版本均为 `1fb378ccf4d7deecb7111f09420d407931e5bb86`；[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853037) 和 [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853062) success。实际Deploy through restricted SSH command成功非skipped，10:54:42–11:04:13 UTC（18:54:42–19:04:13 CST）。83,018,256字节于11:03:33 UTC提交完成；11:04:13 UTC日志返回Database backup completed及Deployment verified。该时间为CI收到缓冲日志的时间，不冒称数据库备份独立现场精确时间。

PJM独立无缓存参数读取ERP HTTPS及IP8081/version.json，均HTTP200且匹配应用SHA，ERP首页200。接收器成功条件包括后端health UP及4173版本匹配。协助会话已独立确认同一Production实际deploy成功、完整上传及数据库备份完成日志，并复核HTTPS/IP8081版本均匹配。随后原生CUA读取返回cgWindowNotFound，已请求恢复窗口但尚无回执；因此上线后Flyway112–114、备份timer和主机错误计数尚无独立直查，不得写成已验证。登录后的图片/文件及FBA/采购业务验收亦未补齐。当前迁移仅具备精确构建和服务启动校验间接证据，未执行真实业务CRUD、生产OSS大文件压测。此边界不否定已完成的实际发布与双入口验证。旧开发清理脚本未执行，不能称历史已清空。

原包artifact `16052907921`（30天），SHA-256 `3e2f4969e49b7c14dc241dec45e6337003fc1dc9b50d0afd58ea45d5b3c73d12`。已下载至忽略目录 `.local/recovery/del063-47803853062/`，provenance、外层及全部内层哈希、安全解包版本均通过；日志 `/tmp/del063-production-47803853062.log`。生产工具测试中的模拟Transfer interrupted不是实际传输重试证据。主机与本地配置、官网分流未由PJM修改；本地持久服务和数据保留。

下方记录保留实施和前置历史，当前事实以本节为准。后续仅文档归档不触发额外应用部署。

## DEL-063 主机前置与发布启动记录（历史阶段，2026-12-07）

累计115文件已提交，PR #42五项必需检查通过并受保护合入；应用目标main为 `1fb378ccf4d7deecb7111f09420d407931e5bb86`。Production [47803853062](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/47803853062) 已启动，尚未确认实际部署成功。下方未提交、待管理通道等描述为历史阶段，不代表当前状态。

现场协助回执：2026-12-07 18:47:50–53 CST，云助手命令 `erp119120-install-verified-backup` 退出0，全局flock内备份并安装主机backup.sh。原文件留存 `/srv/jiugeng/recovery/erp119120-prerequisites-20261207T104750Z/backup.sh.previous`；新SHA-256 `0963efa569a3203de4c86780563d9eb11064cbc1b0b8cf653b60ec547d878fc6`，root:root 0755，语法及摘要通过。默认新品目录 `/srv/jiugeng/data/development` 已创建为jiugeng:jiugeng 0750，服务身份写入探针通过。

实际provider=oss，但新版finish保留默认目录的UUID.bin原件及.jpg缩略图，expire不删除这些文件，因此本地目录备份覆盖新版新品文件；不宣称覆盖整个OSS。当前尚无新品文件。备份 `/srv/jiugeng/backups/mysql-20261207T104750Z.sql.gz`（4,643,843字节）及 `development-20261207T104752Z.tar.gz`（128字节空目录），gzip完整性及SHA-256检查通过。在线演练不替代正式receiver停写后的备份。

现场迁移基线111 success=1，无112–114；jiugeng/caddy/mysql active、health UP、旧版本d352a9；磁盘33GB可用，无部署锁。Caddy摘要前后一致，池20和业务数据/config未改。以上为协助会话现场回执，PJM不冒称亲自数据库直查。服务及共享工作区槽已明确交回PJM。

发布前固定检查：PJM必须核对主机备份脚本与待发提交hash一致、实际目录/provider与原件覆盖、目录权限、备份完整性及恢复位置、迁移基线、磁盘、部署进程和锁。缺管理工具时立即协调具备现有阿里云Safari CUA的Codex执行限定前置，并明确独占槽和回执；不得仅停留“无管理通道”，也不得扩展受限SSH权限。当前采用人工证据检查，未宣称自动预检已实现。正式部署仍保留停写备份、串行锁及健康/版本校验。

## ERP-119 / ERP-120 累计发布交接（2026-12-07）

用户已授权提交远端main并部署，交接覆盖保留的ERP117/118、ERP119鉴权连接池修复、ERP120备货计划及采购全部商品展示。当前 `fix/ERP-119-auth-pool-exhaustion` / `d352a902667f2970bb9e50668075ab02322d734e`，交接时全部未提交，现已由PR #42合入。前端879项及lint/类型/构建通过，后端483通过/1外部OSS条件跳过，20浏览器回归通过，新增备货/采购/首页三视口9组及PNG/ZIP检查通过。正式交接消息后PJM独占提交/合并/部署及生产SHA验证，Codex释放写槽、不跟踪发布。完整命令、文件清单、迁移/存储要求和真实业务验收边界见[DEL-063累计交接](../../deliverables/pjm/ERP119_ERP120_RELEASE_HANDOFF_2026-12-07.md)。本地持久服务保留；未宣称已提交、合并或上线。下方“待门禁/未授权发布”为历史阶段。

## ERP-120 同轮追加：采购多商品完整展示（2026-12-07）

用户要求采购管理与首页采购待接收默认展示全部商品。PJM已确认并入ERP-120同轮，Codex继续独占写槽，保留ERP117/118/119/120累计未提交改动；分支 `fix/ERP-119-auth-pool-exhaustion`、HEAD `d352a902667f2970bb9e50668075ab02322d734e` 未变。

`frontend/src/views/PurchasesView.vue` 和 `frontend/src/components/DashboardPurchaseReceipts.vue` 移除前2项截断及展开/查看全部提示；订单合并单元格覆盖全部商品行，商品、数量及备注沿用真实表格行和连续分隔线。首页整单备注置于最后一项之后；空明细仍保留订单行。只改前端显示，接口、分页、业务数据、权限和收货流程保持原逻辑，原5173 Vite热更新，无后端重启或生产发布。

新增两处回归用例覆盖4项完整显示、商品/数量/备注对应、合并单元格、空明细及末项整单备注。frontend目录执行 `pnpm exec vitest run src/views/PurchasesView.test.ts src/components/DashboardPurchaseReceipts.test.ts -t 'shows every purchase item|shows all pending purchase items'`：2项通过，15项未选运行；`pnpm exec eslint src/views/PurchasesView.vue src/components/DashboardPurchaseReceipts.vue src/views/PurchasesView.test.ts src/components/DashboardPurchaseReceipts.test.ts --max-warnings=0` 通过；`git diff --check` 通过。完整门禁及多商品长列表浏览器/视口验证留迭代交接统一执行。未提交、未发布；无无关新增改动。

## ERP-120 备货调整已更新本地（2026-12-07，最新）

月份快捷按钮调整为3/6个月；新增建议数量、可编辑实际备货数量及箱数；新增附件式图片预览/PNG/多图ZIP导出，Excel同步字段。实际数量首次自动带入后保留人工调整，汇总和导出使用实际值。后端7项、前端13项定向测试、类型及局部lint通过；合成浏览器预览/下载及ZIP文件核验通过。本地tmux后端已更新为 `.local/releases/backend/erp120-quantities-image-20261207/backend.jar`，健康UP；迁移资源未变，未改动业务数据。前端5173可刷新测试，临时5174已停止。分支/HEAD不变，累计ERP117/118/119/120未提交，未发布；完整门禁待用户交接。详见[实施记录最新追加](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。

## ERP-117 / ERP-118 发布交接（2026-12-02）

## ERP-120 本地测试环境已更新（2026-12-07）

按用户最新指令与PJM确认，将ERP117/118应用提交 `d28181314cb33963d69041639bd99ace775e7c8b` 的83项差异三方整合进当前ERP119/120工作树；保留全部累计修改，分支仍 `fix/ERP-119-auth-pool-exhaustion`、HEAD仍 `d352a902667f2970bb9e50668075ab02322d734e`，未提交/发布。备份MySQL及旧包/配置后，原tmux后端更新为 `.local/releases/backend/erp120-integrated-20261207/backend.jar`，V114成功、健康UP、原有36张业务表数据摘要不变。前端5173已使用统一代码；Safari实际登录会话验证列表、客户商品及实时计算，无测试计划写入。后端40项、前端35项定向测试、类型检查及构建通过。测试入口 `http://127.0.0.1:5173/fba/replenishment-plans`。详细命令、备份及待验范围见[实施记录最新追加](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。下方持久环境未切换等表述为早期阶段，已由此节覆盖；完整发布门禁仍待用户交接。

用户已授权提交远端main并部署。完整交接见[DEL-062](../../deliverables/pjm/ERP117_ERP118_RELEASE_HANDOFF_2026-12-02.md)。分支`feature/ERP-117-visual-development`，基线`d352a902667f2970bb9e50668075ab02322d734e`；本轮全部未提交，正式释放后由PJM独占提交/PR/合并/CI/CD/生产核验，Codex不跟踪发布。

统一结果：前端180文件864测试及lint/类型/生产构建通过；后端471通过、1外部OSS条件跳过；浏览器20场景最终通过（17首跑+3适配父子体fixture后复验）；新品4尺寸、客户商品/下单4尺寸、菜单2尺寸通过。100项目/200文件合成前端检查无原件请求，不替代真实后端性能或生产存储验收。首跑问题、修正、精确命令、日志及剩余验证边界均见DEL-062。

V112/V113须随前后端发布；生产旧开发清理独立备份后按限定脚本处理，不随启动自动删除。备份脚本不在应用包中自动更新，PJM核对实际文件目录与主机脚本。保留本地持久服务、所有业务数据/附件和隔离配置；尚未核实本轮合并/部署/业务验收。下方“待交接/未授权”均为开发阶段历史。

## ERP-118 客户商品父子体与批量下单（2026-12-02，本地实现，待统一验收）

- 用户授权联系 PJM 并将本需求并入本轮未提交迭代；PJM 分配 ERP-118，允许 Codex 继续独占 `feature/ERP-117-visual-development`，完整保留 ERP-117，禁止并行编辑/提交/发布。当前基线 `d352a902667f2970bb9e50668075ab02322d734e`；ERP-117 + ERP-118 均未提交，无本轮发布授权。
- 客户商品以父体分组、按父体服务端分页；父体浅色行及展开图标，子体图片缩进24px、连接线、客户独立SKU/报价/编码/需求。父体只汇总当前客户的商品数；搜索只显示匹配子体，不拆父体、不混客户。图片沿用产品列表80px与共享预览。原客户信息、新增编辑、报关资料、标签及删除权限保留。
- 支持本页全选、父体组勾选、子体勾选及半选；同客户跨页保留，搜索/切换客户清空，每单最多100项。无订单写权限不显示勾选和批量入口；停用客户/客户商品或源产品不可下单。
- “批量下客户订单”先只读校验完整选择并读取最新报价，再复用 `CustomerOrderEditor` 打开一张当前客户订单；锁定客户，带入名称、规格、客户编码、价格、单位及需求，每项初始数量1。未定价保持空白，须补价；用户核对后保存，沿用原订单创建/确认流程。准备和提交均防重复，失败保留输入及同一幂等键重试，保存成功清空选择并提示订单号。
- 后端新增 `customer/CustomerProductGroups` 的 `GET /customers/products/groups` 和只读 `POST /customers/products/order-selection`；源产品通过公开 `ProductLookup.customerPresentations` 批量读取，避免每行装载完整产品关联。旧平铺商品查询继续服务其他选择器。不新增迁移、不清理业务数据。
- 本地运行包 `.local/releases/backend/erp118-customer-products-20261202/backend.jar`，SHA256 `09431857279e4cd044755ebe28e54f757ce45229516f9959075e2fc6e32f090b`；旧 ERP-117 JAR保留，原启动器备份同目录 `previous-run-backend.sh`。沿用 `jiugeng-mvp:backend` 与原 MySQL/存储隔离配置；重启后 `curl -fsS --max-time 5 http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。前端5173继续运行。

2026-12-02 同轮UI细化：父体展开使用统一尺寸SVG箭头，增加组内已选数量与半选/选中侧线；缩小编码/备注/操作列留白，名称列自适应，金额右对齐、单位次级、未定价淡橙提示。空图占位减淡，缺项破折号灰色；工具栏保持选择提示位置，未选时批量按钮使用明确灰色禁用态。窄屏客户选择器占满可用宽度，保留列表横向滚动及操作可达性。仅前端展示调整，未新增业务写入或后端变更。

- 本次 `pnpm --dir frontend exec eslint src/components/CustomerProductGroupTable.vue src/views/CustomerManagementView.vue --fix --max-warnings=0` 通过；`git diff --check` 通过。
- `node .local/erp118-ui-detail.mjs`：单一800×800窗口、合成长品名/长SKU/多行备注，父子80px图片与24px缩进、勾选框对齐、页面无溢出、横向滚动后操作可达，无pageerror。截图 `.local/erp118-ui-detail-800.png` / `.local/erp118-ui-detail-actions-800.png`。仅针对本次排版疑点，不代替后续完整视口与功能回归；前端热更新可见，无本次服务重启/提交/发布。

已执行的定向检查（不等于本轮完整门禁）：

- `pnpm --dir frontend exec vitest run src/views/CustomerManagementView.test.ts src/components/CustomerOrderEditor.test.ts src/components/CustomerProductGroupTable.test.ts`：3文件/28项通过。覆盖父体半选、停用源商品、跨页选择、客户/搜索切换、无权隐藏、最新资料带入、缺价、重复点击、失败重试同键及原资料编辑入口。最后调整超限勾选的受控DOM恢复后，`pnpm --dir frontend exec vitest run src/components/CustomerProductGroupTable.test.ts`：1项通过。
- 后端目录执行 `./mvnw -q -Dtest=CustomerControllerTest#groupedProductsPageByParentAndKeepCustomerFiltersAndDeletedRowsIsolated+orderSelectionRechecksCustomerSourceAvailabilityAndReadsLatestPricesWithoutWriting test`：2项通过，覆盖父体分页不拆组、过滤/删除/客户隔离、权限与参数校验、最新价格/空价格、重复/超限选择、源SKU停用和删除拦截。
- `pnpm --dir frontend exec vue-tsc --noEmit`：通过。`pnpm --dir frontend exec eslint src/views/CustomerManagementView.vue src/components/CustomerOrderEditor.vue src/components/CustomerProductGroupTable.vue src/api/customers.ts src/views/CustomerManagementView.test.ts src/components/CustomerOrderEditor.test.ts src/components/CustomerProductGroupTable.test.ts --max-warnings=0`：通过。
- 后端 `./mvnw -q -DskipTests package`：成功，仅用于更新本地运行包，不替代测试门禁。
- `node .local/erp118-ui-smoke.mjs`：1280×800合成接口检查通过（没有真实业务写入），父子图80px、缩进24px、选择框对齐、页面无横向溢出、两项商品带入订单、无页面脚本错误。截图 `.local/erp118-list.png`、`.local/erp118-order.png`。首次检查发现共享样式覆盖缩进，已修复后重跑通过。
- `git diff --check`：通过。工作区变更归属为既有ERP-117与获准追加ERP-118，未暂存、未提交、未推送。

待用户要求交接时统一完成：累计前后端完整门禁、800/360视口及完整业务回归、真实本地权限/图片与订单验收。生产发布、PJM提交合并及发布状态核验未执行。订单创建状态已按本节后续追加要求修改，见下方“客户订单创建即确认”。

### ERP-118 同轮菜单调整（2026-12-02，本地实现，待统一验收）

客户菜单顺序调整为客户信息、客户商品、客户订单、发票管理，移除独立“订单”主菜单。`config/navigation.ts`删除空领域，`router/index.ts`将客户订单归入客户管理并同步列表/详情面包屑；保留原`/orders/customers`及详情路径、权限和业务逻辑，旧链接继续可用，详情通过parentPath匹配客户菜单高亮。同步既有路由测试的预期导航分组。仅本地前端热更新，无服务重启/提交/发布；`git diff --check`与定向ESLint检查通过，菜单交互及完整路由回归在迭代交接时统一验证。

### ERP-118 同轮追加：客户订单创建即确认（2026-12-02，本地已实施）

用户明确取消草稿、地址非必填、创建即确认；PJM确认继续ERP-118独占槽，沿用当前分支及全部ERP-117/118未提交改动，不提交/推送/发布。协调记录在忽略目录`.local/erp118-order-coordination.json`。

- `CustomerOrderService`创建事务直接写CONFIRMED，收货资料可留空；保存/编辑与生成发票仍检查需要开票的抬头。前端共享编辑器按钮“创建并确认订单”，两种入口成功提示一致；删除草稿筛选、单独确认、删除草稿操作，旧CONFIRM/DELETE请求返回400。取消/关闭仍保留原因、版本与履约限制；旧审计不重写。
- V113更改新订单默认状态，并仅转换未删除DRAFT、递增version。已删除草稿、已确认及终态订单不修改；不新增发货/库存/发票。旧单缺发票抬头时仍须补齐再开票。发货阶段收货人/电话/地址校验保持。
- 本地服务停止后备份至`.local/backups/before-erp118-confirm-20261202/database.sql.gz`，校验压缩完整性。新JAR为`.local/releases/backend/erp118-confirm-orders-20261202/backend.jar`，SHA256 `1322297ad891194f2410bcca89246cb1ce8730b24dafd4aa4a06a232b6c5d896`；旧JAR保留，原启动器备份同目录`previous-run-backend.sh`。沿用`jiugeng-mvp`/mysql及原存储配置。
- `python3 .local/erp118-confirm-backup.py verify`：V113成功，3张本地草稿转换，所有订单内容摘要一致，124张其他表数据摘要一致，状态/版本变化完全符合预期。健康检查`curl -fsS --max-time 5 http://127.0.0.1:8080/actuator/health`返回`{"status":"UP"}`。

本次定向验证（完整累计门禁仍在用户要求交接时执行）：

- 后端目录 `./mvnw -q -Dtest=CustomerOrderControllerTest,CustomerOrderMigrationTest,CustomerOrderConcurrencyTest test`：14项通过，0失败/错误/跳过；覆盖直接确认、空地址创建/编辑/开票、旧命令拒绝、旧草稿迁移及默认值、开票抬头校验、取消保留、幂等请求、权限、并发发货防超量及发票唯一性。
- `pnpm --dir frontend exec vitest run src/components/CustomerOrderEditor.test.ts src/views/CustomerOrdersView.test.ts src/components/OrderShipmentDialog.test.ts`：3文件18项通过；`pnpm --dir frontend exec vitest run src/views/CustomerManagementView.test.ts`：21项通过，包含批量创建成功与失败重试。
- `pnpm --dir frontend exec vue-tsc --noEmit`通过；本次8个受影响前端文件定向ESLint通过；`git diff --check`通过。后端`./mvnw -q -DskipTests package`成功，用于更新本地服务，不替代完整门禁。
- `node .local/erp118-confirm-ui.mjs`：1280×800、合成接口验证空收货信息、两商品带入、一次创建请求及“已创建并确认”反馈，无页面错误；截图`.local/erp118-confirm-success.png`，没有真实业务新增。

未暂存/提交/推送/部署；工作区变更均归属于已批准ERP-117/118。发布时需前后端及V113一起交接PJM；本次未执行生产迁移或跟踪线上。

## ERP-117 新品开发视觉化（2026-11-29，本地实现，待统一验收）

用户在PRD后明确“开始开发”；PJM授予Codex独占实施槽，分支`feature/ERP-117-visual-development`，基线`d352a902667f2970bb9e50668075ab02322d734e`。本轮改动未提交、未推送、未发布。详情见 [ERP-117本地实施记录 / DEL-061](../../deliverables/pjm/ERP117_VISUAL_DEVELOPMENT_LOCAL_2026-11-29.md)。

本地已实现图片卡片与独立详情、多图/源稿/续传/预览、设计版本、逐款样品验收与复核、SKU映射及冻结交接包，串通候选和首页。旧接口返回410，新API为`/api/v1/development/projects`。已备份本地数据后应用V112，限定清理旧开发数据；39张保留业务表内容校验一致。最终本地JAR为`.local/releases/backend/erp117-visual-development-final-20261129/backend.jar`，健康UP，生产保持不动。

后端定向29项通过，最终交接包变更追加4项通过并打包；前端定向15项、类型检查、定向lint、1440桌面合成UI检查通过。全量前后端门禁、完整A01–A24验收与多尺寸/容量/性能矩阵在用户要求交接时统一执行，不将本地实现表述为已合并/上线/业务验收。当前只有ERP-117本轮改动；历史PRD“仅文档”段落为授权开发前的快照。

# 九更 ERP 当前状态报告

## ERP-120 FBA 备货计划本地实现（2026-12-07）

按用户“直接在119版本生成PRD并开发”指令及PJM独占协调，继续在 `fix/ERP-119-auth-pool-exhaustion` / `d352a902667f2970bb9e50668075ab02322d734e` 实现。本地代码完成批次CRUD、父子商品选择、默认6个月实时备货计算、复制清库存、快照、变更记录、权限与Excel；后端5项功能回归、角色12项、模块边界1项，前端9项及单桌面浏览器关键路径通过。未提交、未合并、未发布，完整门禁待用户交接。原ERP119六项鉴权修改保留。现有持久服务含另一轮ERP117/118基线，PJM明确先用隔离测试库，不切换持久服务；V114正式集成前须核对V112/V113顺序。详见[PRD](../01-product/FBA_REPLENISHMENT_PLAN_PRD_v1.0.md)和[实施及待验记录](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。

## ERP-119 线上临时恢复及本地修复（2026-12-04）

用户授权先恢复线上再修改本地，PJM委托独占操作。连接池上限5→20、一次重启，健康UP；首页4条图片恢复，文件列表不再报加载失败。15:03:50复查重启后连接超时0，线上SHA仍为`d352a902667f2970bb9e50668075ab02322d734e`。本地已解除鉴权RowMapper嵌套借连接，34项定向测试经clean重建后全通过；未提交、未合并、未发布，全量后端门禁留发布交接。分支`fix/ERP-119-auth-pool-exhaustion`，无ERP-117/118。详见[恢复与本地修复记录](../../deliverables/pjm/ERP119_AUTH_POOL_RECOVERY_LOCAL_2026-12-04.md)。


| 字段 | 内容 |
| --- | --- |
| 项目 | 九更亚马逊 ERP |
| Owner | PJM（维护责任）；Codex（本次事实整理） |
| 版本 / 状态 | v0.2 / Active（持续维护；本次修订待 PJM 复核） |
| 更新时间 / 时区 | 2026-11-27 / Asia/Shanghai |
| 审批人 | 用户已授权 2026-11-27 ERP-115累计迭代提交main并部署；PJM执行，不代表业务验收 |
| 证据范围 | 仓库代码、GitHub Production 记录、用户实际访问入口的公开前端版本及静态资源 |

本报告是带日期的快照，不是实时监控。接手时重新检查 HEAD、工作区及当前任务归属；发布状态由 PJM 维护，Codex 不跟踪线上发布。[2026-10-15 原报告](archive/STATUS_REPORT_2026-10-15.md)已归档，保留原始事实及当时风险，不再作为今天的待办清单。




## ERP-117 新品开发视觉化重设计 PRD（2026-11-29，Draft）

用户要求面向亚马逊新品开发重做交互，以多产品图、设计图、设计稿等直观资料为核心；旧新品开发业务数据不保留，本轮仅出PRD。PJM已分配ERP-117文档独占槽，明确允许从干净main `d352a902667f2970bb9e50668075ab02322d734e`创建 `docs/ERP-117-new-product-visual-prd`，本轮不实施、删数据、提交或发布。

交付 [DEL-060 亚马逊新品开发视觉化PRD v2.0](../01-product/AMAZON_PRODUCT_DEVELOPMENT_VISUAL_PRD_v2.0_DRAFT.md)：默认图片卡片与独立详情页，产品资料/设计方案/样品验证/定型交接/记录；多图、源稿配预览、方案快照、图上标记、按款式验收、资料包；简化日常编辑审批、保留关键确认。清理方案限定旧开发数据及共享表DEVELOPMENT范围，保护候选/产品/成本/采购/库存/客户样品与共用附件。含候选重建及旧入口处理、权限、失败反馈、容量默认值、24项验收标准。

当前仅4项文档改动：PRD、索引、状态报告和交付物总账；未提交，无无关修改。相对链接/文件路径与Markdown结构检查、`git diff --check`通过；无应用源码变更，不运行应用门禁、不重启服务。后续先评审方案，再由PJM安排实施；草案中的流程、容量和清理规则不是已上线事实。下方ERP-116发布记录不属于本次PRD写槽，发布状态仍由PJM维护。

## ERP-116 发布交接（2026-11-29，统一验证通过，待 PJM 提交发布）

用户已明确授权提交远端main并部署，见 [DEL-059交接](../../deliverables/pjm/ERP116_RELEASE_HANDOFF_2026-11-29.md)。本轮产品成本累计改动及产品编辑标题重叠修复仍未提交；分支 `feature/ERP-116-product-cost-summary`，HEAD `4d7b5f1ec65e8234905e7341c20aeabc87f210f5`。858项前端测试及lint/typecheck/build通过；后端472项中471通过、1既有OSS条件跳过，clean verify成功；产品相关6项浏览器冒烟及成本页1440/1280/800px的6次检查通过。无新迁移、无数据删除，最终文件无无关修改。正式交接消息接受后PJM独占提交/合并/CI/CD/部署核验，Codex停止修改及跟踪线上。下方“待统一验证/未授权”均为历史实施阶段。

## ERP-116 产品成本父子体列表（2026-11-27，本地实现，待迭代统一验证）

2026-11-28 详情状态文案追加：已被新版本替换的成本版本徽标改为灰色“已过期”，当前版本仍显示绿色“已生效”，详情共用CostVersionPanel同步文案；内部HISTORICAL及生效逻辑不变。版本卡片既有测试补充三种状态文案断言，留迭代交接统一验证；修改未提交、未发布。

2026-11-28 本轮追加产品管理UI修复（用户截图反馈）：产品新增/整品编辑/添加SKU的分组标题同时受desktop sticky与透明背景规则影响，滚动时覆盖SKU卡片标题/页签；`productOrderTheme.css`将分组标题恢复正常滚动，单SKU `productManagement.css`页签吸顶偏移由-10px改0，避免文字被裁切。无数据或业务行为修改。本地合成组件夹具先复现标题重叠；`QA_FIXED=1 node .local/erp116-product-overlap.cjs`验证添加SKU、单SKU编辑、整品编辑在1280/800px窗口下的滚动定位，无横向溢出、无pageerror；已查看1280添加与800编辑截图。`git diff --check`通过；CSS修复不重复应用回归/全门禁。当前已在Vite热更新，累计修改仍未提交/发布。


2026-11-28 QA收尾（用户选择1、3、4、5、6、7、8、9、10、11、13、15）：
- 草稿备注回填，表单与备注共同判脏；未修改且来源未变化时保存置灰。后端对相同输入/金额/备注作数值语义比较，直接返回原版本，不增revision或审计；来源变化仍允许更新。
- 保存/生效/删除受同步busy锁保护。成功响应先同步本地版本与行状态、关闭对应提交入口，再独立刷新；刷新失败明确“已完成、无需重复提交”，重试按钮只刷新。每次操作重新触发反馈。
- 生效前读取当前关联及最新版本，核对版本/来源，展示新增、移除、用量、损耗、备注变化；服务器原事务与来源/修订检查保留。置灰原因直接放版本行并提供编辑处理入口；缺价/停用/无效用量/零工价缺说明直接在编辑行提示。
- 草稿筛选展示草稿金额；双版本标注“另有生效版本/另有草稿”。复制遍历同父体分页，选项明确子体、V号和状态，带入确认明确按当前辅料价格计算。
- `utils/costReview.ts`按白名单呈现历史关键金额及具名材料/人工前后值，兼容旧value快照。新审计追加备注字段，生效事件记录前一生效版本对比，不改旧记录。CSV简化为名称、每套用量、单位、单价、费用、备注，状态中文、费用3位，保留公式转义；下载名含品名/SKU/版本。
- `directives/costDialog.ts`约束焦点、Esc只关闭当前层，保留异步打开前触发点并返回焦点；原生图片/放弃确认弹窗优先。路由离开确认后继续原跳转，继续填写则取消跳转。
- 未选范围保持不动：编辑期间价格变化额外确认、性能专项、完整权限/并发/边界验收矩阵；按迭代约定完整门禁仍待用户交接。

本次定向验证：
- `pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts src/utils/costReview.test.ts`：23通过；随后新增两项以 `pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts -t 'locks repeated publication|rechecks a draft source'` 验证：2通过、20跳过（累计覆盖25项）。
- 后端 `./mvnw -q -Dtest=CostControllerTest package`：18通过，0失败/错误/跳过。包含未修改不增审计/修订、中文简化CSV。日志 `.local/erp116-qa-backend-check.log`（忽略目录）。
- 前端 `pnpm --dir frontend exec vue-tsc --noEmit` 通过；`pnpm --dir frontend exec eslint src/views/ProductCostsView.vue src/views/ProductCostsView.test.ts src/utils/costReview.ts src/utils/costReview.test.ts src/directives/costDialog.ts src/api/costs.ts` 通过。焦点返回实现中发现可选参数类型不匹配，修正后上述检查通过。
- `node .local/erp116-qa-dialog-ui.cjs`：1440×1000合成数据、仅mock GET，无真实业务写入；生效变更清单、当前版本默认展开、Tab循环、嵌套Esc、焦点返回、未保存提示通过，无pageerror。发现异步打开时触发按钮置灰导致焦点丢失，修复后该脚本通过。截图 `.local/erp116-qa-publish.png`。
- 本地运行包更新 `.local/releases/backend/erp116-cost-qa-20261128/backend.jar`；比对新旧JAR迁移资源完全一致，无迁移。保留旧JAR和 `previous-run-backend.sh`，沿用MySQL、上传目录与本地存储隔离配置；`tmux respawn-pane -k -t jiugeng-mvp:backend '/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp/.local/runtime/run-backend.sh'` 后 `curl -fsS http://127.0.0.1:8080/actuator/health` 返回UP。
- 仍在独占ERP-116写槽，改动未提交/未发布，工作区只有本轮累计修改。`git diff --check`通过，完整累计门禁与多视口验收待交接。


2026-11-28 生效确认简化：移除“生效原因”输入及必填限制；提交沿用草稿备注，无备注则自动记录“确认成本生效”，兼容现有审计接口。版本列表表头改“生效时间”，移除行内重复说明，仅展示 publishedAt，未生效草稿显示“—”。`pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts -t 'confirms effectiveness without'`：1通过、13跳过；`git diff --check`通过。其余累计门禁待交接，未提交/发布。

2026-11-28 版本分组追加：成本详情打开时默认展开当前生效版本；确认新版本生效后同步展开当前版本。其他版本保持独立展开/收起。摘要和明细归入同一圆角描边卡片，版本间留12px间距，共用列宽保持金额对齐。`pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts -t 'groups versions into cards'`：1通过、12跳过；`git diff --check`通过。完整门禁与视觉回归留待本轮交接统一执行，未提交/发布。

2026-11-28 明细排布追加：版本展开区材料明细在左、人工明细在右，等宽两列顶部对齐；来源/校验提示独占整行，900px及以下视口恢复上下排列。只修改 `productCosts.css` 中 compact 详情样式，不影响编辑表格、金额或数据。`git diff --check`通过；本次不重复应用测试，视觉回归随本轮交接统一执行。本地热更新，未提交/发布。

2026-11-28 实时金额追加：删除“查看合计”，`productCost.liveProductCost` 使用 BigInt 十进制定点计算，数量10位、单价和行金额3位，逐行 HALF_UP 后合计。选择、用量、单价、增删行即时更新，无远程 preview 或输入 busy；保存仍由服务端核验 sourceHash/revision。缺价、非法数量、未选项目显示“—”。价格及项目使用 Map/Set，最多100材料和100人工行线性计算，不增加接口压力，未做大规模性能压测。表格控件36px、顶部对齐、用量/单位组合、金额右对齐蓝字；管理加工项目改共享绿色主按钮。

本次定向 `pnpm --dir frontend exec vitest run src/utils/productCost.test.ts src/views/ProductCostsView.test.ts` 首轮15通过/1失败，失败为只读空态仍引导新建；修正文案后 `pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts -t 'does not expose write actions'` 1通过/12筛选跳过。覆盖舍入边界、逐行汇总、大金额、缺价与非法输入、连续输入零计算请求。`pnpm --dir frontend exec vue-tsc --noEmit`、受改文件eslint及 `git diff --check` 通过。`node .local/erp116-cost-live-ui.cjs` 合成1440×900通过，禁止非GET请求仍能展示合计，pageerror=0，表宽/滚动宽1086；材料/人工截图已目视检查。仅前端热更新，无业务写入或服务重启，未提交/发布；完整累计验证留交接。

2026-11-28 成本明细追加：改为一个版本一行，按版本号倒序显示状态、材料费、人工费、合计、时间、备注和操作；取消查看/对比下拉及默认并排卡片。各版本独立展开材料/人工明细，`CostVersionPanel compact`隐藏重复标题/合计卡片；当前使用版本浅绿标识，旧生效版本说明已被替换。导出/生效/删除移动到对应版本行，确认前显式绑定该行版本，权限/来源与错误保护保留；底部仅版本数与关闭。前端本地热更新，无后端或数据改动。定向 `pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts -t 'shows version rows'` 1项通过、11项按筛选跳过；首轮仅测试期望“材料”与旧标题“物料”不一致，标题统一后通过。`node .local/erp116-cost-versions-ui.cjs` 合成1440×900场景通过（2个版本默认收起、表宽/滚动宽均1348、pageerror=0），截图 `.local/erp116-cost-versions.png`；无业务写入。受改组件定向eslint和`git diff --check`通过。行操作的累计回归/完整门禁仍留交接时统一执行，未提交/发布。

### 2026-11-28 最新口径：按 1 套产品简化（覆盖下面早期编辑方案）

用户明确要求按新功能简化、历史无需兼容负担；本轮继续由 Codex 在 ERP-116 独占槽本地实施，未提交/推送/发布。无需删表或清历史即可实现新流程，本次没有删除数据或新增迁移。

- 金额统一三位小数：列表、编辑、详情、CSV 导出使用固定3位；人工单价输入失焦四舍五入，服务端人工输入最多3位。`CostService.preview`按3位材料单价计算、逐行金额四舍五入到3位再汇总，避免显示明细之和与合计不一致；不改辅料管理自身两位成本字段或主数据价格。旧快照只格式化展示，编辑保存后使用新规则。
- 成本筛选只有草稿/已生效，列表徽标同口径；未建立成本显示“—”，不能伪造已保存草稿。原来源冲突和缺价等仍是详情/保存校验，不再占用独立成本状态。内部历史版本、审计与生效权限未拆除。
- 删除列表上方工序管理。新建/编辑固定1套，移除计算设置和换算/分摊编辑；旧输入或复制输入在编辑时折合为每套实际材料用量（含损耗）和人工费，提交的单位=套、数量=1、换算/共用=1、损耗=0、人工按套/一次。该转换不在打开弹窗时写库。
- 辅料、加工项目均直接在明细行用共享选择控件选择；底部添加空行，材料去重；未选项目的空行不能误保存。用量/单价/备注同一行完成，价格由档案带入。加工项目维护只保留在人工明细区。
- “读取产品辅料”原为手动覆盖当前材料表，删除重复按钮。无成本时 `initial` 自动带入当前产品关联辅料和用量；已有成本优先编辑自身草稿/生效输入。保存仍自动计算，失败保留输入，确认生效仍单独执行。
- 定向检查：`pnpm --dir frontend exec vitest run src/views/ProductCostsView.test.ts src/components/CostVersionPanel.test.ts` 13项通过；`pnpm --dir frontend exec vue-tsc --noEmit`通过；受改Vue/TS文件定向eslint通过。后端目录 `./mvnw -q -Dtest=CostControllerTest package` 16项通过（失败/错误/跳过均0），包括3位单价、逐行舍入和合计、默认1套、CSV格式；日志 `/tmp/erp116-three-decimal-backend.log`。`node .local/erp116-cost-editor-ui.cjs` 合成1440×900页面通过，表格宽度/滚动宽度均1086、页面无横向溢出、pageerror为0，截图沿用 `.local/erp116-cost-editor*.png`；所有 API 拦截为合成响应，无业务写入。首轮前端测试2处旧选择器误选了“无需材料说明”，更新定位后通过；类型检查旧的父体待重算引用已移除。`git diff --check`通过。完整累计门禁/多视口留用户交接时统一执行。
- 本地运行包 `.local/releases/backend/erp116-simple-cost-20261128/backend.jar`；旧启动脚本保存在同目录 `previous-run-backend.sh`，旧包保留。新旧全部 migration 资源摘要一致，无迁移；沿用原隔离配置在 `jiugeng-mvp:backend` 重启，`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。前端Vite继续热更新。


2026-11-28 成本编辑交互重整（同一 ERP-116 本地迭代）：移除左侧三张设置卡，改为通栏材料费/人工费；常用列展示材料、用量、档案单价、每件小计，换算、共用产品数、损耗和备注按行展开。非默认历史设置打开时自动展开，保留原始值和服务端计算公式；计算单位/产品数、复制成本改为紧凑的可展开工具。空表改为引导区，不展示空横向滚动条。合计集中展示，输入变化后隐藏旧金额；缺项仍提示待完善，不当作已确认零成本。

- 保存草稿自动调用最新 preview，再携带 sourceHash/revision 保存；无需先手动核算。变更说明改为选填备注，未填时审计原因为真实动作“新增成本草稿/修改成本草稿”。确认生效、来源变化校验、缺价/零工价/无材料无人工说明等后端规则保持；历史记录未删除。失败保留输入并在弹窗内显示错误，单独修改备注也纳入未保存保护。复制/读取辅料先确认覆盖。
- 定向检查：前端目录 `pnpm exec vitest run src/views/ProductCostsView.test.ts` 10项通过（自动计算保存、失败保留、计算失败不保存、特殊分摊值保持、选填备注和成功返回草稿等）；`pnpm exec vue-tsc --noEmit`通过；`pnpm --dir frontend exec eslint src/views/ProductCostsView.vue src/views/ProductCostsView.test.ts --fix`通过。浏览器合成场景 `node .local/erp116-cost-editor-ui.cjs`（1440×900）材料/人工切换与合计展示通过，页面和材料表无横向溢出、无 pageerror，所有 API 被合成响应拦截，没有业务写入；截图 `.local/erp116-cost-editor.png`、`.local/erp116-cost-editor-labor.png`。完整门禁和跨视口回归仍留用户要求迭代交接时统一执行。本次仅前端与文档，本地 Vite 热更新，无数据库变更、无提交/发布。

2026-11-28 新建成本文案追加：截图中的“核算设置/成品单位/核算基数”改为“成本计算/产品单位/计算数量”，补单个产品用量填1、100个产品用量填100的说明，去掉该卡币种/税口径。相关辅助提示和版本详情同步称“计算数量”，测试定位同步更新；仅文案，无计算/API/数据变更，`git diff --check`通过，应用检查继续留迭代交接。

2026-11-28 用户追加：顶部说明简化为“产品成本 = 材料费 + 人工费”，去掉该行单位/税口径说明，默认元、不含税。仅展示文案变更，计算和数据不变；`git diff --check`通过，不重复应用测试，随本轮统一验收。

- 用户要求产品成本按父体＋子体展示、说明单位成本/版本用途，并显示成本合计。用户明确授权联系 PJM 协调；PJM 已将原归档变更提交至独立 PR #39，释放干净工作区并授予 Codex 独占写入。任务 ERP-116，分支 `feature/ERP-116-product-cost-summary`，基线 `c6438152c48fe57214d11dc8cd1046d4d44b90ee`。本轮未提交、未推送、未发布；原发布状态仍由 PJM 独立负责。
- `CostGroupService` 新增 `/product-costs/groups` 按父体分页、`/parents` 轻量选项；同一父体的匹配子体不跨页或被前100条截断。名称/父体/成本状态在服务端筛选，统计区分父体数、匹配子体数和父体全部未删除子体数。旧 SKU 列表兼容成本复制等调用。常规查询只核验当前页父体子体；来源变化/待完善继续沿用逐候选核验后分页，尚未做大量数据性能优化。
- 列表父体浅色、子体白底，图片及名称缩进，支持单组和全部展开/收起；搜索自动展开匹配组，分页复用已应用条件。保持原72px成本缩略图及图片预览，不以缩图压缩层级。移除主列表内部SKU编码，父体只分组不相加不同SKU的单件成本。
- “单位标准成本”改为“成本合计”，口径仍为每成品单位物料＋人工、人民币、物料不含税。优先显示生效快照；仅有草稿时显示草稿合计并标识，缺价/不完整显示“待完善”，不当作已确认零成本。核算状态简化为未核算/草稿/已生效/待完善/待重算；版本号、确认生效、历史、来源校验及权限保护保留于详情。未改核算公式、快照或业务数据。
- 必要定向检查：后端目录 `./mvnw -q -Dtest=CostControllerTest package` 15项通过（失败0、错误0、跳过0），覆盖父体下102子体、名称/通配符搜索、删除过滤、权限/参数、状态先筛后分页、生效与草稿金额分离；日志 `/tmp/erp116-cost-backend-check.log`。前端目录 `pnpm exec vitest run src/views/ProductCostsView.test.ts` 7项通过；`pnpm exec vue-tsc --noEmit`通过；`pnpm --dir frontend exec eslint src/views/ProductCostsView.vue src/views/ProductCostsView.test.ts src/api/costs.ts --fix`通过。`git diff --check`通过。完整前后端门禁与累计多视口回归留用户要求交接时统一执行。
- 单个桌面场景检查 `node .local/erp116-cost-ui.cjs` 通过：1440×900，父/子图片横向差24px、不同底色、7列表头、页面宽度等于视口，页面异常0、业务写请求0；截图 `.local/erp116-cost-list.png` 已目视核对。首轮检查脚本误将 `src/api` 源码请求纳入拦截导致空白，缩窄为 `/api/v1/` 后通过，非应用故障；未运行完整视口矩阵。随后仅移除父体空操作格阴影，无功能变更。
- 本地后端已更新为 `.local/releases/backend/erp116-product-cost-summary-20261127/backend.jar`，旧运行包保留，原启动脚本备份于该目录 `previous-run-backend.sh`；逐项校验新旧JAR全部迁移资源哈希相同，无新增迁移。沿用 `jiugeng-mvp:backend` 与现有MySQL、本地存储及采集/OSS隔离配置，重启后 `/actuator/health` 为 UP。前端沿用5173 Vite。未修改线上或清理本地数据。

## ERP-115 稳定性配套正式发布（2026-11-27 23:09 CST）

- 13项正式交接文件及清单指纹一致，原子提交 `a7844b93bd026ea8b85de68fdc23789bd80d5c97`；[PR #38](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/38) 经五项保护检查合入应用/工具main `c6438152c48fe57214d11dc8cd1046d4d44b90ee`。未修改应用源码、官网、Caddy、本地运行服务或数据隔离。
- [PR CI 46004392864](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/46004392864)、[main CI 46004921654](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/46004921654)全部通过；CI记录18工具测试、465后端（1既有OSS探针跳过）、835前端与20浏览器场景。有效本地门禁未重复跑。
- **新路径实际部署成功**：[Production 46004921599](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/46004921599) success，实际deploy非skipped；21:16:35至23:07:01 CST共110分26秒，80次分块提交，23:06:18完整提交82,871,851字节。deploy日志没有传输重试标记（单测中的合成重试输出不算真实传输）；真实断线续传及错误expected-current拒绝的证据仍是下节现场探针。网络仍慢，不能声称链路已提速或根因已解决。
- 激活日志确认 `Database backup completed`、`Deployment verified: c6438152c48fe57214d11dc8cd1046d4d44b90ee`，23:07:01 CST成功返回；接收器成功条件含后端health=UP和4173版本匹配。PJM独立读取ERP HTTPS域名与IP8081的version.json均HTTP200且一致，ERP首页200；官网内容摘要仍为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`。V111及remark列的生产直查成功证据由前述恢复现场提供，本次无新增迁移，不冒称又执行了SQL直查。
- **原包已保留并独立校验**：私有artifact `15202480402`，名 `erp-release-c6438152c48fe57214d11dc8cd1046d4d44b90ee`，保留至2026-12-27；release.tar.gz为82,871,851字节，SHA256 `1b3b462d73b80f1fa15b8b46c64f32c598189917ae0523258718f39c6fcd2559`，provenance的revision/buildRun/bytes/digest均一致。独立下载后外层摘要、安全解包、全部内层哈希及版本验证通过。Actions外层artifact ZIP摘要 `c57774be80c525224e106fb80c7def4cfa527c70971a5111a94d60174bf4ce89` 与包摘要不同，不混用。忽略目录证据 `.local/recovery/erp115-reliability-46004921599/`；完整日志暂存 `/tmp/erp115-reliability-production.log`。
- 新Production原包留存和续传传输已实际启用；手动Retry tested deployment工作流已合入，本次无需人为制造失败触发retry。旧二参数入口仅兼容、旧失败Production仍保持失败，不常规重跑历史Production。此后归档仅文档，不触发额外Production；最终文档main与本节已部署SHA允许不同。不是业务验收、网络根因结案或所有旧入口防倒退证明。

## ERP-115 发布恢复与传输稳定性（2026-11-27 21:02 CST，历史交接）

用户追加授权Codex协助恢复并提高稳定性；PJM明确释放本地/服务器独占槽并仅只读审查。本节覆盖下面早期“部署阻塞”快照，业务验收仍未执行。

- **应用已恢复上线**：恢复包来自[Recovery artifact 45998170831](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45998170831)，源码为已通过CI的 `7fed4af671a6572afc788554e9b3d1d0fe42aca9`；这是精确源码重建包，不是失败run原包。82,872,307字节，SHA256 `c015082ec6daafb7c30176fda2d0c8e3a7ea963f3e470fb64a12ccf1db2421e0`。
- 通过既有受限SSH身份从本地投递，294秒完整接收并校验，随后 `Database backup completed`；服务器记录 `2026-11-27T12:54:25Z ...7fed4af...`，接收器输出完整 `Deployment verified` SHA，exit 0。原失败Production仍是失败，未改写工作流结论。
- ERP域名HTTPS与IP的8081入口 `/version.json` 均200且等于上述SHA；客户信息/客户订单CSS与恢复包manifest哈希一致。服务器 `jiugeng`、`caddy` active，健康UP；Flyway111 success=1，采购行remark为可空varchar(1000)。官网域名及IP80内容摘要仍为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`；Caddy、官网、生产业务数据与本地服务未另行调整。
- 失败主因已确认在整包传输：旧路径600秒仅收到9,797,632字节，尚未停服；本地路径同一恢复包约294秒传完。底层慢链路成因未定，不笼统归咎缓存或部署锁。
- 稳定性修复：1MiB分块校验/持久偏移/自动续传；网络上传不持有部署锁；原备份、迁移、完整包校验及健康保护继续执行。新入口在部署锁内核对上传前服务器版本；重试工作流拒绝应用源码已被main替代的旧包，允许纯文档推进。
- 新主机脚本已备份安装到原root目录，备份目录 `/srv/jiugeng/recovery/erp115-transport-20261127-205942`；无新增SSH身份或sudo权限。真实受限SSH合成1,440,000字节探针验证：截断分块拒绝、1,048,576偏移保留、续传完成、错误expected-current拒绝且线上版本不变。探针已移到备份目录归档，staging剩余0包。
- 仓库配套尚未提交：分支 `fix/ERP-115-release-reliability`，基线 `b1eac83c52d9b73be65e3153b8d8e7c3fcb9d1f6`。Production留存30天原包/哈希/来源记录；新增 `retry-deployment.yml` 只重试已测试原包，无需重建/重跑应用门禁。PJM两轮只读审查后无安装阻断；**须由PJM提交/合入工作流后，未来CI才使用新传输**。旧二参deploy入口仅保留兼容，不能宣称全部历史入口都有防倒退检查。
- 定向验证：`python3 -m unittest discover -s scripts/production -p 'test_*.py'` 18项通过；Shell语法、两工作流YAML及内嵌脚本语法、`git diff --check`通过。未改应用源码，复用原CI，不重复完整前后端门禁。详见[交接追加记录](../../deliverables/pjm/ERP115_RELEASE_HANDOFF_2026-11-27.md)。

## ERP-115 PJM发布结果（2026-11-27，历史部署阻塞）

恢复准备追加：新增独立手动`recovery-artifact.yml`，仅在main运行，核验精确源码SHA属于main且同仓库该SHA的push CI成功后，仅重建/安全解包验证并留存私有Actions产物（包、SHA256、provenance，30天）。不使用生产凭据、不部署、不重跑已有效应用测试。该workflow路径不触发Production，未修改原发布工作流。目标应用SHA仍为`7fed4af671a6572afc788554e9b3d1d0fe42aca9`，原CI证据45985818018；新的重建包不冒充失败run原包。服务器进程/锁及稳定投递仍需可用管理通道，不得据产物准备完成宣称上线。

- 原子提交 `ee468528f9cacc33aeac8dae78b3000045b29c0e`，68项文件与交接清单逐一吻合。HS浏览器旧操作入口修正提交 `3f0cc408dbfc9d7744e57da30ec887f7f8879841`，只改用例及交接说明。
- [PR #35](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/35) 五项保护检查通过并合入应用main `7fed4af671a6572afc788554e9b3d1d0fe42aca9`。[PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45985366939)后端465项（1条件跳过）、前端835项、完整浏览器20项通过；[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45985818018)成功。
- [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45985818016)应用、浏览器、导入契约及精确SHA打包通过，但实际deploy失败（非skipped）：2026-11-27 19:08:10 CST记录`Upload total timeout: bytes=9797632`，接收600秒约9.34MiB，平均约16KiB/s；19:08:18返回exit 1。没有出现归档校验、生产备份或部署验证成功标记。按接收器顺序，失败发生在停服/备份/激活之前；V111无生产应用成功证据。
- 失败后独立HTTPS入口仍返回 `38ec537461c0ac6e13780120391bdf849f2e8449`；官网版本摘要仍为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`。没有修改官网/Caddy分流、本地tmux或数据隔离，没有回传本地数据库或文件。不能称本轮已上线，未进行生产业务验收。
- 当前无活动Production；本机SSH agent无身份、保护凭据库为空，本轮工具没有可操作的Safari原生CUA；无法直接确认服务器锁/进程和健康。超时返回不等于已现场确认锁释放。未盲目重跑、删锁或延长时限。
- 恢复条件：通过可用的已授权服务器管理通道检查接收进程、锁及当前版本；准备由CI精确SHA构建且校验过的发布包，经稳定路径投递，再沿用备份/迁移/健康/版本保护。该run仅保留扫描报告，未上传release包artifact；不能以本地运行JAR替代。传输慢已证实，底层网络原因未确定。
- 证据本地保留：`/tmp/erp115-ci-failure.log`、`/tmp/erp115-pr-ci.log`、`/tmp/erp115-production-failed.log`。后续PJM继续负责恢复，Codex不等待发布。

## ERP-115 发布交接（2026-11-27，历史交接节点）

用户已明确授权本轮累计修改提交远端main并部署。详见[最终交接记录](../../deliverables/pjm/ERP115_RELEASE_HANDOFF_2026-11-27.md)。分支 `fix/ERP-115-material-save-idempotency`，基线 `45b7f5822da1fd9222ba3cda17d995860a4d17db`；所有实施修改仍未提交，正式交接发送后由PJM独占提交/合并/发布，Codex停止编辑并不跟踪发布。

统一验证完成：前端`pnpm quality`176文件835测试通过、类型/构建通过；后端`./mvnw clean verify`465项中464通过、1既有OSS探针跳过；`pnpm exec playwright test e2e/operations-closeout.smoke.ts`6场景通过；客户/订单/工厂9入口及采购列表/运单收货三尺寸合成检查通过。旧测试夹具/交互断言已修正并复验，无未解决测试失败。V111为采购行新增可空备注列，前后端须一同发布，先备份；本地数据/文件不得回传生产。官网/Caddy无修改。

文档路径及`git diff --check`通过，变更文件均本轮所有。日志、完整命令、边界及清单见交接。此处只记录本地验证与交接，不代表已合入、已部署或业务验收；下面“尚未授权/待统一验证”均为早期实施快照，以本节为准。

## ERP-115 辅料无改动保存与确认提示（2026-11-27，本地已修复）

### 最新追加：客户、订单、工厂 UI 统一（2026-11-27，本地）

- 用户授权将客户信息、客户商品、发票管理（含历史台账）、客户订单，以及工厂员工、工价、报工、工资、其他开销共9个入口纳入当前ERP-115迭代；分支仍为 `fix/ERP-115-material-save-idempotency`，基线 `45b7f5822da1fd9222ba3cda17d995860a4d17db`。本次仅前端与维护文档，未提交、未发布、未重启后端或修改数据库。
- 新增 `frontend/src/styles/businessWorkbench.css`，显式限定business-workbench/business-dialog并仅作用屏幕：筛选32px、表单40px、紧凑表格、统一状态/金额/备注；新建保存绿色，查询与链接蓝色，删除红色。客户与工厂行内次要动作收进共享“…”菜单，保留原权限（只读客户仍可直达客户商品）。订单低频筛选可展开，隐藏不清除原条件。
- 客户/历史发票表单固定标题与操作区，正文滚动；订单编辑使用原生模态层，订单操作、物流、发票和安排待发货统一AccessDialog，保留原提交、错误及未保存保护。选择器/工厂详情采用确定高度避免TableViewport测量与自动高度相互收缩；工厂父体筛选替换遗漏的原生select。订单发票抬头以资料网格展示，工厂字段/按钮对齐，附件列表紧凑化；打印不受新样式影响。
- 必要局部验证：`pnpm --dir frontend exec vue-tsc --noEmit`通过；涉及的13个Vue文件及2个测试文件以 `pnpm --dir frontend exec eslint src/components/CustomerLabelTemplates.vue src/components/CustomerOrderEditor.vue src/components/CustomerOrderProductPicker.vue src/components/CustomerSkuPicker.vue src/components/FactoryEditor.vue src/components/FactoryPicker.vue src/components/OrderShipmentDialog.vue src/components/OrderShipmentDialog.test.ts src/views/CustomerManagementView.vue src/views/CustomerOrdersView.vue src/views/FactoryExpensesView.vue src/views/FactoryWorkbenchView.vue src/views/InvoiceManagementView.vue src/views/OrderInvoicesView.vue src/views/OrderInvoicesView.test.ts --fix` 检查通过。`pnpm exec vitest run src/views/OrderInvoicesView.test.ts src/components/CustomerOrderEditor.test.ts src/components/OrderShipmentDialog.test.ts src/views/CustomerManagementView.test.ts` 首次27通过/4失败，3项为新原生弹窗的jsdom缺少showModal模拟，1项发现只读菜单入口变化；已补模拟并恢复只读直链。随后 `pnpm --dir frontend exec vitest run src/components/OrderShipmentDialog.test.ts src/views/CustomerManagementView.test.ts` 22/22通过，与未改动的发票/订单编辑9项合计31项通过。发票Esc测试改为原生cancel事件，验证继续填写/放弃关闭。
- `node .local/erp115-business-ui.cjs`：1440×1000 Chromium合成数据，9入口弹窗边界、订单嵌套选择、发票未保存退出保护通过，写请求0、页面异常0；截图已局部目视复核。最终样式复核后重跑该脚本通过，`git diff --check`通过。完整前后端门禁、累计回归和视口矩阵继续留待用户要求PJM交接时统一执行；本次不是完整业务验收。



采购列表列宽收紧（2026-11-27）：仅采购管理主表调整商品目标220px、备注110px、物流140px，并缩小商品图文间距；移除商品内部原280px固定宽度，保持48px缩略图、长备注/物流换行及原商品标题提示。首页及编辑表不受影响。局部`git diff --check`通过，视觉统一复核留待ERP-115交接，未提交/发布。

备注列阴影修复（2026-11-27）：商品分行后，续行备注为DOM最后单元格，误命中ui-action-table通用last-child固定操作列规则。已在purchaseManagement.css限定当前分组表：末格不是table-actions时取消sticky/right/z-index/box-shadow，真实操作列仍固定。`node .local/erp115-connected-notes-ui.cjs`追加检查所有备注均static且无阴影、操作列仍sticky，通过；原连续边线检查通过、页面异常0，`git diff --check`通过。仅本地样式修复，完整验证仍并入ERP-115交接。

供应商列表备注直显（2026-11-27）：名称/分类下方原“查看备注”替换为蓝色纯文本“备注：内容”，无点击交互，保留换行与长文本折行；空备注不占行，删除展开状态及额外备注行。仅前端展示，沿用ERP-115本地迭代；ESLint与`git diff --check`通过，视觉复核并入交接统一验证，未提交或发布。

### 最新追加：采购列表商品备注与连续分隔线（2026-11-27，本地）

- 采购管理列表在数量/单位后增加蓝色商品备注；首页首列改为采购日期/供应商，日期保留进入采购详情的链接，删除独立日期列和备注中重复的品名。
- 两处从单元格内各自堆叠商品改为每商品一行、订单级信息rowspan合并；商品/数量/备注共享行高与连续底边，长备注换行仍能对应商品。按订单保持交替底色，保留采购列表展开/收起与首页前两项摘要、空明细占位及历史整单备注。
- 局部样式故障检查：`node .local/erp115-connected-notes-ui.cjs`通过，合成两商品数据核对日期替换单号、6列表头、采购备注位置、相邻列底边高度及无间隙，页面异常0；两处截图已目视检查。相关Vue文件ESLint、`git diff --check`通过。更新首页现有测试断言，统一测试执行仍留待ERP-115交接；未写业务数据、未重启后端、未提交或发布。

### 最新追加：首页采购日期、备注与收货反馈（2026-11-27，本地）

- 首页采购待接收新增采购日期（订单创建时间按北京时间显示日期）及备注列；商品备注蓝字保留换行，与商品摘要同取前两项，多商品标注品名；历史整单备注另行保留。复用现有接口，无后端或迁移变更。
- PurchaseReceiveFlow成功反馈明确登记项数，重放请求提示未重复入账；确定失败显示红色原因并保留数量，超时等未知结果保留原请求供安全重试。弹窗打开时Toast位于当前模态弹窗子树，关闭后由首页/采购详情承接成功消息，避免随组件销毁丢失。刷新期间保留原弹窗，禁用重复提交；最新数据读取失败明确显示重试入口。
- 局部检查：在frontend执行`pnpm exec vitest run src/components/DashboardPurchaseReceipts.test.ts src/components/PurchaseReceiveFlow.test.ts`，13项通过；`pnpm exec vue-tsc --noEmit`通过。相关文件ESLint及`git diff --check`通过。
- `node .local/erp115-dashboard-feedback-ui.cjs`使用合成拦截数据检查日期、商品备注、失败提示可关闭且保留输入、重试成功后首页保留绿色提示，页面异常0；两张.local截图已目视检查。浏览器检查发现放在模态窗外的Toast受inert影响，已移入当前弹窗子树后复核通过。未写真实业务数据。
- 仍在ERP-115独占写槽，未提交/推送/发布；本地后端未重启，继续使用上一节供应商采购名称运行包。累计完整门禁与视口矩阵留待用户要求项目经理交接时执行。

### 最新追加：供应商关联采购名称（2026-11-27，本地）

- 继续ERP-115本地迭代，用户要求供应商详情→关联业务→采购单显示采购名称。SupplierManagementController关联分页接口新增可选purchaseName，取采购行保存的首项品名；多行显示“首项品名 等 N 项”，无明细历史单回退“未命名采购”。在当前页查询内读取名称与项数，不逐单发请求；采购查看权限检查仍在查询前。
- SupplierRelations采购记录以名称为主、单号置于下方灰字，状态放右侧与查看操作同列；保留现有跳转。接口原code/name（单号/状态）语义不变，产品与辅料关联不增加采购名称。前端兼容旧接口无purchaseName时回退单号。
- 局部检查：`./mvnw -q '-Dtest=SupplierCloseoutTest#purchaseRelationsIncludeStoredItemNamesAndKeepOrderIdentity+relationPagesEnforceDomainReadPermissions' package` 2项通过（空/单/多明细名称、单号状态保留与无采购权限拒绝）；初次合成单号长度超过32被约束拒绝，缩短fixture后通过。`pnpm exec eslint src/components/SupplierRelations.vue src/api/domain.ts --fix`、`pnpm exec vue-tsc --noEmit`、`git diff --check`通过。
- 无新数据库迁移；保留此前V111、本地数据及上传文件。运行包更新至`.local/releases/backend/erp115-supplier-purchase-name-20261127/backend.jar`，旧JAR与启动脚本保留；tmux持久服务重启后`curl --noproxy '*' --max-time 2 -fsS http://127.0.0.1:8080/actuator/health`返回UP。完整回归及视觉验收仍在用户要求交接时统一执行，未提交或部署线上。

收货商品备注追加（2026-11-27）：普通确认采购收货PurchaseReceiptDialog及按运单收货PurchaseReceiveFlow均在“待收”后、“本次实收”前新增只读商品备注列，显示已有line.remark，蓝字、保留换行、空值显示“—”；与底部本次收货备注分开。沿用现有接口，无数据迁移和收货行为变化。窄屏表格内部横向滚动。局部格式与`git diff --check`检查通过，视觉及完整验证留到ERP-115交接，未提交或发布。

### 最新追加：采购详情排版与高度反馈修复（2026-11-27，本地）

- 用户反馈详情列表缓慢收缩。合成数据浏览器复现35帧：dialog 881→815px、table 538→472px，每帧约缩小2px；原因是TableViewport按随内容变化的dialog边界测量，再反过来改变dialog高度，属于ResizeObserver布局反馈而非CSS动画。
- 仅为采购详情增加专用固定可用高度（最大800px、视口减24px）与flex内容滚动布局；表格在剩余空间滚动，固定标题/关闭按钮与底栏，不改全局TableViewport算法。短屏回退弹窗内容滚动，保留窄屏操作按钮与表格横向滚动。
- 概览集中订单号/状态、灰色下划线供应商及采购总额；基础资料紧凑排列，空整单备注不占行；页签与操作同排，绿色收货、白底蓝字运单、浅红关闭余量；采购/已收/待收拆列，数值右对齐，备注蓝色，图片保留72px与原预览。刷新按钮保留但降为次级文字；有已载入内容时不插入加载文字撑动布局。
- 检查：`pnpm exec eslint src/views/PurchasesView.vue src/views/PurchaseOrderDetailView.vue --fix`、`pnpm exec vue-tsc --noEmit`、`git diff --check`通过；`pnpm exec vitest run src/views/PurchaseOrderDetailView.test.ts` 4项通过。
- 针对布局故障执行 `node .local/erp115-detail-layout-ui.cjs`：1440×1000合成数据，35帧中dialog固定800px、table固定469.5px；历史/明细切换高度保持，历史分页可见，无页面异常；截图`.local/erp115-purchase-detail-after.png`已目视检查。历史fixture初次误用操作编码导致脚本等待，修正为实际PURCHASE_ORDER_CREATE后通过；未触碰业务数据。
- 分支仍为ERP-115原分支，本次3个前端文件及文档均本轮所有，未提交/发布。完整门禁与视口矩阵继续留待用户要求交接时统一执行，无本地后端重启。

商品备注颜色追加（2026-11-27）：新增/编辑采购单的商品备注正文改为与“选择项目”一致的蓝色 `#2864c5`；仅调整显示颜色，局部 diff 检查通过，视觉验证并入迭代交接。

### 最新追加：填入数量改为按钮（2026-11-27，本地）

用户要求管理运单“填入全部剩余数量”和首页待接收“填入本运单待收数量”改成白底蓝字按钮。已在PurchaseShipmentsDialog和共享PurchaseReceiveFlow统一为32px浅蓝边框次级按钮，移除原下划线，保留原填入逻辑、禁用保护、悬停与焦点状态。仍属ERP-115本地未提交迭代，仅样式变更，`git diff --check`通过；未重复运行应用测试，视觉复核并入交接统一验证。

### 最新追加：商品备注与收货排版（2026-11-27，本地）

继续 ERP-115 独占写槽，分支与基线不变；本轮所有修改未提交、未推送、未发布。

- 用户确认按采购商品分别填写备注。V111 为 purchase_order_line 增加可空 remark（1000 字）；新增/编辑明细在金额前增加备注列，复用上新监控的铅笔与320px锚定浮窗交互，确定后写入采购草稿，整单保存时提交。详情增加商品备注列；编辑、再次采购、审计、CSV及图片导出保留商品备注。历史整单备注不回填为各商品备注，继续保留并在导出中附加，旧数据无需重写。
- 正常保存仅显示“保存中”，pendingSave在请求未结束时不显示黄色待确认提示；真正超时仍锁定并恢复原请求，保留幂等保护。采购保存使用现有createRequestId以兼容HTTP入口。
- 运单复制为“物流商 单号”，按钮更名“复制物流信息”；HTTP无Clipboard API时使用当前弹窗内文本复制回退，失败仍明确提示。
- 首页和采购共用收货弹窗：数量列固定并右对齐，日期及备注控件统一40px，起止边界对齐；“填入本运单待收数量”加下划线。
- 局部验证：后端 `./mvnw -q -Dtest=PurchaseControllerTest#itemRemarksPersistIndependentlyThroughEditCopyAuditAndExport package` 1项通过，验证独立备注、修改清空、复制、历史/导出、长度限制；前端 `pnpm exec vue-tsc --noEmit` 通过；`pnpm exec vitest run src/views/PurchasesView.test.ts src/components/PurchaseShipmentsDialog.test.ts src/ui/purchaseImageExport.test.ts` 23项通过；复制回退追加 `pnpm exec vitest run src/ui/copyPurchaseLogistics.test.ts src/components/PurchaseShipmentsDialog.test.ts` 9项通过。复制测试初次因DOM测试环境无clipboard属性失败，修正测试注入后通过。
- 合成数据浏览器检查：`node .local/erp115-receipt-align-ui.cjs` 日期/备注均40px、顶部差0、填入链接有下划线、无页面异常；`node .local/erp115-item-remark-ui.cjs` 浮窗宽320px、确认后草稿保留、无页面异常。截图在.local，已目视复核。首轮备注脚本误用不存在的menu角色定位，改为现有菜单选择器后通过，未写业务数据。
- 本地迁移前已备份MySQL（hex-blob转储、gzip校验）及启动脚本到 `.local/backups/before-erp115-item-remarks-20261127/`，旧JAR保留。当前持久服务为 `.local/releases/backend/erp115-item-remarks-20261127/backend.jar`，tmux `jiugeng-mvp:0.0`；数据库V111 success=1、remark列存在，8080 health返回UP。此前运单运行包记录属于历史状态。
- 完整前后端门禁、累计跨模块回归和视口矩阵仍待用户要求交接时统一执行；本次局部检查不代表全迭代验收。

### 最新追加：统一运单与按运单收货（2026-11-27，本地）

最终本地运行核验：8080进程指向 `erp115-waybills-images-20261127/backend.jar`，`curl --noproxy '*' --max-time 2 -fsS http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`。首次respawn时旧pane仍在退出，确认其已dead且端口空闲后重启成功；无竞争实例。

PJM确认继续并入ERP-115跨前后端范围，Codex独占写槽，累计28个变更文件均本轮所有；没有新的提交/发布授权。下方“填写物流/批次独立入口”属于已被本次方案替代的实施历史。

- 采购列表只保留“管理运单”，通过一次批量摘要请求展示当前页真实运单，详情入口也统一。每张运单绑定商品、发货数量及已收数量；可修改运单资料和分配数量。修改不能低于已收数量、超过扣除其他运单后的可分配数量、移除已收商品；重复单号禁止重新登记。后端保留订单行锁、订单/运单版本核对，修改请求使用既有purchase_write_request表幂等，不新增迁移。
- 已有运单后，旧PUT单据物流接口返回409 PURCHASE_UNIFIED_LOGISTICS_REQUIRED，避免旧客户端继续写独立物流。历史单据物流保留只读；无运单时首次登记带入旧资料，由用户明确分配数量。历史图片经CatalogImageGateway.copyOrderWaybill验证原订单归属后复制独立副本，原图/原引用保留，重试不会重复复制。已有收货不回填、不重复入库。
- PurchaseReceiveFlow取消批次下拉，所有运单直接分块；每块独立填写数量、时间、备注并确认。一次收货只提交该运单；成功后刷新进度、保留其他草稿，未完成订单继续留在弹窗。未知结果只允许重试对应原请求，其他块暂时锁定；权限、超量、单位、并发和库存事务仍由后端校验。首页通过同一组件更新待接收列表，采购详情同步刷新。无运单订单保留直接实物收货路径；已有运单但尚未分配的余量需登记对应运单后接收。
- 后端 `./mvnw -q -Dtest=PurchaseControllerTest package`：28项通过，覆盖旧物流写入阻断、重复单号、已收下界/其他运单占用、编辑与收货幂等、摘要接口、权限、历史图片独立复制及原引用保留。旧测试将第二张运单复用同一单号的夹具改为不同单号，超量用例仍有效。
- 前端 `pnpm exec vitest run src/components/PurchaseReceiveFlow.test.ts src/components/PurchaseShipmentsDialog.test.ts src/components/DashboardPurchaseReceipts.test.ts src/views/PurchasesView.test.ts`：27项通过；搜索测试改为触发表单submit（脱离DOM的测试挂载不自动触发默认submit），包含两运单隔离、其他草稿保留、原请求恢复/锁定、编辑已收下界等。相关10个文件ESLint及 `pnpm exec vue-tsc --noEmit`通过。
- `node .local/erp115-waybill-unified-ui.cjs` 使用本地拦截合成数据，核对单一入口、编辑既有运单、两块收货且无下拉、分别提交2/3数量、另一草稿保留，合计收5、页面异常0；`.local/erp115-unified-manager.png`、`.local/erp115-waybill-receive.png`已目视检查。未拿真实业务单做收货测试。
- 当前本地运行包 `.local/releases/backend/erp115-waybills-images-20261127/backend.jar`；原包与 `.local/backups/before-erp115-waybill-images-20261127/run-backend.sh`保留，启动配置只换JAR，数据隔离不变，无数据库迁移。受影响完整门禁/全宽度矩阵仍等用户交接统一执行；未提交/推送/部署。

采购历史与发货批次追加（2026-11-27，本地实现）：新增 `frontend/src/utils/purchaseHistory.ts` 业务白名单格式化，采购详情通过共享历史表的purchase模式使用；隐藏ID、请求标识、版本及冗余PO编号，创建只展示非空业务资料，真实修改逐字段显示前后值，商品数量/单价独立对比，新增/删除商品、运单图片更换和收货摘要保留。批次历史里的商品引用映射到采购明细名称，找不到时显示“历史商品”，不回退到原始JSON或ID。历史数据库不变，材料/产品历史默认模式不变。

`PurchaseShipmentsDialog.vue` 重排为品名/供应商摘要、批次卡片、首批空状态和登记表单；批次卡展示日期/包裹/物流/逐商品已收进度。表单支持填入未分配余量、取消登记保护和移除本次运单图，保存/待确认恢复沿用原载荷。修复此登记入口仍直接调用crypto.randomUUID的问题，改用既有createRequestId兼容工具；日期、包裹数、备注纳入未保存保护。仅本地，累计19个变更文件均本轮所有，无提交/发布。

定向验证：`cd frontend && pnpm exec vitest run src/utils/purchaseHistory.test.ts src/components/PurchaseShipmentsDialog.test.ts src/components/ProductHistoryTable.test.ts`，11项通过（创建记录断言首次把不渲染的before占位也计入，现初始before为空并通过）。`pnpm exec eslint src/utils/purchaseHistory.ts src/utils/purchaseHistory.test.ts src/components/ProductHistoryTable.vue src/views/PurchaseOrderDetailView.vue src/components/PurchaseShipmentsDialog.vue src/components/PurchaseShipmentsDialog.test.ts`、`pnpm exec vue-tsc --noEmit`、`git diff --check`通过。`node .local/erp115-history-shipment-ui.cjs` 使用本地拦截合成数据检查空状态、填入余量、已有批次和业务历史，页面异常0；四张`.local/erp115-shipments-*.png`/`.local/erp115-purchase-history.png`截图已目视检查。完整门禁与宽度矩阵仍留待用户交接。

物流空状态/弹窗追加修正（2026-11-27）：移除操作分隔竖线，操作栏使用不换行的内容宽度并保留列最小宽，修复“填写物流”较长时第二入口折行的问题。`PurchaseLogisticsDialog.vue` 顶部改为品名与供应商，逐项展示商品名称，多商品区域限高滚动，去掉PO编号。累计12个未提交文件，均ERP-115本轮。`cd frontend && pnpm exec eslint src/views/PurchasesView.vue src/components/PurchaseLogisticsDialog.vue --fix`通过；再次执行 `node .local/erp115-logistics-layout.cjs`：三种物流状态同排且左对齐，1000px窄视口同排检查通过，弹窗显示合成品名/供应商且无PO编号，页面异常0。列表与弹窗截图已目视检查；完整门禁待交接，无提交/发布。

物流列排版修订（2026-11-27）：上版按钮偏右源于全局 `.data-table button { align-self:end }`。现改为左对齐摘要、独立横向操作栏，编辑/填写与批次入口同排，移除大按钮和箭头。`cd frontend && pnpm exec eslint src/views/PurchasesView.vue --fix`通过。针对实际样式故障执行 `node .local/erp115-logistics-layout.cjs`：1440×900下使用本地拦截的三条合成数据，运单号/空资料/图片运单三种状态均首按钮左对齐、操作同排，摘要高度72/28/51px，页面异常0。`.local/erp115-logistics-layout.png`已目视检查；未接触业务数据，完整门禁仍留待交接。

用户反馈编辑未修改直接保存仍生成变更记录、正常保存出现“结果待确认”。PJM确认DEL-057编辑已结束，授予Codex独占本地修复槽；从干净且与origin/main一致的 `45b7f5822da1fd9222ba3cda17d995860a4d17db` 建立 `fix/ERP-115-material-save-idempotency`。未提交/推送/发布，本轮没有新的发布授权。

- 根因1：`MaterialService.update` 无条件更新版本、时间和主数据审计；聚合保存也无条件替换供应商并追加关系审计，甚至空关系也写入。
- 修复：编辑器无改动时保存按钮置灰，修改后启用、改回原值再次置灰；待确认原请求仍可重试。程序触发原样提交仍不发写请求；后端经验证规范化后比较主数据，相同则保留版本/时间/审计。供应商按ID排序后比较关系字段，空串/null等价，无变化不替换关系；真实主数据/关系修改仍记录。仅成本变化时保留对应成本审计并更新档案时间/版本，使列表排序与并发保护继续有效；幂等请求记录和原请求恢复机制保留。既有历史审计未修改。
- 根因2：提交前为幂等恢复缓存原请求，UI只要存在pending就显示“保存结果待确认”，导致正常在途请求也出现警告。
- 修复：在途请求显示“保存中”，不显示待确认警告或“稍后确认”；只在请求结果不明/恢复遗留请求且未在提交时显示。确定的校验失败清除pending并显示具体错误；真实超时保留原载荷重试，不能为去提示而取消防重复保护。未读取生产请求日志，本次不推断线上某次持续错误的具体HTTP原因。

后续交互调整：无改动保存置灰已本地实现，补充按钮启用/还原断言，待本轮交接统一验证；下列通过结果属于此前修复。

采购管理追加（2026-11-27）：PJM确认沿用ERP-115及独占写槽。辅料tab置首且无指定type时默认辅料，显式产品/日常物品链接保持原类型，键盘切换顺序同步。移除重复页头和列表业务说明，新建移至列表操作栏最左；移除行内供应商“筛选”和刷新，保留供应商详情入口。搜索栏增加独立供应商选择，复用PurchasePicker的分页搜索；筛选模式不限制启用状态或现有业务类别，建单模式仍只选当前类别启用供应商。选择条件后点击搜索应用，重置/移除条件保留。创建日期、预计交期分别使用DatePicker范围绑定，独立弹性容器防止全局label规则挤压；窄屏换行。搜索/新建绿色，更多筛选浅蓝，重置文字样式。

采购列表同轮细化（2026-11-27）：删除“清空选择”按钮（表头及单行反选仍保留）；供应商详情入口改灰色下划线，列表隐藏PO编号，详情/导出/搜索标识保留。商品改48px原尺寸图片与名称/规格对齐、72px行单元，数量同高，多项轻分隔；取消单项数量尾注。物流列去除两行未填写占位，空资料直接填写，已有公司/单号/运单图片标记按层次显示，查看/编辑沿用权限和取消状态限制；将“批次 / 多运单”入口从更多菜单移到物流列，不变更原单据物流或批次数据。仅模板/CSS改动；`cd frontend && pnpm exec eslint src/views/PurchasesView.vue --fix`及`git diff --check`通过，视觉验证按约定留待交接，覆盖空物流/公司信息/图片运单、只读/取消订单、多商品对齐。

本次新增变更文件：`PurchasesView.vue`、`PurchasesView.test.ts`、`PurchasePicker.vue`；累计11个文件均本轮所有。`cd frontend && pnpm exec eslint src/views/PurchasesView.vue src/components/PurchasePicker.vue src/views/PurchasesView.test.ts --fix`通过；`git diff --check`通过。新增默认tab/供应商筛选及日期范围绑定回归用例，更新原刷新失败用例为搜索失败；本次未运行回归或完整门禁。待用户请求交接时统一执行累计前端检查与日期展开、窄屏、供应商搜索/重置视觉验证；未提交/推送/部署。


定向检查（实际bug修复，非完整迭代回归）：

- `frontend`：`pnpm exec vitest run src/components/MaterialEditor.test.ts`，15项通过；覆盖无改动不发写、正常在途不警告、真实超时重用请求、确定失败、历史价格精度及旧请求恢复。
- `frontend`：`pnpm exec eslint src/components/MaterialEditor.vue src/components/MaterialEditor.test.ts`、`pnpm exec vue-tsc --noEmit` 通过。
- 后端：`./mvnw -q -Dtest=MaterialCloseoutTest package`，15项通过并产出本地运行包；覆盖不变版本/时间/审计、关系顺序与空值等价、真实修改/成本/权限/事务回滚及幂等。首次新增测试使用三位小数价格被现有两位规则拒绝，已修正为合法等值5.6后通过。
- 无数据库迁移。旧JAR保留于原目录，旧启动脚本备份 `.local/backups/before-erp115-20261127/`；仅替换JAR路径为 `.local/releases/backend/erp115-20261127/backend.jar`，保留全部本地数据隔离项，沿用tmux定向重启。`curl --noproxy '*' --max-time 5 -fsS http://127.0.0.1:8080/actuator/health` 返回UP；`git diff --check` 与三份维护文档本地链接路径检查通过，最终工作区仅本任务8个文件。
- 完整前端 `pnpm quality`、后端 `./mvnw clean verify` 和累计UI验收留到用户要求交接时统一执行；不跟踪线上发布。


## DEL-057 PJM发布执行（2026-11-26）

- 38项交接指纹全部匹配，门禁日志已核实；后端只读复核未发现阻断。保留本地服务及隔离数据，不重复有效的本地全套门禁。
- 原子提交 `abfd2f6d51d551e0cc03721d822e6cc3dbf50e5b`，经 [PR #33](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/33) 五项检查受保护合入应用main `38ec537461c0ac6e13780120391bdf849f2e8449`。
- [PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45846449230) 成功：后端460项、零失败/错误、1条件OSS跳过，前端174文件812测试，浏览器20项通过。
- [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45847167342) 已自动启动，实际部署结果待核验。V110新增表/索引，不删除历史数据；不包含或回灌本地生产快照、私有配置、备份或图片。
- 官网/Caddy分流未改。最后的接收器启动窗口TERM/KILL修正已合入，但没有新主机同步回执，不宣称服务器已安装该最后版本；此前180秒空闲/600秒接收限制及进度日志已有安装证据。

发布核验：上述Production最终success，实际deploy非skipped。北京时间23:21:00接收82,844,677字节完成（69秒），23:21:06数据库备份完成，23:21:35部署健康与版本验证通过。PJM独立读取ERP HTTPS `/version.json`：HTTP200，精确匹配应用main；官网HTTP200且摘要仍 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`。[应用main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45847167358) 也已通过。

V110仅有精确构建、生产备份与应用启动校验的间接证据，未直查生产Flyway表，不宣称逐条数据库核验。本次未修改官网/Caddy或本地隔离配置，应用已上线；纯文档归档不再触发ERP部署，因此最终文档main与应用入口SHA可不同。接收器最终脚本安装回执及官网自动服务器投递仍是独立未闭合项，不影响本次已验证应用部署事实。

本节覆盖下方交接时“全部未提交/待部署”的阶段记录。原始运行日志保存 `/tmp/del057-production.log`，不随代码上传。

## 当前发布交接：ERP-113 / ERP-114（2026-11-26）

用户已要求提交远端main并部署。Codex本地统一验证完成，精确范围、分支/基线、V110迁移、文件清单和发布边界见[DEL-057交接](../../deliverables/pjm/ERP113_ERP114_RELEASE_HANDOFF_2026-11-26.md)。前端174文件/812测试及lint/类型/构建通过；后端460项（459通过、1项外部OSS探针跳过）；原有3个浏览器场景与新增3个三尺寸场景通过，采购30px居中备注导出已复核，diff/文档路径检查通过。新增浏览器用例的夹具/横向滚动断言修正已复查，应用完整门禁无需重跑。

全部仍未提交，基线 `662501194946f48272fba0c7a4912668282b55d8`、分支 `fix/del056-receiver-startup-cleanup`。正式交接消息接受后PJM独占接管提交、PR合并、CI/CD与线上结果核验，Codex停止写入并不跟踪发布。本地服务和生产快照隔离配置保留，数据/凭据/备份不随提交发布。下方“未授权/待统一验证”均为实施期间历史状态；不覆盖本节最终交接。


## ERP-114 辅料库存操作与流水（2026-11-26，本地已实现，待迭代统一验证）

PJM 明确继续授予 Codex 独占写入槽，与 ERP-113 同轮，保留数据同步文档及采购备注30px改动。分支 `fix/del056-receiver-startup-cleanup`，基线 `662501194946f48272fba0c7a4912668282b55d8`；全部未提交、未推送、未部署。当前工作区改动均属已授权累计迭代。

- 独立库存流水移除顶部返回/说明卡片，辅料列优先显示名称。独立流水和辅料库存弹窗共用 `InventoryReason.vue`；采购收货单号点击后按实际收货流水关联查采购单，同页跳转保留登录态；需采购读取和库存读取权限，失败可重试，不按备注猜测订单 ID。
- 库存弹窗只提供入库/出库，移除包装换算和安全库存设置；预计结存收紧到数量右侧。旧盘盈/盘亏历史仍可读，已保存的待确认调整继续按原载荷重试。新增请求使用兼容 HTTP 环境的 `createRequestId`。
- 操作原因复用 `EditableSelect`，可输入、选择和删除历史候选。删除仅隐藏候选，不删除/修改历史流水；再次用该原因成功创建新人工入出库会恢复候选，幂等重放不恢复；采购收货自动原因不进入候选。
- 辅料列表库存列直接编辑安全库存，保留单位精度、权限、停用保护、失败重试和未保存离开提示；编辑期间阻止筛选/分页刷新隐藏当前编辑行。
- 后端新增 `/api/v1/inventory/reason-options`、`/reason-options/remove` 和采购模块 `/api/v1/purchases/inventory-transactions/{id}/order`。V110 新增候选隐藏表及收货关联索引，未跨模块引用内部类型，未删除任何业务历史。

针对新增持久化/跳转与原请求恢复风险执行定向检查（非完整交接门禁）：

- `pnpm exec vitest run src/components/InventoryReason.test.ts src/components/MaterialInventoryDialog.test.ts src/views/MaterialsView.test.ts src/views/InventoryLedgerView.test.ts`：已有三个文件14项通过；新原因组件测试首次因测试文件缺括号未解析，补齐后 `pnpm exec vitest run src/components/InventoryReason.test.ts` 3项通过，合计17项。后续只补筛选函数的安全库存编辑保护，完整门禁待交接。
- `pnpm exec vue-tsc --noEmit`：通过。`pnpm exec eslint src/api/inventoryOptions.ts src/api/purchases.ts src/components/InventoryReason.vue src/components/InventoryReason.test.ts src/components/MaterialInventoryDialog.vue src/components/MaterialInventoryDialog.test.ts src/views/InventoryLedgerView.vue src/views/InventoryLedgerView.test.ts src/views/MaterialsManagement.vue src/views/MaterialsView.test.ts`：通过。
- 后端 `./mvnw -q '-Dtest=InventoryControllerTest#reasonOptionsPreserveLedgerAndRespectPermissions,PurchaseControllerTest#inventoryLinkResolvesReceiptAndRequiresPermissions' test`：2项通过，0失败/错误；涵盖删除候选保留流水、重复隐藏/幂等恢复、真实收货关联、404/权限/未登录。`./mvnw -q -DskipTests package` 产出本地运行包（未执行完整测试）。
- 本地更新前使用容器 `mysqldump --single-transaction --quick --no-tablespaces --hex-blob --routines --triggers --set-gtid-purged=OFF` 备份运行数据库，gzip校验通过；备份和旧JAR/私有配置保留于 `.local/backups/before-erp114-20261126/`，均未入Git。新运行包 `.local/releases/backend/erp114-20261126/backend.jar`，仅替换既有启动脚本JAR路径，保留生产快照隔离配置。原本地8080进程定向停止后在 `jiugeng-mvp:0.0` 重启；health为UP，schema110成功且新表/索引存在，未登录原因接口401，前端5173为200。

- `git diff --check` 通过；三份维护文档共76个本地链接路径检查通过。运行脚本与备份逐字对比确认仅JAR路径变化；`git status --short` 仅包含当前已授权累计迭代，无无关改动。

待用户要求交接时合并执行前端 `pnpm quality`、后端 `./mvnw clean verify` 和受影响页面布局/交互验收，包含候选删除、采购跳转、列表安全库存、旧待确认请求及ERP-113长备注导出。本轮未做浏览器视觉验收，不把局部测试或服务健康等同于业务验收；无需跟踪线上发布。


### ERP-114 同轮追加：辅料列表与详情（2026-11-26）

PJM 再次确认 Codex 独占同轮补充写入，分支/基线不变，未提交/发布。

- 表头与行勾选统一44px居中列、16px勾选框；批量删除改为浅红底、红色边框/文字及选中数量。详情基础资料使用紧凑并排字段，备注独立一行，成本价显示两位小数。
- 辅料模式的历史展示隐藏内部ID/版本；创建和导入创建只显示已填初始值，不重复“未填写→”，受控图片用“已设置图片”代替资产ID；修改保留前后差异和清空值。其他模块的共享历史表默认展示不变。
- 安全库存原本已记录 `INVENTORY_SAFETY_STOCK_UPDATE` 审计，遗漏原因是辅料历史只查 `AUXILIARY_MATERIAL`。通过 IAM 公共审计接口增加限定资源类型/操作的组合查询，在数据库统一排序、分页、计数；有库存读权限时加入该辅料已有安全库存记录，不重写/补造历史，也不混入其他库存动作。权限模型中 `materials.read` 本身依赖 `inventory.read`；读取不等于可修改。
- 新增 `materialHistory` 格式化及共享历史表选择性渲染用例；`pnpm exec vitest run src/utils/materialHistory.test.ts src/components/ProductHistoryTable.test.ts` 3项通过，`pnpm exec vue-tsc --noEmit` 通过。此次变更文件定向 ESLint 修整通过。
- 合成数据浏览器定向复核：`node .local/erp114-detail-ui.cjs`，1280×800单尺寸，勾选中心差小于1px、删除按钮字色/底色断言通过，创建记录无内部ID/多余箭头、安全库存差异保留，页面JS错误0；基础资料和历史截图已目视复核，保留于 `.local/erp114-material-basic.png`、`.local/erp114-material-history.png`。只拦截合成API，不使用或修改实际业务数据；初次脚本误拦截Vite源码路径，改为仅拦截 `/api/v1/` 后通过。
- 后端新增定向用例覆盖历史安全库存、跨页计数/无重复、其他辅料/动作隔离、只读用户禁止修改及未登录限制。首次用例的审计操作者、创建附属事件计数和权限依赖假设不符现有契约，已修正测试数据/预期；最终运行结果和本地运行包更新见下条。
- 最终后端 `./mvnw -q '-Dtest=MaterialCloseoutTest#materialHistoryIncludesExistingSafetyChangesWithCorrectPagingAndPermissions' package` 通过：1项、0失败/错误，产物已更新至 `.local/releases/backend/erp114-detail-20261126/backend.jar`。本次无新增迁移，schema仍110；原ERP-114运行包保留，旧启动脚本备份于 `.local/backups/before-erp114-detail-20261126/`。仅替换启动脚本JAR路径，保留存储/后台任务隔离，定向重启 `jiugeng-mvp:0.0` 后health返回UP。
- 最终定向ESLint、`git diff --check` 和维护文档链接路径检查通过；所有未提交文件仍为已授权累计迭代。前述“未做浏览器验收”仅指首批范围，本次追加仅做上述单尺寸合成数据复核，完整门禁及累计范围验收仍待用户交接指令。



### ERP-114 安全库存改为锚定浮层（2026-11-26，同轮追加）

PJM 确认继续独占同轮前端写入。按用户附件，将列表行内展开替换为原生顶层 popover：输入/单位、保存和取消同排，下方小字显示当前值。表格保留原值和高度，浮层随滚动/窗口变化定位并避开视口边缘；Esc/取消关闭，有输入草稿时点击外部保留内容，既有离开确认与失败重试保留。保存后静默刷新列表并保持滚动位置，避免加载提示挤动表格。本次仅前端修改，无后端重启或迁移。

- `node .local/erp114-safety-ui.cjs`：1280×800合成数据定向复核通过；浮层打开、取消、保存后三次行位置/尺寸与初始值一致，浮层未越界，页面错误0。截图 `.local/erp114-safety-popover.png` 已目视复核。
- `pnpm exec eslint src/views/MaterialsManagement.vue src/views/MaterialsView.test.ts` 与 `pnpm exec vue-tsc --noEmit` 通过；既有安全库存用例改为表单提交，并增加浮层不在单元格内部的断言，单元测试留待迭代统一执行。`git diff --check` 通过。
- 未提交/推送/部署，保留全部同轮改动；完整门禁仍待交接指令。


- ERP-114 工具栏追加（2026-11-26）：库存流水入口固定靠右，移除手动刷新按钮；既有刷新失败测试改由查询提交触发，保留错误重试。仅本地前端改动，`git diff --check` 通过；按迭代约定不追加全量验证。

- ERP-114 工具栏追加：勾选辅料后批量采购按钮绿色白字，悬停保持绿色；清空勾选恢复默认次要按钮。复用共享选中态，原权限和停用项校验保留；仅本地样式调整，`git diff --check` 通过，待迭代统一验证。

- ERP-114 工具栏追加：按用户要求移除“清空勾选”按钮，保留表头与行勾选的取消选择交互。仅本地模板调整，`git diff --check` 通过，随本轮统一验证。

- ERP-114 列表排序追加（2026-11-26）：辅料列表默认按辅料档案更新时间 `m.updated_at DESC` 排序，时间相同用 `m.id DESC` 保证分页顺序稳定；排序在服务端分页前完成。无迁移，未改历史数据。`./mvnw -q -DskipTests package` 通过，运行包更新至 `.local/releases/backend/erp114-sort-20261126/backend.jar`；原包保留，启动脚本备份于 `.local/backups/before-erp114-sort-20261126/`，仅替换JAR路径，隔离配置不变。在既有tmux定向重启后health为UP，`git diff --check` 通过。未执行测试套件，完整验证仍留待交接。

## ERP-113 采购导出图片备注排版（2026-11-26，本地待统一验证）

PJM 将独占写入槽交给 Codex，明确允许承接数据同步的两份未提交文档，在 `fix/del056-receiver-startup-cleanup`、基线 `662501194946f48272fba0c7a4912668282b55d8` 上继续同一待提交迭代，不切分支或为清锁提交。本次 `frontend/src/ui/purchaseImageExport.ts` 将备注由左对齐改为水平居中，保留垂直居中、红色加粗；字号24px改26px后按用户追加要求再加4px，最终30px，行距36px，换行测量与行高同步调整。UI规范已同步。仅本地实现，未提交/推送/发布；`git diff --check` 通过。按既定节奏未逐项运行完整测试；交接时统一验证短备注、多行长备注与导出图片实际排版，并运行受影响前端门禁。未修改本地服务或数据隔离配置。

## 线上数据同步到本地（2026-11-26，已完成）

用户明确授权用线上快照替换本地全部 ERP 业务数据。PJM 交出本地服务/数据及文档独占写入权，导出期间暂停发布。本次为用户直派数据维护，无新增 ERP 编号；分支 `fix/del056-receiver-startup-cleanup`，基线 `662501194946f48272fba0c7a4912668282b55d8`。仅修改本地数据、忽略的运行配置及本节/接手指南，未提交代码或发布。

- 来源为 2026-11-26 11:02 CST 的生产事务快照，schema 109、121 张表，配套持久目录包括 catalog/dashboard 图片、货代模板和导入暂存。生产只读查询与导出，没有停服、改业务数据或配置。Safari 窗口恢复后通过既有云助手和 Workbench 文件管理下载，未放宽 SSH 权限或设置公开备份地址。
- 下载包 510,781,440 字节，SHA256 `d0f49ee682df22ecb1110adc87e9512fe878b51bf1d2b6b1595add97f1da47de`；压缩包与内层两份文件哈希均匹配。保存在受保护且 Git 忽略的 `.local/backups/prod-sync-20261126-1102/`。先恢复到临时本地库完成检查，确认 25,012 个图片引用零缺失、12 份已有外箱标导出 content 完整，账户默认值加密 key 匹配；未输出业务记录或凭据。
- 预备备份 `.local/backups/before-prod-sync-20261126-0045/` 保留；正式替换前停止本地后端，最终备份位于 `.local/backups/before-prod-sync-20261126-1110/`，包含数据库、图片、导入暂存、私有运行配置/密钥和模板。旧目录也移入该目录保留恢复入口；这是备份，不再参与本地业务运行。
- 最终备份命令：容器 `mysqldump -uroot --single-transaction --quick --no-tablespaces --hex-blob --routines --triggers --set-gtid-purged=OFF jiugeng_erp` 经 gzip 保存，凭据仅从容器已有 secret 读取；四份 gzip 校验及 `shasum -a 256 -c .local/backups/before-prod-sync-20261126-1110/SHA256SUMS` 全部通过。只重建 ERP 容器的 `jiugeng_erp`，同机其他项目 MySQL/Redis 未触及。
- 快照导入后、启动前逐表核对，121 张表记录数全部一致。仅本地清空 `iam_session`、`iam_password_reset_challenge`，原线上账号和密码哈希保留，使用时须重新登录；没有重置密码。验证临时数据库已删除。
- 34,201 个复制文件逐个 SHA256 与下载副本匹配。运行脚本 `.local/runtime/run-backend.sh` 及环境文件改成本地存储；运行进程实际验证 `ERP_STORAGE_PROVIDER=local`、Amazon 采集/仓库同步 false、图片后台刷新 false，且无 OSS 凭据路径。导入暂存改为 `.local/runtime/import-staging`；自动清理 cron 暂停，短信/邮件找回发送入口关闭。不能在后续重启时恢复生产 OSS 或采集开关。
- 沿用原本地 JAR 与 `jiugeng-mvp`，未借数据同步更换应用版本。`sh -n .local/runtime/run-backend.sh` 通过；`curl --noproxy '*' --max-time 5 -fsS http://127.0.0.1:8080/actuator/health` 返回 UP；本地5173登录入口200；未登录产品API401；运行库 schema109、会话和重置令牌均0。一次 Python urllib 健康请求受环境代理影响返回502，显式直连复核成功。未运行全量回归，未代用户执行业务登录/业务验收。

上述为一次性快照，不会与线上自动同步。本地配置/数据/备份均未入 Git；文档 diff 检查与链接校验通过。交接后由 PJM 接回操作权；后续任务需重新确认当前所有权。

## DEL-056 应用上线核验（2026-11-26 00:06 CST）

[恢复Production 45650240074](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45650240074) 最终success，实际deploy非skipped。接收82,836,154字节，耗时66秒，15/30/45/60秒分别累计18,939,904 / 37,584,896 / 56,262,656 / 74,514,432字节，未触发接收超时。00:05:28数据库备份完成，00:05:55 `Deployment verified: 14c67cf04576215a6ae7f95b5c28a467d0ef8fd2`，部署脚本健康与内部版本验证通过。PJM独立读取ERP HTTPS `/version.json` HTTP200并匹配同SHA；官网HTTP200，内容摘要仍ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a。无需新增迁移，未改分流。应用发布已完成，不代表底层网络故障根因已确定。

仍待闭合：main CI45650240148的启动瞬间TERM清理测试失败已定位、修复并推送e0b799eaed9ce03247314ee7ebd26271dff330c6（100次启动测试及9项工具测试通过），但尚未合并或安装主机。新receive.sh SHA256 f28d124dac213958056baff493bfcd53dce0079ab49711edea91b9caaac01102，helper不变。已请求CUA协助会话在无接收进程/锁空闲后备份同步；其操作期间PJM不执行远端写入或部署。创建后续PR时GitHub GraphQL返回内部错误，REST无有效返回，尚未确认PR创建，不能绕过分支保护。官网自动服务器投递仍为独立未闭合项。

## DEL-056 服务器恢复回执（2026-11-25，PJM接回操作槽）

以下为具有原生Safari CUA通道的协助会话回执，PJM未冒称亲自执行云助手操作：

- 只读复核 `t-bj0746xm0iklvr4`（23:54:52 CST）：进程链和starttime匹配，临时包21,823,488字节、两次大小/mtime不变且停滞超过20分钟，旧应用健康。
- 定向清理 `t-bj0746xqoqxf1fk`（23:56:19，ExitCode0）：即时核对PID身份/父子关系/starttime、head stdout包及旧current；备份残包与进程证据，再观察5秒无增长，TERM已确认head及仍存的原会话。结果 `VERIFIED_SESSION_EXITED`、`LOCK_AVAILABLE`、`RECOVERY_CLEANUP_PASS`。未unlink锁、未停应用。
- 备份根目录 `/srv/jiugeng/recovery/del056-20261125-2356/`：残包、processes-before.txt、scripts/receive.sh.previous、helper-previously-absent.txt；旧receive.sh SHA-256 `50f5ad123fd0170378f6ef17dc486bc63964e284f50e52a5409f2bca2c211943`。
- GitHub raw首次下载发生curl35连接重置，尚未安装；改由云助手传递源码，双哈希一致后安装。最终 `t-bj0746xygtkkh6o`（23:58:44，ExitCode0）helper先、receiver后原子替换，均root:root 0755，来自提交 `2fb8852d3a8b59c61d7461d3bd57bffbd5b7ac72`。
- 安装哈希：receive.sh `547ace3a3145a6413dc3641634c82bdc7fc5b02a314df45b52a1f9c35f82082a`；receive_stream.py `c9de4b7935b7ffc9fbdd7e57d248f378f876fb2eb3bd974abbe7902a03131f66`。bash语法、Python AST、15字节EOF和0.2秒idle探针通过，结果 `INSTALLED_HELPER_PROBES_PASS`、`SCRIPTS_INSTALLED_PASS`、`LOCK_AVAILABLE_AFTER_INSTALL`。证据 install-direct-result.txt 位于上述备份根目录。
- 安装后jiugeng/caddy active、health UP，current仍为旧应用 `365892ccb4c5d5eb151420bd0cb7c66c739f8586`；未改Caddy、SSH/sudo、端口、业务数据、应用包或本地仓库。
- 操作槽明确归还后，PJM核对干净分支及五项必需检查，通过 [PR #32](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/32) 受保护合并，应用目标main为 `14c67cf04576215a6ae7f95b5c28a467d0ef8fd2`。[恢复Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45650240074) 自动启动，最终结果待核验。
- 超时补丁避免永久接收残留，不等于解决底层跨境传输。若再次失败，应按进度字节和实际速率选择经校验的稳定产物通道，不循环重试或盲目延长时限。上述回执覆盖此前“未清理/未安装”的阶段描述。

## DEL-056 SSH接收异常诊断与恢复（2026-11-25）

调查会话通过已登录Safari阿里云云助手完成只读诊断（记录 `t-bj0746w71gfhszk`，23:38:59 CST），不是新凭据缺失：23:39生产jiugeng/caddy均active、health UP、current及公网版本仍旧SHA。残留部署链为sshd 90167→sshd 90287→sudo 90290→receive.sh 90291→head 90297；head等待pipe_read，临时包21,823,488字节、mtime23:33:16，磁盘可用35G。此为调查会话报告的时点证据，不代表进程持续存在。

原receive.sh在完整读入stdin后才校验、备份和停服；该证据将异常定位到SSH流接收阶段，尚不能细分网络慢/断流或EOF丢失。恢复前必须重新核对进程身份、包是否停止增长，再定向结束失联接收会话并确认flock自然释放；禁止直接unlink锁或盲目重跑。

PJM已确认Safari控制台标签存在，但当前PJM进程没有屏幕录制/辅助访问权限，Apple Events JavaScript也未启用；原生CUA能力不在当前工具列表。故管理入口可用不等于本会话可执行远程操作。尚未终止任何生产进程、删除锁或重跑发布；需要恢复已有CUA操作通道，不需要提供秘密。

接收层补丁：512MiB上限、180秒空闲/600秒总接收超时、15秒字节进度及TERM/HUP/INT子进程清理；9项发布工具测试通过，包含EOF、断流、持续慢流总时限、超限及TERM后接收子进程退出/临时目录清理。补丁尚未安装服务器，不能宣称远端已生效；当前应用、Caddy、端口及本地服务均未改。

## DEL-056 发布复核（2026-11-25）

累计实施提交 `6a156daf2e6db4a089364d2efc74d90c3b61750e` 经 [PR #30](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/30) 受保护合入应用 main `fc8891cbbd6db4e3eccd6e74c26a6453d54a9d80`。PR与main CI通过：后端457项零失败/错误、1项条件OSS跳过，前端802项，浏览器17项。[Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45640730028) 实际SSH部署因作业30分钟时限于15:33 UTC被取消，未见备份完成/部署验证标记。15:34 UTC后ERP HTTPS仍为旧SHA `365892ccb4c5d5eb151420bd0cb7c66c739f8586`（HTTP200），本轮目标未确认上线。当前管理通道不可用，无法检查服务器实际接收进程与锁；未盲目重跑或绕过锁。恢复管理访问后先检查再安全续跑，发布尚未闭环。

官网独立CI成功；其8个静态源码文件与HTTPS线上逐文件一致，内容摘要仍为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`。当前源码与线上一致，但官网自动服务器投递仍待可用管理通道，未宣称已实现。未修改现有Caddy/域名/IP分流或本地持久服务。本轮无数据库迁移。文档归档已与ERP自动发布路径隔离，避免纯文档重复部署。

完整证据见 [DEL-056发布结果](../../deliverables/pjm/ERP112_MATERIAL_PURCHASE_RELEASE_HANDOFF_2026-11-25.md)。以下交接阶段的“全部未提交”等描述为历史快照，由本节覆盖。

## 当前发布交接：官网、辅料与采购（2026-11-25）

PJM接手补充：已修复成本清空重建复用版本号的并发覆盖问题，无新增迁移；相关31项后端测试通过。新增独立官网CI精确提交产物及ERP发布路径隔离，当前混合提交仍走完整ERP门禁。三个工作流actionlint通过。官网现有内容摘要与源码构建一致；自动服务器投递仍待可用管理通道，不冒充已接通，现网Caddy及域名/IP分流保持。具体证据见DEL-056末尾PJM复核节。

用户已要求“与项目经理交接，把修改内容提交远端main，并部署线上”。累计范围为 ERP-112 官网、辅料成本价/单位/删除/HTTP保存、采购导出备注及表单/首页收货UI；沿用 feature/ERP-112-corporate-website、基线 c410b33a61a60aeb1700ed4501b8ecd9d5e8453f，全部未提交。发布授权覆盖本轮，不代表已合并或上线。

- 完整前端 pnpm quality 通过，171文件802测试、lint/类型/构建通过；后端 ./mvnw clean verify 通过，456项中455通过，OSS联网探针1项跳过。官网2项契约及构建通过；受影响页面1280/800/360宽度的3个浏览器场景通过，局部1440采购/首页截图检查结果复用。
- 官网预览占用4188，浏览器检查采用临时4190并已自动停止；现有本地ERP/MySQL和官网服务保持。无数据库迁移，无本轮线上操作。
- 交接文件：[DEL-056](../../deliverables/pjm/ERP112_MATERIAL_PURCHASE_RELEASE_HANDOFF_2026-11-25.md)，包含完整命令、改动、证据位置及发布边界；统一日志/截图保留 .local/verification/handoff-20261125/。状态与文件归属已检查，无无关修改。文档路径和 git diff --check 在发送前复核。
- 正式交接消息接受后 PJM 独占写入，负责提交、受保护合并main、部署和结果闭合。Codex 不轮询线上发布。PJM 必须保留当前官网/ERP域名及IP分流；官网独立自动发布后续由PJM接管，不能把ERP发布包当官网包。

本节覆盖下方“待交接/未授权”的历史状态；ERP本轮变更尚未发布，官网此前独立上线事实保持原记录。

## 采购表单与首页待接收布局（2026-11-25，同一本地迭代追加）

沿用 feature/ERP-112-corporate-website、基线 c410b33a61a60aeb1700ed4501b8ecd9d5e8453f 及已授权本地迭代，全部未提交、未发布，保留之前官网与辅料改动。

- PurchasesView 与 purchaseManagement.css：新建/编辑/再次采购共用表单，供应商、日期、收货信息在宽屏同排、40px 等高；中窄屏恢复两列/单列。项目选择按钮采用浅底蓝字，取消继承表格旧实心蓝样式；表格按图片/项目/数量/包裹数/价格/税/金额/操作划分列宽，数量和单位组合排列，控件统一40px，金额右对齐，移除操作红字。明细独立滚动，底栏保留合计，表内不重复显示合计。
- DashboardPurchaseReceipts：独立商品摘要样式，以48px原有缩略图和文字横向排列，品名及收货进度上下排列；移除该摘要对固定行高的依赖，长名称自然换行。搜索区域收紧，状态改轻量标签，确认收货用紧凑绿色按钮，宽表保留横向滚动。
- `pnpm exec eslint src/views/PurchasesView.vue src/components/DashboardPurchaseReceipts.vue --fix --max-warnings=0` 与 `pnpm exec vue-tsc --noEmit` 通过。仅做局部视觉诊断：前端目录 `node /tmp/jiugeng-purchase-layout.cjs` 使用本地 Vite、独立 Chromium 和拦截的合成接口数据，1440×900截图已检查；三项顶部控件均40px且同一Y坐标，首页摘要为flex且内容高度未溢出。截图 `/tmp/jiugeng-purchase-editor.png`、`/tmp/jiugeng-dashboard-purchases.png`；未写业务数据。
- 本次仅前端热更新，无后端重启或迁移。完整门禁、手机与不同业务类型的统一浏览器验收仍留交接节点；当前不是完整回归结果。

## 辅料删除与采购图片备注（2026-11-25，同一本地迭代追加）

沿用下节分支、基线和用户授权写入槽，保留已有官网与辅料改动，全部未提交、未发布。

- 辅料列表更多操作的删除文字改红色，使用 body 下的菜单样式覆盖，确保 Teleport 后仍生效。删除检查不再把单纯 material_standard_cost 行作为业务引用；删除未使用辅料时在同一事务清除当前价格并追加审计，保留历史记录，解决旧核价资料的外键阻断。真实库存、采购、产品用量及成本版本引用仍阻止删除；批量任一项失败不删除任何项。不批量清除用户业务数据，无迁移。
- 采购图片导出追加备注列，取采购单备注并带到该单每条明细，红色 #b42318、bold 24px；保留手动换行并按列宽自动换行，行高适配备注，原名称和图片列宽保持。无备注留空，同日不同采购单的备注不混用。
- 定向检查：后端目录 `./mvnw -q -Dtest=MaterialCloseoutTest,CostControllerTest test`：22 项通过，覆盖旧核价删除、审计保留、库存/成本版本引用阻断及批量原子性；`./mvnw -q -DskipTests package` 通过。前端 `pnpm exec vitest run src/ui/purchaseImageExport.test.ts`：3 项通过；`pnpm exec eslint src/ui/purchaseImageExport.ts src/ui/purchaseImageExport.test.ts src/views/MaterialsManagement.vue --max-warnings=0` 通过。类型检查发现测试回调 this 缺少类型，已补 HTMLCanvasElement 后重检。
- 重检 `pnpm exec vue-tsc --noEmit` 通过；`git diff --check` 通过。本地后端新包 `.local/releases/backend/material-delete-price-20261125/backend.jar`，同目录保留 previous-run-backend.sh，上一包保留；继续 tmux jiugeng-mvp 和原 MySQL 配置，进程确认运行新包，backend.pid 已同步，`./scripts/dev/smoke-local-mysql-backend.sh` 通过。完整门禁和真实浏览器图片、菜单验收仍在用户要求交接时统一执行。

## 辅料成本价简化（2026-11-25，本地实现，待统一验收）

用户明确确认 ERP-112 官网已结束编辑，允许辅料修改合入当前本地迭代。沿用 feature/ERP-112-corporate-website，基线 c410b33a61a60aeb1700ed4501b8ecd9d5e8453f；保留 website/ 及已有文档改动。全部未提交，未请求发布，线上不变。

- 去掉核定原因、确认及重新核定勾选；成本价直接填写、修改或清空，基本校验为非负金额、最多两位小数。自动追加辅料变更记录与原成本审计；保留权限、版本冲突及整个表单原子保存，无成本读取权限时隐藏历史金额。
- 成本价不再单独锁定单位；库存、采购、产品用量、成本版本引用仍锁定。未使用辅料修改单位时保留原金额精度、同步计价单位，导入同样处理；未改价格不回写界面舍入值。
- 旧待确认载荷和哈希保持兼容；新增 cost 字段缺省表示不改、null 金额表示清空，并用 simpleCostVersion 阻止旧服务静默丢金额。辅料保存改用已有 HTTP 兼容请求编号工具；其他模块直接 randomUUID 调用不在此次范围。
- 后端目录 `./mvnw -q -Dtest=MaterialCloseoutTest,MaterialControllerTest,CostControllerTest test`：28 项通过。前端目录 `pnpm exec vitest run src/components/MaterialEditor.test.ts src/utils/requestId.test.ts src/utils/productHistory.test.ts`：3 文件 22 项通过。覆盖价格写入/清空、精度、旧哈希重试、权限、回滚、单位修正与真实引用锁定。
- 前端 `pnpm exec eslint src/components/MaterialEditor.vue src/components/MaterialEditor.test.ts src/components/MaterialDetailDialog.vue src/api/materialManagement.ts src/utils/productHistory.ts e2e/operations-closeout.smoke.ts --max-warnings=0`、`pnpm exec vue-tsc --noEmit` 通过。后端 `./mvnw -q -DskipTests package` 通过；最后补齐删除影响预览对成本版本引用的判断，已编译，统一回归待交接。
- 本地沿用 tmux jiugeng-mvp、原 MySQL profile 与配置；数据库 V109/success=1，本次无迁移。旧运行包保留，启动脚本备份 `.local/releases/backend/material-simple-cost-20261125/previous-run-backend.sh`；新包为同目录 backend.jar。Vite 已返回新编辑器，核定原因已移除。
- 本地启动检查：`./scripts/dev/smoke-local-mysql-backend.sh` 通过；`curl -fsS http://127.0.0.1:8080/actuator/health` 返回 UP。进程已确认运行上述新包和 mysql profile，backend.pid 已同步；`git diff --check` 通过。工作区仅本次辅料改动及用户授权保留的官网/文档修改，无暂存或提交。
- 待交接统一执行前端 pnpm quality、后端 ./mvnw clean verify、浏览器新增/编辑/清空/单位修正及历史显示检查；未运行完整回归，业务验收未完成。

## ERP-112 域名与 HTTPS 已启用（2026-11-25 21:54，Asia/Shanghai）

用户明确回复“确认，立即配置”，批准补齐解析、启用三域 HTTPS 并保留 IP/8081。当前仍为 `feature/ERP-112-corporate-website`、HEAD `c410b33a61a60aeb1700ed4501b8ecd9d5e8453f`；全部官网实现及文档未提交、未推送、未合并，无其他任务变更。本节覆盖下方待确认阶段。

- DNS：阿里云新增根域 `@` 与 `erp` 的 A 记录，指向用户指定的既有服务器，TTL 10分钟；原 `www` A 记录保留。Google Public DNS HTTPS 查询三域均返回同一目标地址、TTL600。本机早期普通 DNS 查询仍见旧缓存，未据此否定控制台提交结果。
- 路由：`https://jiugengerp.cn/` 为官网，`https://www.jiugengerp.cn/` 301到根域且保留路径/查询，`https://erp.jiugengerp.cn/` 为原ERP。三域HTTP均301到对应HTTPS；IP的HTTP官网与8081 ERP继续可用。内部8080/4173、业务包、数据库及上传文件未改动。
- 启用：核对现用配置 SHA 与备份相同，`caddy validate --config /srv/jiugeng-website/backups/domains-20261125-182024/Caddyfile.domains --adapter caddyfile` 通过；原子替换 `/etc/caddy/Caddyfile`，`systemctl reload caddy` 与 `systemctl is-active --quiet caddy` 通过。21:52:28 云助手 ExitCode0、`DOMAINS_ENABLED_IP_PROBES_PASS`，没有重启ERP后端或修改已有安全组规则；443原已放行。
- TLS：三域系统信任链及主机名校验通过，证书有效期至2027-02-23；Caddy已启用自动证书管理/续期，未来续期结果尚未发生。证书私钥未读取或导出。
- 验收：21:54:14 云助手 Python `ssl.create_default_context` + `http.client` 检查三域TLS、HTTP跳转、www HTTPS路径与查询保留、官网四项资源200/未知路径及API404、ERP登录/深链接200/匿名`/api/v1/auth/me`401、IP及4173版本一致、未知HTTP Host404，输出 `ALL_DOMAIN_CHECKS_PASS`（ExitCode0）。结果保存在上述备份目录 `verification-https.txt`。
- 外网：Safari官网与ERP登录页均显示安全连接，截图已保存本地交付目录；本机 Python `urllib.request.urlopen` 验证根域官网版本和ERP版本均200，www版本URL保留查询参数跳到根域后200。官网内容摘要仍为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`，ERP版本仍为 `365892ccb4c5d5eb151420bd0cb7c66c739f8586`。
- 维护：域名配置回退用上述目录 `Caddyfile.original`，校验后恢复并reload可回到原IP入口；当前DNS新增记录另由控制台管理。后续自动CI/CD仍归PJM。已登录的业务写入、附件读写和业务验收未代验；用户未提供可核实的公开备案号，本轮未编造或新增页脚编号。

## ERP-112 域名配置准备（2026-11-25 18:20，历史阶段）

用户告知备案通过并授权配置域名，继续当前 ERP-112 写入槽与原基线，现有未提交修改均为本任务。阿里云 DNS 控制台核对仅有 `www` A 记录，根域和 `erp` 尚无记录；目标安全组已有 IPv4 TCP443 允许规则。拟补根域/ERP 两条 A 记录，启用根域官网、www 保留路径跳根域、ERP 子域完整应用及三域 HTTP→HTTPS；保留既有 IP/8081 入口。

服务器已备份到 `/srv/jiugeng-website/backups/domains-20261125-182024/`，包含 `Caddyfile.original`、`original.sha256`、`Caddyfile.domains`。云助手 `caddy validate --config <Caddyfile.domains> --adapter caddyfile` ExitCode 0，尚未替换现用配置或 reload。配置将全局 `auto_https off` 改为 `disable_redirects`，显式配置域名跳转，同时保留 IP HTTP 行为。`website/deploy/domains.caddy.example` 同步三域规则；本地 `python3 -` 拼合四个模板后运行 `caddy adapt --adapter caddyfile` 通过，`git diff --check` 通过。DNS 添加根域表单已填写但未提交。

浏览器工具对网络路由变更要求提交前确认，本轮已发一次批量确认卡片，等待用户答复；未用前一轮8081的确认替代本次新域名操作。域名尚未上线、证书尚未签发。收到确认后提交两条解析、启用上述已校验配置，再检查 TLS、重定向、官网404、ERP版本/匿名鉴权与旧IP入口。用户未提供可核实的备案号，本轮未添加猜测编号。

## ERP-112 首次上线与 IP 入口切换完成（2026-11-25 17:43，Asia/Shanghai）

用户直接授权 Codex 负责首次部署、服务器配置，并在提交前确认“放行 8081 并完成切换”；后续自动 CI/CD 由 PJM 负责。本节覆盖下方“等待管理通道 / 暂存 / 待备案 / 尚未切换”的历史阶段描述。域名、DNS 和证书仍按用户安排留到备案通过后配置。

- 工作区：`feature/ERP-112-corporate-website`，HEAD/基线 `c410b33a61a60aeb1700ed4501b8ecd9d5e8453f`，官网实现与文档仍未提交、未推送、未合并。首次上线通过用户已登录的阿里云云助手执行，不是 GitHub Production 流程。全部修改归 ERP-112，无其他任务修改。
- 实际配置：默认公网 IP 的 HTTP 80 返回独立官网；指定 IP 的 HTTP 8081 提供原 ERP 前端和 `/api/*` 到原内部 8080 的代理。未知 Host 返回 404。原 4173 回环探针和 ERP 应用包、数据、上传文件均未改动，未重启 ERP 后端。
- 网络：目标实例安全组已新增允许 IPv4 TCP 8081、来源 `0.0.0.0/0`；既有规则保留。主机 UFW 检查为 inactive，本轮未启停主机防火墙。此次只配置用户确认的 IPv4 入口。
- 备份：服务器 `/srv/jiugeng-website/backups/20261125-173820/` 保留 `Caddyfile.original`、`original.sha256`、`Caddyfile.phase1`（旧入口加 ERP 8081）、`Caddyfile.phase2`（官网80加 ERP8081）。两阶段完整配置均经 `caddy validate --config <阶段文件> --adapter caddyfile` 通过，原子替换 `/etc/caddy/Caddyfile` 后执行 `systemctl reload caddy`。
- 执行证据：17:38:21 第一阶段云助手 ExitCode 0；Safari 从公网打开 8081，显示 ERP 登录页后再切默认入口。17:42:30 第二阶段 ExitCode 0，输出 `WEBSITE_AND_ERP_CHECKS_PASS`。中途一次验收误用了不存在的 `/api/auth/me`，脚本自动恢复第一阶段；核对代码改为 `/api/v1/auth/me` 后复验通过，匿名状态为 401。
- 生产检查：Python `urllib.request` 对回环地址携带实际 Host，官网首页含真实公司名称和已确认联系方式；CSS/JS/两项 SVG/版本文件均为200；未知路径和官网 API 路径为404；ERP `/login` 为200、`/version.json` 与原4173逐字节一致；未知 Host 在80/8081均为404。Safari 外网已目视默认 IP 的官网完整首屏、主体与联系方式，以及8081的登录页。
- 官网内容版本：`ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`，生产 `website-version.json` 一致。ERP `/version.json` 保持 `365892ccb4c5d5eb151420bd0cb7c66c739f8586`。本次只更新入口，不把仓库文档基线当成 ERP 新版本。
- 验证边界：未替用户登录或进行真实业务写入；图片/PDF/上传下载的已登录业务验收仍待使用方确认。官网已有本地四宽度 Chromium 检查与本轮 Safari 外网目视，不声称完成 Edge 或全部跨浏览器验收。未发送测试邮件或拨打电话。
- 本轮收尾：根目录 `git diff --check` 通过；`python3 -` 内联 Markdown 路径检查通过（官网 README、接手指南、状态报告共77个本地链接）。最终仅 `website/` 与两份上述维护文档有本任务修改，无暂存或其他任务变更；未因入口配置变化重跑不受影响的 ERP 应用门禁。
- 后续：PJM 接管自动构建、官网独立发布/回退及工作流路径隔离，合并前注意现有 main push 会触发 ERP Production。当前源码未提交；本节不代表业务验收，也不授予其他代理并行写入权。维护入口见[官网说明](../../website/README.md)。

## ERP-112 双 IP 入口预演（2026-11-25，历史阶段）

用户确认默认 IP 提供官网，IP:8081 提供 ERP，域名配置留到备案通过。目标 ECS 的官网 config-pending 目录已保存独立 IP 路由片段。生产机云助手单次回环预演通过：首页与官网静态产物一致，/api/test 返回官网 404；临时绑定回环 8081 的 ERP 首页、/home、/version.json 与原 4173 入口逐字节一致，匿名业务 API 返回 401 或 403。未验证已登录业务操作。预演监听已退出，公网入口尚未切换，域名未配置。[阿里云对 IP 网站的备案说明](https://help.aliyun.com/zh/icp-filing/basic-icp-service/product-overview/icp-filing-requirements-for-a-regular-website)明确涵盖中国内地 IP 对外提供服务；按接入商规则等待首次备案获批。获准公开后先验证 ERP 替代入口，再切默认 IP。

## ERP-112 官网首次部署进展（2026-11-25，生产机已暂存，待备案）

Codex 使用已登录的阿里云控制台，核对北京目标 ECS 与既有入口一致。云助手发送官网 ZIP 至单台实例成功，主机通过 `sha256sum -c` 和 ZIP 逐文件比对。内容版本为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`。独立版本目录在 `/srv/jiugeng-website/releases/<内容摘要>/`，专用 `current` 指向该版本，待启用片段在 `/srv/jiugeng-website/config-pending/website-<内容摘要>.caddy`。检查 Caddy 账号可读、现用 Caddy 服务 active 及现有 ERP 回环版本探针可读。

生产机预演：初次 `caddy validate --config <临时配置>` 因本机预演使用的 `persist_config off` 不受服务器版本支持而退出。移除此测试选项，使用临时 XDG 目录隔离，在同机执行校验与回环 Caddy 服务测试，云助手返回成功；首页、版本文件字节一致，/api/test 返回官网 404 页面。临时服务已随命令退出。生产 Caddy 主服务、DNS、安全组和原 ERP 公网入口未切换。

同一账号「我的备案」显示进行中的首次备案订单处于管局审核，页面显示已提交 12 个工作日。按[接入商的首次备案开放规则](https://help.aliyun.com/zh/icp-filing/the-influence-of-the-record-during-the-site-visit)，待核准票据、域名及实际备案号后再更新页脚和产物，继续正式入口验证与切换。后续自动 CI/CD 仍归 PJM。以下“等待生产管理通道”为前一阶段记录。

## ERP-112 官网首次部署（2026-11-25，等待生产管理通道）

用户最新授权 Codex 执行首次部署和服务器配置，后续自动 CI/CD 归 PJM。沿用官网开发分支与基线，改动未提交。首次部署配置与回退步骤见[官网部署说明](../../website/README.md)。官网内容 SHA-256 为 `ae09c183535a6ecfd9e432ba87cb7c073d3e37b109c4e2846b81451cbe784d5a`，此次 ZIP 的 SHA-256 为 `a53d24102692bbc577d260c200dc465707dbbfbfb68b91e3da2de2963aee05dd`。

`python3 website/build.py` 与 `python3 -m unittest discover -s website/tests -v` 通过（2 项）。`node /tmp/erp112-preview.cjs`、`node /tmp/erp112-contact-check.cjs`、`node /tmp/erp112-release-browser.cjs` 通过。Chromium 在 1280/800/360/320 四种宽度模拟 100ms 延迟、200000 字节/秒下载，首次内容绘制 320–328ms，传输 19362 字节；Safari、Edge 实机与外网体验尚待验。Caddy v2.11.7 在本机完成四个模板的组合解析和官网片段运行验证，产物逐文件读取一致，未知路径与 /api/test 均为官网 404。公网 DNS 只读查询：根域无 A/AAAA，www 有 A，ERP 子域 NXDOMAIN。尚未核实域名接入/备案放行状态。

本机 SSH agent 无已加载身份，可见云控制台要求登录，项目已有 ERP 部署账号只允许应用接收命令。已请求生产管理通道。生产应用、DNS、监听和安全组尚未操作，待接入后按官网说明核查并执行。恢复任务时检查当前分支与工作区归属，并以目标入口核验作为上线依据。

## ERP-112 九更官网本地开发（2026-11-25）

用户授权开发，PJM 已从干净 main `c410b33a61a60aeb1700ed4501b8ecd9d5e8453f` 将唯一写入槽交给 Codex。当前分支 `feature/ERP-112-corporate-website`，本地未提交。用户确认法定全称为厦门九更网络科技有限公司，并于本轮补充授权展示合作邮箱与手机号。合作区提供邮件、拨号链接及复制反馈。本期采用 DEL-054 约定的独立展示版式。首页、原创标识及海港插画、移动导航、无效地址页面、搜索索引文件和独立构建预览见[官网开发说明](../../website/README.md)。

局部验证：`python3 website/build.py` 生成独立静态产物；`python3 -m unittest discover -s website/tests -v` 两项通过；`node /tmp/erp112-preview.cjs` 通过 Chromium 1280×800 首屏渲染、320px 手机菜单/焦点/锚点/横向溢出检查及接口和未知路径返回真实 404，桌面截图已目视。联系方式追加后重新构建并复验两项契约通过；`node /tmp/erp112-contact-check.cjs` 核对本地预览的链接目标、两项复制、手动复制回退及 320px 布局通过。交接时仍需统一浏览器/视口及性能验收。发布前需确认官网与 ERP 的工作流隔离（现有 main push 会触发 ERP 流程）、公开时机及合作渠道实际可达性。此次只启动回环地址官网预览，无线上操作。

## PJM 发布核验与下一阶段（2026-11-25）

ERP-104 的15个文件原子提交为 `2cf21d9c6f9b5a19eaf1ec7376a539a2acef1e4e`，经[PR #28](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/28)五项必需检查后受保护合并。应用 main 为 `365892ccb4c5d5eb151420bd0cb7c66c739f8586`。

[PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45563211636)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45563565759)与[Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45563565678)成功。PR CI 后端449项零失败/错误、1项OSS条件跳过，前端171文件/795项及浏览器17项通过。未重复运行有效本地门禁。

实际SSH deploy非跳过：北京时间14:56:18归档校验OK，14:56:22生产数据库备份完成，14:56:49部署接收器验证后端健康UP及完整版本。PJM独立读取真实入口`/version.json`为上述应用main，HTTP200，首页200。健康为接收器日志证据，未直查生产数据库或执行恢复演练。本轮无新迁移，未改Caddy、DNS、安全组、8081或默认IP入口；未重启本地服务。

本节是已上线应用的证据归档，不声称包含本节的文档提交已部署。仅归档一次；归档PR、最终main及其Production终态由PJM在`/tmp/jiugeng-pjm-release-progress.md`和最终报告维护，不为文档自身SHA递归创建PR。下方“未提交/待执行”为历史交接快照。

下一阶段分配 **ERP-112｜九更单页静态官网本地开发**（ERP-105～111已被历史Backlog占用，不复用）。以DEL-054正文v0.6为需求基线，独立`website/`目录、静态产物和文档；Logo、视觉和一般文案可自主设计，公司主体及联系方式不编造。开发与本地验证可进行，**不授权本阶段提交、推送、部署、开放端口或切换生产入口**。正式唯一写入槽以PJM收尾消息为准；从届时干净最新main创建`feature/ERP-112-corporate-website`，不沿用历史写入锁。未来上线先验证完整ERP临时8081入口，再切默认IP官网，内部8080/4173和ERP数据保持不变。

## 当前发布交接：ERP-104 修复与官网需求归档（2026-11-25）

用户已明确授权交项目经理提交远端main并部署。[DEL-055交接](../../deliverables/pjm/ERP-104_RELEASE_HANDOFF_2026-11-25.md)记录本轮完整范围。分支`feature/ERP-104-material-ui-fixes`，基线`78eea545253685f1967b917d5936e4713e4c050f`，未提交/未暂存，无无关变更。Codex发送正式交接后由PJM唯一写入、提交、合并和部署，Codex停止修改且不跟踪线上。

前端`pnpm quality`通过：171文件/795测试、lint、类型检查及构建；追加E2E的定向eslint通过。样品/库存3场景通过，辅料测试定位修正后运营模块3场景通过，共覆盖1280/800/360三个尺寸；辅料两张截图已目视。根目录diff与文档路径检查通过。无后端/数据库/部署脚本改动，不运行其全量门禁。

官网仅需求文档DEL-054 v0.6，页面和8081入口尚未实现；本次不替换IP默认页面或放行端口。下面“待统一验证/仅本地授权”及v0.2–v0.5段落为开发阶段历史；当前验证和发布授权以本节及DEL-055为准。官网需PJM收尾释放干净写入槽后再开发。

## 新需求草案：九更公司官网与 ERP 域名分流（2026-11-25）

最新补充（v0.6，覆盖v0.5来源限制）：用户明确安全组与防火墙对所有外网放行TCP8081，取消员工来源IP白名单。方案要求IPv4 `0.0.0.0/0`；如实际提供公网IPv6入口则同时允许`::/0`；ERP登录与权限不变，不开放内部8080/4173或其他端口。VPN不作为访问前置条件。仅更新方案，未操作安全组、防火墙或线上服务；仍待用户发布指令交PJM实施。

最新补充（v0.5，覆盖下面过渡建议）：用户明确默认HTTP IP入口用于官网，需具体ERP替代访问方式。PRD建议新增Caddy临时8081入口，提供现有完整ERP前端与同源API，原内部8080/4173、应用与数据不动；先验证再切换IP官网。仅允许批准员工来源，HTTP明文不能等同加密或免备案；需要加密时用VPN/获准隧道，禁止复用受限部署账号。主域备案后验证正式ERP域名，再撤临时入口。端口占用/生产配置未核查，入口未开通，仅文档修订。文档本地链接及`git diff --check`通过。

最新补充（v0.4）：修正备案过渡期遗漏。官网先本地制作，现有ERP IP入口不提前覆盖；主域完成备案/接入、ERP子域实际可用后再将IP转官网。如确需提前展示IP官网，先落实并验证员工专用内部访问，不默认开放额外公网端口。保留现状不代表对IP访问合规性或持续可用性的保证。以下v0.3的IP官网规则为最终目标，切换前置条件以v0.4为准。此次仅文档修改。

最新补充（v0.3）：现阶段用于备案的静态企业展示，收敛为单页区块；用户授权Codex自主设计Logo、视觉和一般文案。HTTP公网IP应直接返回与官网域名相同的静态页面，不用手填默认端口，不跳ERP或IP HTTPS；具体IP不写入仓库。用户反馈现IP入口为ERP，待实施时核实并仅调整入口路由。新增IP资源/导航/接口隔离验收，ERP代码、内部服务和数据仍不动。备案公开时机按首次/接入/变更类型和接入商要求核实，不承诺页面即可通过备案。本文后续v0.2段落为上次方案演进记录，页面范围以v0.3为准。

用户最新要求覆盖此前端口约定：根域/www访问九更官网，erp.jiugengerp.cn访问现有九更ERP；不定义端口，优先保持当前ERP系统不变。[DEL-054 PRD](../01-product/JIUGENG_CORPORATE_WEBSITE_PRD_v0.1_DRAFT.md)已更新为v0.2（保留原文件路径），取消公网8080、官网固定80和后端迁至18080的旧方案。官网仍按跨境电商企业展示，保留五页首期建议、参考分析、素材清单。

方案仅在需要时调整DNS/域名绑定/证书及入口站点分流，建议标准HTTPS无显式端口访问。保留ERP应用、内部端口、systemd、健康/回退脚本和4173探针；官网独立资源、构建、发布和回退，检查工作流触发以避免官网提交意外发布ERP。若现有ERP已绑定目标子域则无需入口迁移；实际DNS、代理和证书由PJM实施前核实。仅更新文档/索引，未修改应用或线上配置；保留当前ERP-104未提交实现。文档链接检查与`git diff --check`通过，应用门禁不适用。

## 当前本地迭代：ERP-104 辅料成本与按钮/布局修复（2026-11-25）

PJM 已明确释放 ERP-103 写入槽，并授权 Codex 从干净 main `78eea545253685f1967b917d5936e4713e4c050f` 建立 `feature/ERP-104-material-ui-fixes`。当前唯一写入者 Codex；仅本地，未提交/未部署，不沿用上一轮发布授权。此前 `/tmp` 补丁等待状态已结束，本次已实际应用到项目并由 Vite 热更新。

- 辅料新增/编辑成本价统一两位显示，输入 5.6 离焦补为 5.60，新填写价格最多两位。历史六位金额仅格式化显示，未变更价格时不发送 costPrice，不因改名等操作回写舍入金额；原 pending 请求保持原载荷确认。后端精度/成本核算接口不改。
- 关联供应商表格透明按钮明确字色，备注/采购链接绿色、解除红色、供应商名称蓝色；修复白字继承。共享样式排查发现候选/开发主题的白底按钮同样未指定字色，已补深色，主按钮独立配色保留。
- material-fields 网格及标签顶部对齐，基础单位锁定说明不再拉伸同排规格输入框。真实组件修复前规格 53px 且向下偏移 13px；修复后两输入均 40px、同顶。

局部验证：frontend `pnpm exec vitest run src/components/MaterialEditor.test.ts` 7 项 PASS；`pnpm exec eslint src/components/MaterialEditor.vue src/components/MaterialEditor.test.ts src/views/LaunchWorkbenchView.vue --max-warnings=0` PASS；`node /tmp/erp104-material-ui-check.mjs` PASS（Chromium 1100×900，真实 MaterialEditor/主题、合成只读接口，验证 5.60、可读颜色、备注展开和字段位置；截图 `/tmp/erp104-material-fixed.png` 已目视）；根目录 `git diff --check` PASS。完整 quality、跨模块/多尺寸 UI 验证留用户要求交接时统一执行，不重复上一轮完整门禁。无后端/数据库/服务重启。

变更文件：`MaterialEditor.vue`、`MaterialEditor.test.ts`、`materialManagement.css`、`candidateWorkbench.css`、`LaunchWorkbenchView.vue`，以及本状态报告/UI 规范。本地全部未暂存、未提交，无无关改动。

### ERP-104 追加：样品管理面包屑（2026-11-25）

用户指出样品管理左上角面包屑错误。`frontend/src/router/index.ts` 删除误设的“产品管理”中间层和 `/products` 链接，现为“商品 / 样品管理”，与商品菜单下独立模块一致。仅修改路由展示元数据，路径、权限、组件及导航分组不变。`git diff --check` PASS；此小项不单独跑完整测试，随本迭代交接统一验证。用户消息的第 2 项尚未完整，已请求补充，未猜测修改范围。

## PJM 最新发布结果：ERP-103 / DEL-053（2026-11-24）

[PR #26](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/26) 五项检查全通过，23:12:34正常合入 main `0a58e771d9cee076f18d3d72c234bff4b90cf658`；原子功能提交 `5ef6d7bfdab2fd933a2ecfa0f7c9dfe0f2075c5f`。[PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45422203080)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45422825153) 与 [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45422824958) 均成功，实际 SSH deploy 非跳过。

北京时间23:19:50迁移前数据库备份完成，23:20:19接收器验证后端健康UP与服务端完整SHA，23:21独立真实入口version.json返回相同完整SHA、首页200。V108/V109范围与备份机制已核对；生产迁移仅有精确构建/启用Flyway/健康启动的间接证据，未直查迁移表、删除计数或本次备份恢复。只回退JAR不能恢复历史，恢复须从迁移前备份提取限定范围，不能覆盖后续业务写入。

旧Production占锁未在本轮重现，无当前部署阻断；未删锁或绕过受限SSH。既有Caddy管理限制、Safari/实物打印/业务验收边界保留。完整证据见 [DEL-053实际发布结果](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md)。仅归档一次，本归档提交最终部署状态记录在 `/tmp/jiugeng-pjm-release-progress.md`，不为文档自身SHA递归创建PR。下文为实施阶段快照，不能据此恢复旧写入锁或未发布结论。

## 当前发布交接：ERP-103 多模块体验修复（2026-11-24，DEL-053）

用户已明确授权交接项目经理、提交远端 main 并部署。分支 `feature/ERP-103-customs-files`，HEAD/基线 `a6b05352c2ac3e368e37364438561bd6b5c511d3`；81 个变更文件均属于本轮授权范围，全部未提交/未暂存。Codex 完成本地验证并发送交接后，唯一写入权移交 PJM；提交、合并、CI/CD 和发布状态由 PJM 负责，Codex 不跟踪线上。

累计涵盖报关文件状态/创建时间/预览、样品标签与历史/操作精简、供应商历史/删除 UI、产品 SKU/库存/辅料选择、采购选择弹窗、辅料关联供应商和全站未保存确认。前端 793 测试及 lint 通过，类型检查发现的 2 项已修正，受影响 10 测试/lint 和完整构建复验通过；后端 clean verify 449 项，448 通过、1 外部 OSS 探测未启用跳过。三尺寸应用 E2E 9 项、补充组件窄屏场景 12 项通过；文档链接和 diff 检查通过。

**发布前由 PJM 确认数据库备份**：V108/V109 清理用户要求的旧样品/供应商指定历史，保留其他审计和业务数据；仅回退应用不能恢复已删历史。本地已备份应用且验证范围，未操作生产。未做 Safari 实机/物理打印机出纸测试。完整范围、文件归属、准确命令和边界见 [DEL-053 最终交接](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md)。以下追加段为历史实施记录，其中“待交接”状态由本段取代；未宣称已合并、部署或业务验收。

### 同迭代追加：样品管理五项修复（2026-11-24）

用户在 ERP-103 本地写入期间追加样品修复，沿用 Codex 独占写入及当前分支，不另切分支、不继承发布授权。样品标签每条固定 1 张、70×30mm 等比预览，导出含品名/库位；列表库位红字；新增/编辑取消原生 datalist 与建议查询，改直接输入并统一字段对齐；查看子体使用局部原生模态承载，位于样品/父体详情之上，保留共享子体 UI。

局部 ESLint、2 文件/22 项测试与单视口真实组件检查通过（PDF 实际页尺寸/单页/命名、预览比例、子体顶层及 Escape、表单对齐/无下拉、红字）。未运行完整门禁或视口矩阵，未重启服务/写业务数据。详见 DEL-053 追加记录；完整累计验证仍待用户要求交接。全部修改未提交、未暂存。

### 同迭代追加：样品列表精简与库位历史重置（2026-11-24）

用户追加去掉列表“来源 / 所属产品”列、详情来源标记，并要求只记录库位变更、删除旧历史。`SampleController` 仅在更新造成库位实际变化时追加只含 `locationCode` 的前后快照；新增/复制/其他字段修改/移除/恢复不再生成样品历史。仍保留原权限、版本冲突与幂等保护。

新增 V108 一次性清理迁移，用户明确授权的范围仅为 `BUSINESS` + `SAMPLE_LOCATION` + 五种旧样品动作；这是对旧样品记录的一次性重置，不改变其他模块追加式审计规则。本地完整数据库已备份，旧运行包/启动器保留；mysql 已应用 V108、目标旧历史剩余 0，样品数据与其他审计记录数量不变。新运行包 `sample-location-history-20261124`，健康 UP。线上未操作，须以后由 PJM 在发布前备份并应用迁移。

局部前端 2 文件/21 项、后端 2 类/11 项（含清理范围）及 ESLint 通过，完整累计门禁仍待交接；详细命令、备份位置和风险见 DEL-053 追加记录。当前所有改动未提交/未暂存，仅属本轮授权范围。

### 同迭代追加：样品操作入口精简（2026-11-24）

列表与弹窗“导出盘点清单”统一为“导出”；“已移除 / 返回在库登记”采用浅灰底灰字次要按钮。操作列去掉“复制到其他库位”，新增表单去掉“保存并继续”，成功保存直接关闭。保留旧版本待确认复制请求的原幂等键/载荷恢复，但不再自动继续新增。仅前端改动，无服务重启或数据库操作。

已调整相关测试覆盖，按用户节奏本次仅检查 diff；本次测试、样式与完整累计验证留到交接，之前 SamplesView 测试结果不代表本次修改已验。详见 DEL-053。

### 同迭代追加：供应商界面精简与旧历史清理（2026-11-24）

用户追加供应商四项修改，沿用当前独占分支和本地授权：去掉保存并继续、详情变更记录页签、删除弹窗的停用按钮，删除操作红字覆盖 Teleport 菜单。旧待确认保存请求仍可使用原键恢复，成功统一关闭；列表独立停用操作保留。

V109 按用户明确要求一次性清理供应商四类 BUSINESS 旧记录，保留同表的辅料关联与安全审计；后台后续审计机制/接口不变。已备份本地完整数据库、保留旧 JAR/启动器，mysql V109 success、目标旧记录为 0，供应商和其他审计数量相同；运行包 supplier-ui-history-20261124，健康 UP。生产未操作。

局部 8 项前端测试、1 项迁移范围测试、组件 ESLint 和实际弹出菜单红字检查通过；完整累计门禁仍待交接，详见 DEL-053。全部未提交/未暂存。

### 同迭代追加：SKU 编辑与库存操作修复（2026-11-24）

修复单 SKU 编辑弹窗的父体上下文/正文/底栏三行布局，采购/规格/辅料页签不再把空白撑到顶部；采购入口改当前页 RouterLink，避免新页丢失 sessionStorage 登录，未保存保护仍有效。关联辅料备注按钮绿色。

库存新操作只显示入库/出库；保留历史盘盈/盘亏名称、旧待确认请求恢复及原权限。操作原因前后端改选填，null/空白归一为空串，保留 500 字、数量/库存边界与幂等检查。局部前端 8 项、后端 5 项、ESLint 和一个真实组件浏览器场景通过；完整累计门禁待交接。新本地 mysql 包 product-sku-fixes-20261124 健康 UP，无新迁移/清理，全部未提交。

### 同迭代追加：选择辅料图片与筛选对齐（2026-11-24）

ProductMaterialPicker 增加 48×48 辅料缩略图/无图占位/点击预览，新增与编辑共享；搜索和类型选择器统一 32px 高度与对齐。局部 ESLint、diff 检查及单视口真实组件检查通过，完整累计验证待交接。前端热更新，无后端或数据改动，仍未提交。

### 同迭代追加：采购供应商/项目选择弹窗（2026-11-24）

采购新增、编辑共用 PurchasePicker；改专用 1000×720px 上限、随视口约束的稳定弹窗，搜索/分页固定，结果区独立滚动、表头吸顶、名称换行、48px 图片。仅前端布局修改，接口与选中业务不变。ESLint/diff 和单场景真实组件检查通过（两类弹窗尺寸、分页可见、翻页选择回填到父弹窗）；完整累计验证待交接，无提交/部署。

### 同迭代追加：辅料关联供应商布局（2026-11-24）

辅料新增/编辑的关联供应商改紧凑双列：搜索按钮合并到搜索框、共享选择器同高对齐，只有超过一页才显示分页，窄屏单列。移除“保存并继续”，成功保存关闭，旧待确认请求仍按原键恢复。局部组件 5 测试、单场景 UI/选择行为与差异检查通过；完整累计验证待交接。仅本地未提交/部署，详见 DEL-053。

### 同迭代追加：未保存确认 UI 统一（2026-11-24）

客户信息/商品、发票、旧报关、首页发货和成本旧提示改共享 UnsavedChangesDialog；原表单保持挂载。异步确认 host 支持显式 unsaved 选项，采购/收货、仓库、辅料/供应商/样品、开销、角色、设置、候选/开发等已有未保存提示同步统一；保留 pending 请求确认语义。11 个局部用例（含修正旧定位后的复查）、客户商品真实组件单场景 UI 检查及 diff 通过，完整累计验证待交接；未提交/部署。准确命令与证据见 DEL-053。

## PJM 发布核验：PDF 连续工作区与 HS 历史引用（2026-11-24，DEL-052）

- 维护主题按 DEL-052 归档，不新增或推断 ERP 编号。PJM 独占写入；全部 27 项经原子提交 `7dcf216a30695c7b13d3e597268a84a617beefa5` 发布，无共同作者推断。
- [PR #24](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/24) 在五项必需检查成功后按保护规则合并（北京时间 19:10:33），应用 main SHA：`45242af63d2d53bf4ed36bfa63f5f0c845419fdb`。无强推、无管理员绕过。
- [PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45381237422)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45381744243) 成功；[Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45381744230) 从精确 main SHA 重新构建，后端 443 项（0 失败/错误、1 外部 OSS 条件跳过）、前端 169 文件/778 项及全套 17 个浏览器场景通过。
- Production 实际 `Deploy through restricted SSH command` 成功，非 skipped：19:16:12 包 SHA-256 校验 OK，19:16:16 `Database backup completed`，19:16:40 `Deployment verified: 45242af63d2d53bf4ed36bfa63f5f0c845419fdb`。未使用本地开发 JAR。
- 19:17 独立请求既有线上入口 `/version.json`，HTTP 200 且完整 revision 匹配应用 main；首页 HTTP 200。服务健康为部署接收脚本检查 loopback `/actuator/health` UP 及前端版本的流水线证据；公网 `/actuator/health` 是 HTML，`/api/actuator/health` 为 404，不冒充公开健康 JSON 或直接服务器检查。
- 无新增迁移、依赖或生产代理配置；未直查生产 DB，不宣称迁移表核验。本地 mysql、上传文件、`jiugeng-mvp` 未重启或清理。ERP-101 Caddy 管理权限问题仍未解决，本轮不改代理。
- 本次发布证据以独立受保护文档 PR 归档；该 PR 合并会再次发布文档 SHA，PJM 须在同一执行会话验证最终实际部署、入口版本及 main 一致后结案。最终回执保存在执行进度/当日记忆及用户报告，不递归提交仅为记录自身 SHA 的文档。功能业务验收不由上线成功代替。

完整范围、直接/间接证据与限制见 [DEL-052 发布核验附录](../../deliverables/pjm/PDF_HS_RELEASE_HANDOFF_2026-11-24.md#pjm-发布核验附录2026-11-24)。以下均为开发/交接阶段快照，不能沿用历史未提交状态或写入权。

## 发布前交接快照：PDF 连续工作区与 HS 历史引用（2026-11-24，DEL-052）

用户已明确授权累计修改提交远端 main 并部署。分支 `codex/pdf-continuous-workspace`，HEAD/基线 `9954ef8bd15465ed82b545b98411e9cf07e2f892`，全部修改未提交、未暂存，均属本轮。任务编号协调异常和分支例外见实施记录；PJM 接管时补归档。

统一验证通过：前端 `pnpm quality` 169 文件 / 778 项；后端 `./mvnw clean verify` 443 项、0 失败/错误、1 外部 OSS 跳过；三尺寸 PDF/HS 与 15 页场景共 7 个独立 Chromium 检查通过，截图已目视。精确命令、测试假设修正、范围及未测限制见 [DEL-052 正式交接](../../deliverables/pjm/PDF_HS_RELEASE_HANDOFF_2026-11-24.md)。完整门禁后仅完善测试及文档，应用代码未变。

正式发送后唯一写入权归 PJM，负责提交/合并、CI/CD、部署和发布结果；Codex 停止修改，不跟踪线上发布。无新增迁移/代理配置，本地业务数据及服务保留。本节覆盖下方开发阶段的无发布授权/待验表述，不表示已合并或已上线。

## 同迭代追加：客户商品 HS 历史资料（2026-11-24，本地未提交）

用户要求输入同一 HS 时参考历史资料，必须弹窗修改/核对确认后带入。已新增按 HS 精确匹配、服务端分页和客户读取权限的历史查询；客户商品报关字段出现来源选择及可编辑核对弹窗。确认前不带入历史值，取消保留原输入，旧响应不能影响已切换商品；保留当前版本且带入为草稿，仍需保存客户商品。

沿用 `codex/pdf-continuous-workspace` 与 Codex 唯一写入权，保留 PDF 累计修改；无新提交/发布授权。前端局部 11 项及后端 1 项集成场景、定向 lint/类型通过，完整门禁留交接；本地后端已更新、mysql 健康 UP，无迁移/清数据。实现、运行包与待验见 [DEL-051](../../deliverables/pjm/CUSTOMER_HS_HISTORY_LOCAL_2026-11-24.md)。本地运行包以该记录为准，旧图片运行包记录是历史状态。

同迭代 UI 精修：HS 历史核对弹窗由 1000px 宽改为 640px 内容高度，两列横排紧凑字段；单一来源直接显示摘要，多来源才提供下拉；核对勾选和操作集中到固定底栏。保留确认后才带入的规则，本次仅差异检查，视觉验收仍待统一交接。

来源区域继续精修为浅底紧凑卡片，商品/客户/SKU/时间分层，明确“仅引用，不修改来源”。已按 GET 查询→独立草稿→当前商品保存路径复核只读来源；加强实际来源对象不变的断言，新增断言及视觉验证待交接统一执行。本次差异检查通过，仍未提交。

用户截图反馈后修复来源双控件：Teleport 从 body 改到 `#app`，恢复共享原生隐藏/自定义选择器样式。组件定向 5 项与两文件 lint 通过；Chromium 合成夹具已验证实际控件显示、鼠标/键盘、焦点与窄屏，截图已目视检查。仅本缺陷定向验收，完整累计门禁仍待交接，见 DEL-051 追加记录。

## 当前本地迭代：PDF 连续工作区（2026-11-24）

用户直接要求拆分默认提取合并、取消 12 页分组及参考 iLovePDF 连续编辑。已在 `codex/pdf-continuous-workspace` 本地实现：整份文档连续勾选；左缩略图、中间连续编辑、右属性栏；页码跳转、缩放与按需释放画布。基线 `9954ef8bd15465ed82b545b98411e9cf07e2f892`，开始时 main / origin main 一致且干净。上一轮修改已见于本地 PR #23 合并历史，线上不核查。

PJM 协调请求返回模型错误，未获新任务编号；本次用户直接维护主题、分支例外和唯一实际写入者 Codex 的依据见 [实施记录](../../deliverables/pjm/PDF_CONTINUOUS_WORKSPACE_LOCAL_2026-11-24.md)。修改全部未提交、未暂存，无发布授权。局部 15 项加导航 1 项、定向 lint 与类型检查通过；完整前端门禁、PDF 导出和多视口检查留待交接统一执行。没有后端/数据库修改或服务重启。

同迭代补充：右侧图层支持选目标页并“复制到该页”，成功自动定位并选中新副本，内容/样式保留且与原图层独立；原本页复制保留。新增用例待交接统一运行，前述 16 项结果不代表此追加已验证。详见同一实施记录的跨页复制节。

继续追加：图片转 PDF 默认跟随原图尺寸，96 DPI 仅换算纸张大小；移除普通 JPEG 的有损重压缩，旋转/镜像照片按原像素转无损 PNG。编辑支持 Ctrl/Command＋滚轮文档缩放，修复文字点击不聚焦导致键盘删除失效并增加“删除选中”；FBA 改为全部页连续预览。必要局部检查共 21 项通过（含跨页复制）、定向 lint/类型通过；完整门禁、真实浏览器与打印验证仍待交接，未提交/部署。

缩放补充：编辑与 FBA 连续预览最小比例由 50% 降至 10%，按钮和 Ctrl/Command＋滚轮共用 10%–200% 范围；本次仅差异检查，边界验证留到交接。

本节覆盖下方历史工作区归属；旧阶段“未提交”不代表当前 main 的上一轮功能仍未合并。

## 当前发布交接：图片性能与 PDF（2026-11-23，DEL-049）

用户已明确授权本轮全部累计改动提交远端 main 并部署。分支 `feature/ERP-101-image-performance`，基线 `dfba431424226445db34aa1c937915d85edef9dd`，实施内容仍未提交。完整前后端门禁通过，最终后端 lease 防护定向 8 项通过，三尺寸共 13 个独立浏览器场景通过；跳过与边界见 [DEL-049 发布交接](../../deliverables/pjm/IMAGE_PDF_RELEASE_HANDOFF_2026-11-23.md)。正式发送交接后唯一写入权归 PJM，Codex 停止修改，不跟踪线上发布。PJM 须同步实际 Caddy 缺省缓存头并使用最终 SHA 构建，不能复用本地旧 JAR。

本节覆盖下方开发阶段“无发布授权 / 待统一验证”的历史表述；不表示已提交、已合并、已部署或已业务验收。

## 当前追加：PDF 编辑收尾（2026-11-23，本地未提交）

用户仅批准清单 3、5、6、8、9、10、12、15、19。当前 Codex 在既有本地累计分支追加：共享 PDF 文档/两路按需渲染与取消重试、图片格式/容量/像素控制、共用文字绘制规则、紧凑工具栏和窄屏折叠、实时拆分摘要、当前页图层操作、轻量成功反馈及分类错误。原图片性能与 PDF 命名改动保留，无新增发布授权。

详细范围与文件入口见 [DEL-048 PDF 收尾](../../deliverables/pjm/PDF_CLOSEOUT_LOCAL_2026-11-23.md)。局部 15 项及补充 3 项通过，类型/定向 lint 检查通过；不代表完整门禁或真实浏览器视觉/性能验收。完整验证仍在用户要求交接时统一执行。本次仅前端与文档，未重启后端、未改数据库、未提交。

## 同迭代追加：PDF 编辑导出文件名（2026-11-23，本地未提交）

用户要求四个页签导出沿用源文件名。本次在现有 Codex 本地累计迭代追加，保留 ERP-101 未提交工作、不切分支。`frontend/src/views/PdfToolsView.vue` 的拆分单文件、编辑和 FBA 转换直接保留源 PDF 文件名（含扩展名大小写），去除操作/尺寸后缀；图片转 PDF 取当前排序第一张图片的文件主名并使用 `.pdf`；拆分多个文件时下载 `源名称.zip`，包内为 `源名称-001.pdf` 等，避免覆盖。图片移除或重排后使用新的首图名称，各页签文件仍相互独立。

仅调整下载命名，不改变 PDF 内容处理。`git diff --check` 通过；按既定节奏不单独跑完整门禁或回归，四个页签命名及多文件压缩包下载核对纳入交接待验。无提交、推送或发布。

## 当前本地迭代：ERP-101 图片性能（2026-11-23）

用户批准优化项 1–7，系统显示尺寸不变，外链转受控存储并跟踪来源变化，不接 CDN。PJM 分配 ERP-101 并交出唯一写入权；Codex 在 `feature/ERP-101-image-performance`，基线 `dfba431424226445db34aa1c937915d85edef9dd` 实施，全部修改尚未提交，无本轮发布授权。此前 DEL-046 已发布，不再是当前未提交工作。

已实现小尺寸衍生图及历史分批回填、鉴权后 ETag/304、前端可见区域优先队列与渐进预览、外链受控镜像及更新/失败保留、OSS 本地持久读缓存和匿名测速工具。列表/弹窗的展示尺寸保持原样。Safari 经用户授权开启开发功能并只读测速：抽样重复请求仍为 HTTP 200，60 KiB，约 1.3–3.4 秒，响应含重复 `no-store`；不能据此单独归因数据库或 OSS。Caddy 模板已改为缺省缓存头，实际生产配置须在获授权发布时由 PJM 同步。

局部后端 14 项、前端更新后 11 项通过，类型检查和变更文件 lint 通过；完整前后端门禁、跨模块回归和多尺寸视觉按约定留到用户要求交接时统一执行。本地数据库已备份，V107 成功，后端已更新并健康 UP；mock profile 的任务关闭配置是打包后的补充，不影响当前 mysql 运行行为。详细实现、精确命令、运行包/备份及待验项见 [DEL-047 实施记录](../../deliverables/pjm/ERP-101_IMAGE_PERFORMANCE_LOCAL_2026-11-23.md)。尚无优化后的线上速度结论。

## PJM 发布核验（2026-11-23，DEL-046）

- 用户授权累计范围已通过受保护 main 流程发布；唯一写入者为 PJM，Codex 不等待或跟踪发布。
- 累计功能提交：`6198abeae0ac997add5d0675d9db383e710cccf3`；测试扫描误报说明提交：`d915dc44d374037818bf4913a5cd1c25781882b3`。未修改业务逻辑、未绕过分支保护。
- [PR #21](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/21) 于北京时间 14:14:24 合入；应用发布 main SHA：`aa5e69b391b230b414f194b97e21fcf5afb19624`。
- [PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45122376121)、[main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45122775556) 全部通过。
- [Production](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/45122775575) 实际 SSH deploy 成功（不是 skipped），北京时间 14:21:30 记录数据库备份完成，14:21:56 记录目标 SHA 部署验证成功。
- 对此前用户实际使用入口独立读取 `/version.json`，返回上述完整 SHA；部署接收脚本同时验证后端 `/actuator/health` 为 UP 和服务器前端版本。未使用本地旧运行 JAR。
- V102–V106 随精确提交构建；生产 mysql 配置启用 Flyway 并在迁移时校验，成功启动与健康通过提供间接迁移证据。当前没有服务器管理身份，未直查生产 `flyway_schema_history`；CI 的 H2 V106 日志不当作生产数据库证据。
- 完整证据与边界见 [发布记录](../../deliverables/pjm/OPERATIONS_RELEASE_RESULT_2026-11-23.md)。本节覆盖下方开发阶段的未提交、待验、待发布描述；后续纯文档提交不改变本次应用范围。

## 本次累计迭代发布交接（2026-11-23）

用户已授权将辅料、供应商、采购及样品操作 UI 累计修改交项目经理提交远端 main 并部署。分支 `feature/ERP-100-material-closeout`，基线 `f87d7c98b9a32a1c73a4441abcfb8caad5f668d3`，Codex 交接前尚未提交。正式移交后唯一写入权归 PJM，Codex 停止修改和服务操作，不轮询、不等待线上发布。

后端完整门禁 430 项（0 失败/错误、1 个外部 OSS 探测跳过），补充采购用例 26 项通过；前端完整 quality 163 文件/748 项、类型及构建通过。菜单最后修正另有定向单测/静态检查及三尺寸浏览器复核，精确结果见 [DEL-046 交接记录](../../deliverables/pjm/OPERATIONS_RELEASE_HANDOFF_2026-11-23.md)。期初导入增加数量单位预校验，样品更多菜单修正滚动关闭时机。尚未宣称合并或线上发布成功，由 PJM 执行并回报。

下方各模块“待统一验证/未授权发布”仅为开发阶段快照；本轮最终范围、验证、运行包差异和移交约定以 DEL-046 为准。

## 当前累计追加：样品操作按钮统一（2026-11-23）

用户要求样品操作列“更多操作”与产品列表一致。已将样品触发按钮纳入 `styles/main.css` 的产品行操作共享样式（透明底、蓝灰文字、紧凑点击区），并在 `sampleManagement.css` 对齐标签打印与更多按钮、统一间距。继续复用 RowMoreActions，菜单功能和权限不变。沿用当前分支及 Codex 唯一写入权，保留辅料/供应商/采购累计改动，未提交、未推送。纯样式修正，`git diff --check` 检查；样品/产品视觉核对随累计迭代交接统一执行，不为此运行全量测试或重启后端。

## 当前累计追加：采购管理收尾（2026-11-22）

用户批准 1–22 及 24，排除 23（收货纠错/退货）、25（结算/表现统计）。沿用辅料/供应商累计分支与 Codex 唯一写入权，未提交、未推送。已实现数量精度与新产品收货入库、保存/收货原请求恢复、版本冲突、独立留图、权限依赖、服务端分页、紧凑列表/编辑/详情、复制导出及多批次运单与收货关联。历史产品收货不补账。

详见 [DEL-045 实施映射及验证边界](../../deliverables/pjm/PURCHASE_CLOSEOUT_LOCAL_2026-11-22.md)。局部后端 30 项、前端原 28 项及补充后的两文件 13 项通过，类型/定向 lint 通过；完整门禁仍在用户要求交接时统一执行。已备份本地 MySQL，运行包同步且 V105/V106 成功、健康 UP，原数据/上传文件保留。当前运行包以 DEL-045 为准，下面供应商与辅料运行记录是历史阶段。

## 当前累计追加：供应商管理收尾（2026-11-21）

用户批准第 1–20 项，P3 第 21–23 项不做。按用户持续本地累计的指令，保留 ERP-100 辅料改动，在同一分支 `feature/ERP-100-material-closeout` 追加供应商收尾，未新建或冒用 PJM 编号；唯一写入者仍为 Codex，尚未提交或推送。见 [DEL-044 实施映射与待验记录](../../deliverables/pjm/SUPPLIER_CLOSEOUT_LOCAL_2026-11-21.md)。

已实现服务端分页、紧凑列表/编辑/统一详情、原请求重试、版本冲突与关闭保护、状态/分类影响提示、分类关联分页、历史、复制、连续新增及 CSV。供应商局部后端 14 项、前端 11 项、类型/定向 lint 通过；完整门禁和回归仍在交接节点统一执行。迁移前已备份本地 MySQL，V104 成功，最新供应商运行包已启动，页面读取和空白弹窗可用；没有向本地业务库写入测试资料。供应商阶段运行版本见 DEL-044；当前已由 DEL-045 取代，下面 V102/V103 的记录为上一阶段。

## 当前本地迭代：ERP-100 辅料管理（2026-11-21）

用户批准清单 1–22，明确排除 P3 第 23、24 项。PJM 已交出唯一写入权，Codex 在 `feature/ERP-100-material-closeout` 本地实现，基线 `f87d7c98b9a32a1c73a4441abcfb8caad5f668d3`；尚无新提交、未推送。详细映射、文件、局部检查及待验项见 [DEL-043 辅料收尾](../../deliverables/pjm/ERP-100_MATERIAL_CLOSEOUT.md)。

已实现聚合原子保存、单位/版本/原请求保护、权限依赖、分页及按权限导出、紧凑列表/详情/供应商/库存、复制连续新增和测量单位四位精度。后端局部 15 项、前端局部 13 项、类型/定向 lint 通过，完整门禁与回归仍按用户约定在交接节点统一执行。本地已备份 MySQL、应用 V102/V103 并同步运行包，保留数据/文件；运行细节见实施记录。

本地 Git 历史确认产品/样品累计迭代已包含在当前 main 基线（合并 PR #20）；下方发布交接和更早“本地未提交”段落是历史快照，不代表今天的工作区。线上状态交 PJM，本轮不查询、不等待 CI/CD 或部署。

## 本次发布交接（2026-11-21，执行中）

用户已明确授权向项目经理交接全部累计修改、提交远端 main 并部署线上。Codex 统一验证通过：后端 412 项（0 失败/错误、1 个外部 OSS 探测跳过），前端 156 文件 / 750 项及构建通过，7 项浏览器冒烟覆盖三种尺寸。项目经理只读核实 main 需受保护 PR 流程、自动部署开关已开启。最终提交/PR/线上版本尚待 PJM 执行后记录，不将授权当作发布完成。

最终范围、修正、精确命令、运行版本差异与写入权见 [发布交接 DEL-042](../../deliverables/pjm/CATALOG_RELEASE_HANDOFF_2026-11-21.md)。下方“待交接”“未发布”等是此前阶段事实，当前以本节及后续 PJM 发布证据为准。

## 最新本地追加：样品管理收尾（2026-11-21）

用户批准 P1/P2 第 1–17 项，明确不做 P3（手动转 SKU、数量/借还、扫码盘点）。已实现权限依赖、批量图片信息/独立留图、逻辑移除/恢复、分页历史、原请求重试、紧凑表单/详情、筛选与库位建议、复制/连续新增、批量标签和盘点 CSV。见 [样品收尾实施与待验记录](../../deliverables/pjm/SAMPLE_CLOSEOUT_LOCAL_2026-11-21.md)。

2026-11-21 00:41 起已按用户指令备份本地 MySQL、同步样品 JAR，并在原 tmux 会话重启前后端。实查 V100/V101 均成功，后端健康 UP，前端 HTTP 200；Safari 样品页旧接口提示消失、新增弹窗可用，未提交业务写入。版本兼容保护继续保留。完整门禁、多视口及性能测量留到累计迭代交接。未提交、未发布线上。

用户同时长期授权本地持久服务按开发需要自主同步/重启，无需逐次确认；MySQL 数据随应用重启保留，迁移前备份。该规则已写入 AGENTS.md、README、接手指南与运行手册，线上发布/重启仍遵守明确授权及 PJM 流程。

## 最新本地追加：产品管理 UI（2026-11-20）

用户已批准全部 16 项 UI 优化，当前已写入本地未提交版本：库存分段操作/预计结存/流水、单子体紧凑编辑、图片区、详情、筛选条件标签、缺项定位、恢复及前后值日志统一展示。实施映射与待验项目见 [产品收尾记录的 UI 追加节](../../deliverables/pjm/PRODUCT_CLOSEOUT_LOCAL_2026-11-20.md#16-项-ui-优化追加2026-11-20同一迭代)。这是同一尚未交接的迭代；本轮不涉及新后端接口，未重启服务、未提交/发布。只做必要静态与本地布局检查，完整门禁、多视口和业务回归留到用户要求交接时执行。

## 最近核实的代码与发布

| 项目 | 2026-11-20 核实结果 |
| --- | --- |
| main 基线 | `b0a3d559fd7fd21ed5c0a70bfffed8eacfd4cc20`；本次 `git fetch origin main` 后本地基线与 origin/main 一致 |
| 合并记录 | [PR #19](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/19)，Git 历史显示 2026-11-20 10:59:35 +08:00 合入 |
| Production | [运行 44664621971](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/44664621971) 最终执行成功；实际 SSH deploy 步骤于 2026-11-20 15:25:43 +08:00 完成 |
| 线上前端 | 本次只读调查用户 Safari 实际访问的产品管理入口；其 `/version.json` 返回与上述 main 相同的完整 SHA |
| 实际资源 | 该入口 HTML 引用 `index-DxaASYOj.js`；在线图片组件 `AuthenticatedCatalogImage-Plx_TAar.js` 含 IntersectionObserver，缓存逻辑在实际依赖中可见 |
| 本轮验证边界 | 核实发布记录和线上前端资源；未登录服务器核对运行 JAR / 数据库迁移，也未进行全系统业务验收或图片请求耗时测量 |

该发布成功记录包含后端门禁、前端 quality、浏览器冒烟、导入契约、打包和部署步骤成功。它们是该 SHA 的历史流水线结果，不是本次文档维护重新执行的测试。

## 当前实现范围

已存在产品/SKU、辅料关系与库存、供应商、采购收货、客户资料/商品/订单/发票、发货、财务、报关/货代/标签、工厂、样品与新品开发、候选池/监控采集、IAM/审计和导入导出实现。代码定位见[接手指南](../04-engineering/PROJECT_HANDOVER.md)。

仓库既有持久化业务和生产发布路径，也保留 mock/test 路径；不能再用“仅本地 synthetic MVP”概括全系统。各业务完整性、数据真实性和用户验收状态需按具体任务和环境确认，不从目录或菜单推断。

### 最近合入的行为变化

以下提交均包含在上述 main 基线中，提交详情可由 `git show <SHA>` 追溯：

| 提交 | 变化 |
| --- | --- |
| `fadabdddc61b7b576460c865b87aa089f1296f95` | 报关资料编辑入口迁到客户商品 |
| `0dcc75e7a058923ff0957ec62e8c588b523722e2` | 客户独立 SKU 编码，产品界面隐藏内部编码 |
| `7ac5a9a85472cd96ea5dabdaac5a1c5895b15b40` | 受保护图片缓存、懒加载和上传优化 |
| `5e6a5f2c57b8182be4428a46ef22ca574336f333` | 报关发货人与商品关联客户 |
| `c4c290fa1f3c1c8137b0c42cdfcdc4a731048b79` | 财务主体及账户历史关联客户 |
| `954adf71f3f5fd7449275071120c8fd01535d5c7` | 样品标签打印、FBA 标签空白裁剪 |

## 已知限制与待核实事项

1. **图片速度体验仍待定位。** 用户反馈产品管理图片加载优化似乎无效。本轮已确认优化包含在已发布版本及在线资源中；未证明用户当前已打开页面加载的是哪个 bundle，也未测量网络请求。缓存为 60 秒内存缓存，刷新清空；首次/重复加载要分别测量。此处登记后续排查线索，不等于新增修复任务已分派。
2. **历史规划与实现存在差异。** 总体架构、早期活跃范围契约、编码规则、Backlog 仍包含早期边界；不能把其历史批准状态理解为完整的当前实现说明。本轮建立入口并标注适用范围，尚未重写全部领域 PRD/API/数据字典或替 PJM 重新审批。
3. **运行环境仍需现场核实。** 2026-10-15 报告中的 Docker 拉取、GitHub 首次推送、业务输入门禁不能直接当作今天的阻塞；GitHub 发布已具新证据，其他旧风险未逐项复验。
4. **监控覆盖不夸大。** 历史 ERP-099 报告仅有限验收，价格实值、大店完整性、多日稳定性不能据历史局部成功认定全部解决；本轮未重新验证采集。
5. **文档维护不是自动运行。** 已建立入口、更新责任和交接模板；未新增定时任务或强制 CI 检查。后续实施者须在交接前更新，PJM 复核。

## 文档维护交接（本地整理已完成，待提交）

- 用户发布约定（2026-11-20）：后续系统修改先在本地完成和验证，等待用户明确发布指令，再由 Codex 交接项目经理提交/合并到 main 并部署线上。实现、测试完成不等于发布授权；不得提前推送、合并或触发生产发布。当前文档也保持本地状态。
- 目标：让新模型不依赖聊天记忆，快速了解现状并恢复未完成工作；不改业务代码。
- 任务标识：2026-11-20 项目接手文档维护（用户直接请求；没有新分配的 ERP 编号）。
- 分支：`codex/project-handover-docs`。本次为直接授权文档维护采用独立分支，未冒用 PJM 编号；后续 ERP 实施仍遵守 AGENTS 的任务分支规则。
- 基线：上表 main 完整 SHA；修改目前**未提交、未推送、未合并**。本次未授权发布。
- 修改范围：根 AGENTS/README、接手指南、本报告及历史归档、总索引、交付物总账、会话交接模板，以及旧文档入口适用范围提示。
- 决策：当前状态集中维护；旧报告保留归档；已批准历史规范不改写审批结论；不新增模型专属“记忆库”或定时自动化。
- 验证：见下方本次文档检查记录；未运行前后端完整门禁，因为未修改应用或发布脚本。未启动/重启服务，未读写业务数据。
- 工作区归属：本次结束时仅上述文档修改，无暂存和无其他任务修改；下一位接手者必须重新核对，不能将本段当作实时锁。
- 下一步：本地文档待用户复核；收到用户明确发布指令后再交接 PJM 提交、合并及部署。如继续图片性能调查，先核对实际页面版本，再测量首次/重复图片请求，不重复猜测是否漏发布。

## 当前任务：产品列表图片前置与 UI 优化

- 验证节奏更新（用户约定，2026-11-20）：以用户要求交接项目经理为小迭代结束节点，后续小功能先累计本地修改和待验证项，交接前统一验证受影响范围；期间仅为实际错误或关键行为不确定做必要局部检查。下方产品列表测试是约定前已完成的有效记录，不因本次规则文档更新重跑应用测试。交接时检查后续改动是否使既有结果失效；提交和发布仍须用户指令。
- 用户直接分配，2026-11-20；本地修改，等待用户验收与发布指令。
- 分支沿用 `codex/project-handover-docs`，基线不变，已有本会话文档改动完整保留；未切分支、提交、推送或发布。
- 图片位于勾选框后的第一业务列，兼容历史列偏好；优化父子层次、图片/缺图框、选中反馈和手机操作列。
- 本地验证：`pnpm quality` 152 文件 / 708 测试通过，lint/类型检查/构建通过；Playwright 4 项通过，三种尺寸截图已复核；`git diff --check` 通过。
- 完整范围、验证及后续动作见[本地实施交接](../../deliverables/pjm/PRODUCT_LIST_UI_LOCAL_2026-11-20.md)。后续接手应同时识别此前文档维护与本次前端修改，不把它们当作他人的未知改动。

## 本轮追加：账号展示去重与父子行层级

- 用户直接要求，2026-11-20；继续在同一分支、本会话写入权内修改，原有本地改动完整保留；未提交、未推送、未发布。
- `AdminLayout.vue` 原先直接拼接账号显示名与角色名，导致同名重复；现按名称去重并保留不同角色。
- `ProductsView.vue` 子体图片及缺图占位右移 24px，补充树形连接线、子体文字标识；父体浅蓝灰底与分组边界、子体白底，保留选中反馈。
- 本地已修改，待迭代统一验证。已补充账号展示用例和浏览器缩进/底色断言，尚未执行；前述 708 测试及 4 项浏览器结果是追加修改前的历史结果，不覆盖本轮新代码。
- 待交接统一检查：前端 quality、浏览器冒烟与三尺寸视觉验收（含图片隐藏、缺图、选择和账号换行）；无需后端门禁。具体记录见[本地实施交接](../../deliverables/pjm/PRODUCT_LIST_UI_LOCAL_2026-11-20.md)。

## 本轮追加：全系统图片预览统一

- 用户要求修正产品缩略图预览关闭按钮错位，参考样品管理，并排查其他模块、统一图片展示大小。
- 新增 `ImagePreviewDialog.vue`：原生顶层弹窗，独立标题栏和底栏，统一最大 840×680px、视口减 24px，图片等比完整显示。产品“保存图片”与下载错误提示保留。
- 已按代码入口检查并迁移产品/辅料/供应商/首页/成本及公共图片组件，覆盖样品、采购、客户商品、发货、监控和财务等使用方；详情预览补用原图。PDF、导出长图和资源历史文字弹窗保持各自展示规则。
- 本地已修改，待迭代统一验证；未运行应用测试或浏览器验收，前述历史测试结果不能用于本轮验收。统一验证范围扩大为公共图片组件、各接入页面与嵌套弹窗，详见[本地交接记录](../../deliverables/pjm/IMAGE_PREVIEW_UI_LOCAL_2026-11-20.md)。
- 原分支与基线不变，全部修改未提交、未推送、未合并、未发布；没有启动或重启服务。

## 本轮追加：子体详情可读性与父体删除保护

- 用户直接要求移除完整资料跳转、关联项显示名称、父体仅在子体全部删除后允许删除。
- `SkuDetailDialog.vue` 改为按需读取供应商关联和辅料关系接口中的名称，保留数量/采购链接等资料；增加权限、加载、重试和请求过期保护，移除父体跳转链接。
- `ProductsView.vue` 与 `CatalogDeleteDialog.vue` 阻止有子体父体的确认删除；`CatalogDeletionService.java` 在事务内锁定父体和未删除子体后校验，所有子体状态均阻止父体删除，返回 `409 PRODUCT_HAS_VARIANTS`，不触发级联逻辑删除。
- 本地已修改，待迭代统一验证；本轮累计验证范围现包括前端 quality、浏览器验收及**后端 `./mvnw clean verify`**。新测试及历史删除回归已适配“先删子体、再删父体”，尚未执行；无数据库迁移。
- 原分支、基线和写入归属不变，全部未提交、未发布。详见[本地交接](../../deliverables/pjm/SKU_DETAIL_DELETE_GUARD_LOCAL_2026-11-20.md)。

### 子体关联详情继续完善（同迭代追加）

- 用户要求采购/辅料展示更多资料并优化 UI，以及列表供应商/辅料列可点击查看。
- `SkuDetailDialog.vue` 按用户密度反馈改为紧凑表格，移除概览栏和大卡片；联系人/微信、采购/电话与辅料规格/用量/损耗率并排展示，备注、联系图片和更新时间按行展开，默认收起。保留辅料图片、类型及两种状态；损耗率按百分比显示。关系数据先展示，详情最多四个并发请求，局部失败可单独重试。
- `ProductsView.vue` 子体供应商/辅料数量可直接打开对应详情页签；普通详情保持基础信息入口，权限不足不开放资料入口。
- 增补直接打开页签、资料字段、展开/收起、损耗率、部分失败重试及列表入口测试；尚未执行。局部格式整理与 `git diff --check` 通过，浏览器紧凑表格与展开布局与累计前后端门禁留到交接统一执行。无新增后端变更，未提交或部署。详见前述[本地交接](../../deliverables/pjm/SKU_DETAIL_DELETE_GUARD_LOCAL_2026-11-20.md)追加记录。

### 产品新增与编辑的关联表单（同迭代追加）

- `ProductForm.vue` 的供应商/辅料区域改为可编辑紧凑表格，选择与数量同排、备注按需展开；辅料用量和单位同列，输入保持 40px，保存中禁用关系数据修改。共用表单覆盖新增、编辑、复制和单 SKU 编辑，原保存规则及损耗率比例不变。
- `ProductSupplierFilter.test.ts` 增补关系编辑、备注保留、校验定位、提交值及禁用/解除用例，尚未执行；仅局部格式检查和 `git diff --check` 通过。本地未提交、未部署，待迭代统一门禁和浏览器布局验收。详见[本地交接](../../deliverables/pjm/SKU_DETAIL_DELETE_GUARD_LOCAL_2026-11-20.md)。

### 产品管理收尾扩展（本地实现，待迭代统一验证）

用户批准按序实施 19 项收尾清单，并修订权限为角色依赖联动、库存为子体可操作及父体汇总、复制包含供应商与辅料。已完成本地代码与用例维护；具体行为、迁移及待验边界见[产品收尾实施记录](../../deliverables/pjm/PRODUCT_CLOSEOUT_LOCAL_2026-11-20.md)。继续同一未提交工作区，未授权发布。新增 V98 权限依赖回填和 V99 子体库存表；21:40 按用户故障修复指令同步本地后端并应用 V98/V99；原“产品不存在：page”已消除，当前 Safari 产品列表正常、后端 health 为 UP。针对性 8 个后端测试通过；完整门禁仍在交接前统一执行。线上未变更。

## 本次文档检查记录

2026-11-20 在仓库根目录执行：

- `git diff --check`：通过。
- `python3 -` 内联文档检查：通过；检查本次 14 份 Markdown 的 152 个本地链接，以及接手指南模块表的 60 个前后端路径，缺失项为 0。检查从 `git diff --name-only` 与 `git ls-files --others --exclude-standard` 收集文件，解析 Markdown 相对链接并用 `Path.exists()` 校验；模块表路径按前后端根目录分别检查。
- `git diff`、`git status --short` 和新增文件内容审阅：仅本次文档范围；无暂存、无业务代码改动或其他任务修改。

相对链接检查不验证外站可达性或锚点，不代表业务验收。未运行应用测试；前述 Production 成功记录仅作发布事实证据。

## 后续更新要求

状态更新必须带日期、基线完整 SHA、证据、适用环境和未核实范围。完成或取消的任务及时移入对应交接记录；替换大段历史状态时归档旧版。下一位模型应先读本报告，再按照[接手指南](../04-engineering/PROJECT_HANDOVER.md)定位代码，不能仅凭“上次已完成”继续合并或部署。

## 接收启动窗口修正（2026-11-26）

合并PR32后的main CI在TERM清理测试中出现5秒等待超时（PR和Production前置工具测试曾通过）。本地40次启动窗口复现出现2次相同失败：TERM早于接收子进程exec完成时可能被忽略。修复清理逻辑，在TERM后对同一个只负责临时文件接收的直接子进程补KILL并wait，不涉及应用服务；100次启动窗口测试及完整9项发布工具测试通过。此为真实修复，不靠重复运行原失败门禁放行。服务器目前仍是此前安装的2fb8852版本，新增清理修正尚未同步。

PJM尝试在浏览器门禁阶段取消恢复Production，但GitHub取消接口报500/无有效返回，未确认取消；重新读取时流程已进入实际deploy。未再次中断传输、未启动并行部署。最终结果另记。
