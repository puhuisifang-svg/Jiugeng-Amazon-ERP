## ERP-178 选品两页已部署（2026-12-30，PJM）

- [PR #77](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/77) 对应应用 `4d4391af705f3d2813f915b841afc38184e0e066`。[实际 Deploy](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52697892802/job/163091852515#step:6:1)、备份、健康、132 项迁移和主备入口版本核验通过；见[发布回执](../08-project-management/STATUS_REPORT.md)。本次只有前端、测试和文档变更，后续纯文档归档不替换应用。
- 排查时先核对版本及 MarketResearchView 的 CSS、JS。两页首次进入或恢复记录只读本地数据；外部查词需写权限及明确确认。发布包及主站静态资源已用合成接口验证，不将回归结果视作真实计费或设备执行凭证。

## ERP-178 选品 · 关键词研究（2026-12-30，同轮追加）

- `/selection/keywords` 由 [MarketResearchView](../../frontend/src/views/MarketResearchView.vue) 保留最近一次选词页面。从关键词跳到搜产品或机会分析后，通过「返回关键词研究」恢复原词表、筛选、展开行和勾选。另带 ASIN 或词的新链接按传入条件打开。
- [竞品对照选词](../../frontend/src/components/oalur/KeywordResearch.vue) 提供竞品反查、拓展相关词、精准查词、词频与流量。首次进入优先使用传入条件，无指定条件则从数据池近期反查提取至多三款，仅读本地。无历史反查时使用[竞品选择器](../../frontend/src/components/oalur/KeywordPicker.vue)输入或选择 1–6 款。最近查询的多款组合仅留在当前页面内存中。周期按美国站上月或上一个周六初始化，可选历史周期。
- [共享查询逻辑](../../frontend/src/components/oalur/useMarketWords.ts) 保留各 ASIN 的独立响应及失败信息。[对照词表](../../frontend/src/components/oalur/KeywordResults.vue) 和[筛选排序逻辑](../../frontend/src/components/oalur/useKeywordTable.ts) 按同词首个命中商品展示搜索量、日均和 CPC，分款显示自然位及广告位。有款缺少可比数据时暂停共同、部分共有和单款分类。数据说明可查看每款来源与时间。[按需确认](../../frontend/src/components/oalur/KeywordConfirm.vue) 先查本地，写权限用户确认后才发起按需请求。沿用原接口和费用策略。
- [样式](../../frontend/src/styles/keywordResearch.css) 使用共享密度变量、单选控件和日期选择器，自选月份保留原生 month 控件。桌面固定表头，窄屏排名并入词下方。参见[组件测试](../../frontend/src/components/oalur/KeywordResearch.test.ts)、[浏览器场景](../../frontend/e2e/keyword-research.smoke.ts)和[本地验证记录](../08-project-management/STATUS_REPORT.md)。

## ERP-178 选品 · 机会分析（2026-12-30）

- 路由 `/selection/opportunity` 通过 [MarketResearchView](../../frontend/src/views/MarketResearchView.vue) 与 [MarketWords](../../frontend/src/components/oalur/MarketWords.vue) 进入[逐词研判](../../frontend/src/components/oalur/OpportunityReview.vue)。[共享查询逻辑](../../frontend/src/components/oalur/useMarketWords.ts) 负责精准查词、相关词、分页、收藏和快照。机会分析无指定条件时优先展示收藏，其次尝试本地最近关键词组，无结果则进入输入区。进入页面和恢复记录均只查本地，按需查询经预估和确认后才提交。
- [当前词详情](../../frontend/src/components/oalur/OpportunityDetail.vue) 按查询类型、反查商品、词与周期暂存本次分析上下文。点击“鸥鹭数据”查看来源与原始回执，“指标与试算”查看判断依据。[参考商品](../../frontend/src/components/oalur/OpportunityReference.vue) 从本地商品库按 ASIN 或标题查找，低匹配度需核对。[试算](../../frontend/src/components/oalur/MarketTrial.vue) 区分仅用于本次与按 ASIN 保存。AI 沿用 [CodexTasks](../../frontend/src/components/development/CodexTasks.vue)，核对有效查询组、版本与证据后逐项保存个人建议。资料变化时标记历史建议。
- [页面样式](../../frontend/src/styles/opportunityReview.css) 在机会分析范围内使用共享控件高度、间距与字号。桌面词表与详情各自滚动，宽度不超过 720px 或高度不超过 430px 时可收起词表。周选沿用共享 DatePicker，月选保留原生 month 输入，避免引入日粒度。见[组件测试](../../frontend/src/components/oalur/OpportunityReview.test.ts)、[浏览器场景](../../frontend/e2e/opportunity-review.smoke.ts) 与[本地验证记录](../08-project-management/STATUS_REPORT.md)。

## ERP-177 上新巡店分页修复已部署（2026-12-30，PJM）

- [实际 Deploy](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52676013503/job/163020495482#step:6:1) 已将应用 `d59b04abbb8aab4c8b2e9ffc2e15f1e2df85a861` 上线。两入口版本、备份、健康及 132 项迁移核验通过；[发布回执](../08-project-management/STATUS_REPORT.md) 记录了候选、包校验与结果报告。后续纯文档提交不代表新的应用版本。
- 排查请区分修复前的历史提示与新运行记录。只对照后续正常排期产生的当次覆盖分项、停止原因和本店档案，不把短末页当作达到页数上限，也不把一次成功等同于全店覆盖。此次未调整每日北京时间 08:00 排期、重写历史或额外发起收费巡店。

## ERP-177 上新巡店分页与核查（2026-12-29，本地）

- 生产巡店计划单独生效。关注店铺改为每日北京时间 08:00。检查时同时核对 `local_time`、`time_zone`、`interval_days` 和实际的 `next_at`。手动巡店保留未来的已排时间。V131 保留升级时已有排期，不能仅从新默认时间推断下次触发时间。
- [WatchSupplement](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchSupplement.java) 在有明确总数时按各页累计返回条数判断末页。没有可靠总数时，按满页与否继续判断。达到已知商品停止条件需页末连续五项在本店档案中，遇到归属未核实或重复行时保守处理。老店的稀疏匹配页可继续查询已有证据表明存在的后页，新店仍先建立首页基线，每店最多三页。空查询、整页重复和真实达到上限需与完整末页区分。
- [WatchCollectionTarget](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchCollectionTarget.java) 新写入的 `watch_run.coverage_json` 增加 received、discarded、unverified、duplicates、known、baseline、recent、unknownDate、backfill。按店铺汇总，不能和跨店去重后的款式数直接相减。旧缓存没有原响应条数时以规范化行数计算。对账需同时核实任务原因、鸥鹭上新监控搜索分项和 ERP 估算额度差额。单次巡店不能证明未读取的页面没有新增。生产发布状态见[状态记录](../08-project-management/STATUS_REPORT.md)。

## ERP-176 上新监控生产样式已部署（2026-12-29，PJM）

- [实际部署](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52461644898/job/162293872118#step:6:1) 的应用版本为 `f925fc7aa708f10013c371209f8ae20636409e09`，双入口版本、每入口 40 项页面及静态资源、备份、健康和原 132 项迁移均通过，详见[发布回执](../08-project-management/STATUS_REPORT.md)。归档提交不代表新的应用版本。
- 排查配色时先对照 `/version.json`、页面加载的 WatchStoresView JS/CSS 与同一次 Production 包的文件摘要，再用隔离接口检查计算样式、品牌栏是否重复、主内容外层是否溢出及第十款结果展开后的操作可见性。临时验证须覆盖 `/watch/stores` 和 `/index.html` 两个静态入口，不用付费巡店或真实 AI 提交验证展示问题。

## ERP-176 上新监控生产构建样式排查（2026-12-29）

- [上新监控](../../frontend/src/components/WatchDiscovery.vue) 复用应用导航和面包屑。列表、逐款详情和 AI 面板的配色及滚动在 [watchInbox.css](../../frontend/src/styles/watchInbox.css) 中维护。外层由 WatchStoresView 的 scan-active 限定，批量结果按内容高度排列，由整个分析面板滚动。
- 遇到开发版正常、生产包背景透明时，在 frontend 运行 `pnpm build` 后执行 `pnpm exec playwright test watch-inbox`。该[浏览器用例](../../frontend/e2e/watch-inbox.smoke.ts)通过 Vite preview 加载 dist，使用合成接口。对照实际计算的前景色、背景色及边框，检查 `light-dark()` 构建转换后所在元素是否继承了同一作用域的配色定义。列表、单款、批量、最后一款、详情与店铺管理截图应打开核对。

## ERP-175 上新监控已部署（2026-12-28，PJM）

- 线上应用 `bd78e119f484612179fdd69c029336890bcfb525`，见[实际部署](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/52327355822/job/161839347782#step:6:1)及[发布证据](../08-project-management/STATUS_REPORT.md)。停写备份、健康、双入口及生产 Flyway 130→132 成功。出现异常先核对线上版本、迁移及备份，保留旧包，按实际库状态评估前向修复。
- V131 将 STORE 来源改为 `oalur-us`，停用 WATCH_NOVELTY，取消两类旧 QUEUED、RUNNING、RETRY 任务并清除租约。保留 STORE 启停状态、自定义时间、间隔和已排 `next_at`，仅原未自定义默认计划在下一次续排时采用北京时间 08:00。V132 建立个人标记与款式任务表。用包内同版 SQL 在隔离 H2 MySQL 模式验证 82 项，包括暂停、自定义、历史、无关计划与在途任务；生产已核到脚本及成功顺序，不把演练行数当作生产逐行复查。
- 上新仅用鸥鹭增量巡店。上线前管理员同步页显示已连接；上线后验收机锁屏，后台页会跳过状态读取，未取得新的连接回执，不能据默认“待连接”断定失效。复核时在前台读取鸥鹭同步页及上新监控状态；无需点巡店或换发令牌。开发机配对按环境、账号、会话、设备和时效隔离，不跨环境复用。以下为本地实现记录。

## ERP-175 上新监控与鸥鹭增量巡店（2026-12-28，本地）

- 正式入口为 [WatchStoresView](../../frontend/src/views/WatchStoresView.vue) 与 [WatchDiscovery](../../frontend/src/components/WatchDiscovery.vue)。[useWatchScan](../../frontend/src/composables/useWatchScan.ts) 管理搜索、店铺、待看 / 已处理 / 全部、历史档案、逐款浏览和个人标记。店铺管理保留关注、暂停、恢复、计划和批量操作。卡片和快看共用受控图片组件。测试模式保留原模拟入口。
- GET /api/v1/watch/discovery 经 watch.WatchDiscoveryController 读取 WatchScanCatalog。按 ASIN 跨店去重，取最早发现和最近档案，父 ASIN 唯一且有效时才合款。筛选、分组、统计均在分页前完成。历史档案可在全部中查看，只有新发现的近期或日期未知商品默认待看。V132 的 watch_scan_state 按账号与 ASIN 保存决定，版本冲突整批回滚。加入监控或候选池调用原接口，成功后单独记录标记，撤销查看不会删除业务记录。
- [useWatchScanAi](../../frontend/src/composables/useWatchScanAi.ts) 与 [WatchScanSheet](../../frontend/src/components/WatchScanSheet.vue) 共用 /api/v1/watch/discovery/ai。单款与批量调用 watch.WatchScanTasks，每批最多 10 款，watch_scan_task 按账号和款式复用在途任务及返回结果。调试时按 watch.read + watch.write、开发机配对状态、任务状态、领取设备、返回字段逐项核对。共用开发机入口 development.CodexTaskController 通过 iam.CodexQueue 分发，iam.CodexDelegation 校验当前用户能力。原有模块的任务权限、界面和业务流程保持不变。
- 在已配对的开发机 Codex 手动领取，按需核对已有缩略图并确认回传。AI 只提供初筛建议，单独展示所用 ASIN。不会自动处理商品，也不会调用付费采集。离开面板后仍可从 AI 记录找回任务。取消未返回任务可重新提交。未配对或到期时页面仅提供配对引导，刷新状态及返回浏览器标签页会重新核对配对。指纹对应开发机配对码的前缀，已领取任务需原开发机进程回传。主图在提交时尚未缓存的，首次领取时用原始图片地址补查缓存。AI 待办、记录分页及领取列表以仍在本地档案中的款式为准。
- 服务端排查顺序为 collection.CollectionService → watch.WatchSupplement → oalur.OalurStorefront.sellerPage → watch.WatchCollectionTarget。V131 将 STORE 计划切为 oalur-us，取消旧任务，停用 WATCH_NOVELTY，保留已完成记录、暂停状态和自定义时间。未自定义的默认时钟改为北京时间 08:00，已有 next_at 在下一次调度时按新时钟续排。应用默认启用，开发机通过 ERP_COLLECTION_WATCH_AUTOMATIC=false 暂停定时巡店，手动请求仍可能计费。
- 每个美国站卖家通过 SEARCH 按 generateDate 查询，按北京时间同日复用同页命中或无数据结果。仅接受返回页中购物车卖家明确匹配的商品。新店首轮以最新一页建档。已建档店铺在可能还有更多结果且页尾未与历史充分重合时才继续，最多三页。搜索窗口不证明全店覆盖，未见不推断下架。失败、空结果、部分覆盖分别保留提示。
- 去重范围含已提升的人工快照、历史基线、各来源商品和发现事件。已知商品不改写。新出现的商品按美国站参考上架日区分近 30 日、日期待核实和历史补录，前两类进入待看。参考日期不写入亚马逊首次可用日期。巡店不逐款补查，不触发产品监控、候选池或新品开发写入。

## ERP-172、ERP-173 已部署（2026-12-25，PJM）

- [PR #68](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/68) 合入，线上应用 `a14c9dda21e898d67f53a0e0c3aa04a2c709f990`。[Production 51744498713](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744498713) 实际部署成功，双入口版本、库及本地文件备份、健康和 130 项迁移集合通过。无新增迁移，短信仅确认受理。
- 两个鸥鹭配置页及相关静态资源已核对，三个视口下用隔离的发布包和合成管理员验证了入口。真实登录权限、私有 OSS 可用性、候选池与新品开发图片实际速度待已授权浏览器核验；未生成密钥、改绑定或额度。见[正式回执](../../deliverables/pjm/ERP172_173_PRODUCTION_RELEASE_2026-12-25.md)。以下交接及本地记录为历史阶段。

## ERP-172、ERP-173 鸥鹭首次连接与图片读取（2026-12-25，本地）

- 管理员从「选品管理 → 鸥鹭同步 → 连接 API」或「系统管理 → 鸥鹭额度设置 → 密钥与账号」进入同一个配置窗口。已有连接从「密钥与账号」管理。首次生成仅在服务端完成，绑定应用或验证已有令牌需单独操作。访问生产页面须使用 HTTPS。权限沿用 `system.users.manage`。
- [密钥管理](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurVault.java)优先使用原有外部密钥文件。未指定时使用开发资料目录的同级私有目录 `.oalur-private/vault.key`。部署前确认服务身份有创建权限，文件系统支持 POSIX 权限和硬链接。目录 0700，密钥 0600，不进入业务文件、图片存储、安装包或日志。每个环境单独生成并由运维在受控位置单独备份，恢复数据库时配套恢复该环境原密钥后重启。已有绑定缺少密钥或当前密文无法读取时禁止重新初始化。严禁从开发机复制密钥到生产。
- [手传候选图](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/launch/CandidatePictures.java)保留数据库原件。启用私有 OSS 时新图同步保存原件及 800 像素以内的 JPEG 预览。旧图按需补齐，只有对象确实不存在时才回读数据库，存储或权限异常返回错误。上传事务回滚会尝试清理本次新对象。外部采集图沿用受控镜像，卡片读取专用预览。新品开发继续使用开发文件及其 640 像素以内的图片预览，资料库沿用独立授权。
- 服务端先检查文件归属和权限，再处理条件请求或缓存。候选预览最多 24 MiB、512 项。前端[私有预览](../../frontend/src/api/privatePreview.ts)复用会话缓存和并发队列，缓存最多 32 MiB、200 项、60 秒。换账号或权限变动清除。放大与下载独立读取原件。详见[验证记录](../08-project-management/STATUS_REPORT.md)。

## ERP-163～171 已生产发布（2026-12-25，PJM）

- [发布 PR #65](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/65) 已合并，[Production 51738387018](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51738387018) 实际deploy成功。线上应用 `e8dd7280d782892769d96df69468814caa30c9d4`，双公网版本HTTP200且匹配；健康、库/文件备份及130项实际迁移集合（含V119～130）通过。
- 用户授权本轮全量发布，Codex 依据 ERP-165 r9/r11 的既有变更范围澄清交接措辞，保留候选的 STORE Apify 优先与鸥鹭补缺，未另改预算或生产开关；未改预留机制，未付费探测。鸥鹭独立密钥/绑定尚未独立核验，不宣称已绑定。
- 短信accepted仅代表受理。实际deploy134秒、完整流程392秒、上传零重试。[完整发布证据](../../deliverables/pjm/ERP163_171_PRODUCTION_RELEASE_2026-12-25.md)保留精确SHA、迁移、最终报告及验收边界。下方本地/交接记录为历史阶段，不代表当前未发布。

## ERP-163 至 ERP-171 发布前检查（2026-12-25）

- [本轮统一验证](../08-project-management/STATUS_REPORT.md)涵盖下方 ERP-163 至 ERP-171 的本地记录。生产基线至目标新增 V119–V130，已有记录的环境须先备份数据库及文件，再核对完整 130 项迁移集合。不要将开发机的凭据、密钥文件、额度记录和服务配置打包发布。
- [鸥鹭缓存](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurPool.java)在正常启用 Flyway 的环境于迁移后执行历史商品与关键词回填。仅做配置验证且显式关闭迁移时不运行回填。生产单独核对 `erp.oalur.key-file` 文件可读、32 字节且权限仅限所有者。无密钥可启动 ERP，但无法新增绑定，部署成功不代表账号已连接。开发机上使用的 [Codex 连接器](../../scripts/codex/README.md)配对也独立于生产部署。

## ERP-171 报关单查看和编辑（2026-12-25，本地）

- [报关管理](../../frontend/src/views/CustomsDocumentsView.vue)按单号、详情均以只读模式打开。修改原单须点「编辑」，要求 `products.write` 且单据未作废、文件未完成。新建和复制有独立模式，导出仍按 `products.export` 和原有单据条件判断。
- [单据弹窗](../../frontend/src/components/CustomsDocumentEditor.vue)还会核对最新单据的作废和完成状态。只读时展示单据保存的发货人，商品明细可查看。复核入口相互切换时运行[报关冒烟测试](../../frontend/e2e/customer-customs-picker.smoke.ts)中的 `customs validation`。

## ERP-170 上新监控的跟踪建议（2026-12-25，本地）

- [店铺列表](../../frontend/src/views/WatchStoresView.vue)继续分开读取店铺和北京时间今日汇总。快捷筛选统计匹配店铺数，行内数字为该店发现记录数。今日新品、今日上架数字分别进入当天的新品记录和上架记录。普通详情优先最近 7 个北京日期的上架记录，无记录则显示在线产品。
- [详情](../../frontend/src/components/WatchStoreDetail.vue)只读取当前店铺和事件。[判断逻辑](../../frontend/src/composables/watchDiscovery.ts)按 ASIN 关联商品，按事件分别计算。近 7 天优先跟踪要求监控中、候选或确认新品、近 7 天发现、美国西部日期距首次可用 0–14 天、近 48 小时观测到且没有连续多次未见。近 7 天待核实按有效 PENDING 统计。疑似新品仍计入今日新品。日期补采不改变首次发现日。与服务端数量不符时先查时区及人工覆盖状态。
- 补采检查店铺启用和采集权限，人工标记沿用版本和写权限。添加产品监控校验监控写权限，按返回 ID 和读权限显示链接。转候选要求商品快照、店铺读权限及选品写权限。不从其他模块批量请求未纳入范围的商品，未改变采集、计费和定时任务。

## ERP-169 产品监控的选品判断（2026-12-25，本地）

- [监控列表](../../frontend/src/views/ProductMonitoringView.vue)保留服务端分页。本页优先排序、详情上一款和下一款、返回滚动位置只在当前页面上下文生效。单款加入候选与列表批量加入共用原接口及写权限。直接打开详情链接没有本页顺序。
- [列表和详情的初筛逻辑](../../frontend/src/components/oalur/monitorInsight.ts)在 [monitorMarket](../../frontend/src/components/oalur/monitorMarket.ts) 合并后执行。手填销量含零优先，未填采用有效鸥鹭 API 销量。父体估算及购买下限只作参考。按字段时间和过期标记检查时效，48 小时为参考窗口。近 30 天达到 100 件后，最近三个完整月逐月上升且首尾增长至少 20%，或评分不高于 4.2 且评分数至少 30，才提示优先跟进。暂停、演示、不可售、连续下降、来源冲突等有独立处理。检查差异先核对站点、ASIN、来源、手填值及字段时间，再查完整月份。
- [监控详情](../../frontend/src/components/ProductMonitorDetail.vue)仅显示有对应资料的趋势或关键词页签。复用 [CandidateDemand](../../frontend/src/components/launch/CandidateDemand.vue) 的 `populatedOnly` 模式，无有效数据时优先商品资料。采集任务状态与历史快照独立显示。未修改监控任务、鸥鹭同步或存储方式。

## ERP-168 候选详情研究区（2026-12-25，本地）

- [CandidateBrief](../../frontend/src/components/launch/CandidateBrief.vue)负责市场参考、人工值和逐项来源。[CandidateQuickPick](../../frontend/src/components/launch/CandidateQuickPick.vue)通过 CandidateAssessmentDialog 读取有效美国站 ASIN。对应的 [MarketExtras](../../frontend/src/components/oalur/MarketExtras.vue)在右栏挂载一次，概览插槽显示 [CandidateDemand](../../frontend/src/components/launch/CandidateDemand.vue)。无适用 ASIN 时保留趋势空态与人工录入。其他入口沿用折叠方式。
- 同一款切换研究栏目保留趋势周期、试算输入及评论选样，换款按候选 ID 隔离。保存试算与选样仍由用户触发。AI 资料经 researchEvidence 传到 CandidateAssistant。检查资料来源时先核对当前 ASIN 和勾选项，再查市场数据时间及人工标记。查看本地样本与主动请求鸥鹭分别处理。

## ERP-167 订单转待发货的备注（2026-12-25，本地）

- [OrderShipmentDialog](../../frontend/src/components/OrderShipmentDialog.vue) 只在打开新的安排时用 [initialShipmentRemark](../../frontend/src/ui/shipmentRemark.ts) 合并订单和本行明细的备注，最终按用户确认的发货备注提交。OrderShipmentService 按原流程保存。编辑、转今日及退回沿用发货记录，不动态读取订单备注，不批量修改历史。
- 同一工具的 `separateRequirements` 保持备注原文和富文本索引。有关联订单时，特殊需求若与备注首段或末段以换行分隔的完整内容相同，不再重复展示。独立特殊需求即使清空备注也保留。

## ERP-165 鸥鹭精准查词分批与商品组合筛选（2026-12-25，本地 r14）

- [鸥鹭精准查词](https://docs.oalur.com/api/normal/keywords-query.html)示例使用 `keywords` 数组。公开文档未写数量上限，本次实测 101 词返回 50535，说明最多 100 词，100 词成功。ERP [解析入口](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/MarketQuery.java)限制去重后每次 500 词、合计 16,000 字符、单词组 140 字符，后端按站点、周或月、统计期分开，英文不区分大小写，保留词组内空格。
- [V130](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V130__oalur_keyword_index.sql)增加 `oalur_word`。[按词读取](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurWords.java)在启动时按原时间补建历史索引，标记为 `SYSTEM/WORD_SEED/v1`。精准结果优先，挖词页仅复用同统计期、有搜索量的明确返回项，取两项时效中较短者。精准查询明确无数据的词按 EMPTY 间隔重查。缺词按 100 分批，成功一批写入一批。单实例并发按周期等待后重读，数据库事务不覆盖网络等待。查询失败不写无数据。仅查本地不请求网关，也不写组合。
- `oalur_pool` 保留查询组及来源的最早时间 `_sources`，用于历史、时效和[机会分析复核](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OpportunitySource.java)。新组合通过按需查询保存，完整命中时不调用接口。核验组版本、主词及对照词，不把旧组续期。无原始参数的旧证据仍须通过原组核验，有逐词记录时同时核验词数据。
- [产品筛选](https://docs.oalur.com/api/normal/product-search.html)允许关键词、品牌、店铺、卖家 ID、父 ASIN 和类目 ID 数组。ERP 自设每个维度最多 20 项，同组按规范化条件、排序、页码缓存。组合页不能证明单个条件的全部商品，也不代表单个卖家的完整清单。店铺监控仍单独核对购物车卖家归属。详情、月趋势、评论、反查、词频、流量分布仍按单 ASIN 查询，挖词按单个种子词分页。类目继续复用美国站结果。见[实测记录](../08-project-management/STATUS_REPORT.md)。

## ERP-165 鸥鹭多接口缓存对账（2026-12-25，本地 r13）

- [官方网关适配](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/MarketGateway.java)将 30 天商品行情、资料、尺寸与费用映射到同一条详情请求，近一天与历史月份按不同期间请求。关键词按统计期、模式与规范化条件分开，评论区分父体和子体。一次返回多行或多个精准词仍按一次成功响应计。实测范围见[状态报告](../08-project-management/STATUS_REPORT.md)。
- [数据池](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurPool.java)对比各组资料时间与最近详情查询时间。如果上一次详情没有返回一组当时仍有效的字段，旧值到期后继续标为历史。自该次详情起，在无数据重查间隔与该组时效范围内，主动读取该组或读取关联行情都避免重复发起同一请求。任一时效结束即可重新查询，显式强制刷新仍生效。详见[回归用例](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/oalur/OalurPoolTest.java)。
- 对账先刷新共享账号额度，记录独立额度、已用、请求数和预留，再查单项、刷新额度、按相同条件智能复查、再次刷新额度。区分外查无数据与成功空列表，检查数据入库时间与二次读取内容。上新监控用店铺模块读取卖家结果，外部选品控制器不接受内部 WATCH 来源。

## ERP-165 九更ERP独立鸥鹭额度（2026-12-25，本地 r12）

- 管理员从“设置 → [鸥鹭额度设置](../../frontend/src/views/OalurQuotaView.vue)”或[鸥鹭同步](../../frontend/src/views/OalurSyncView.vue)入口查看。管理查询和调整均要求 `system.users.manage`，见[管理接口](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurController.java)的 `GET/PUT /api/v1/oalur/erp-quota`。同步状态中的 `erpQuota` 与原 `invokes/remaining/quotaAt` 独立。管理写入校验总额、当前占用及设置版本，记录调整前后的审计信息。
- [V129](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V129__oalur_erp_quota.sql)在各自部署的数据库中建立额度与请求预留表。每个库初始总额 10,000，从建表时开始累计，历史统一池的查询结果不追扣。调整总额、重新绑定、换令牌和跨月均保留已消耗量。环境隔离依靠本地与线上使用不同数据库，不能共用或跨环境同步这两张表。
- [网关](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurApi.java)在业务请求出站前通过[九更额度服务](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurBudget.java)独立短事务预留。所有功能共用当前环境的额度，HTTP 请求期间不持有额度锁。按网关成功响应估算每次扣 1，按页计，不按返回商品行数计。即使随后的业务解析或入库失败，也不回退已成功的外部查询。网关失败、50404 和超时释放预留，401 重放只扣成功请求。换取令牌、查账号额度、缓存复用、等待同一请求及仅预估都不扣。进程异常后预留最长 5 分钟失效，超时或异常退出无法确认的实际收费以供应商为准。
- 额度用尽时阻止新业务查询，原账号仍可验额，缓存仍可复用。同步中断当日可提高总额度后点“重试剩余商品”。业务请求数包含失败与重试。历史“额度分析”按近 30 天业务处理结果汇总，范围和计数时点不同。核对共享账号时参阅[鸥鹭接入指南](https://docs.oalur.com/guide/getting-started.html)与[返回码说明](https://docs.oalur.com/guide/introduce.html)。独立额度估算不代表共享账号实际扣费。

## ERP-165 上新监控单店实测后的补查规则（2026-12-24，本地 r11）

- 以下更新 r9 的单项缺失与同店商品处理。[Apify 店铺适配器](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/ApifyAdapter.java)默认按最新排序最多取 3 页。[V128](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V128__watch_rating_count.sql) 保存可空评分人数。主来源明确为 0 人时保留原意，不拿旧星级替换，也不因此调用鸥鹭。
- [补查入口](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchSupplement.java)先读统一池。多件商品里即使只剩一件缺项，也可查一页卖家。主来源只有一件商品时仅读已有卖家页缓存，再按需查详情。最多再发两次单品查询，含上月历史资料。历史只补标题和图片。优先补这两项，跳过有效期内已查过的项。主来源最终失败时只用一页卖家结果。每轮上限指业务查询次数，手动重跑另算，计费以账户实际扣量为准。
- [卖家校验](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurStorefront.java)仅取第一页最多 100 件美国站同购物车卖家商品。[写入](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchCollectionTarget.java)将额外 ASIN 以独立来源和原观察时间归在同一任务中。首次补充建档不报上新。查任务时区分原商品补字段数、另匹配同店商品数和原商品仍缺项数。页面按店铺与 ASIN 合并，保留主来源有效值。任一来源的有限结果都不能证明全量库存或下架。
- 单店排查应限定调度目标，避免全局开启后启动其他到期计划。复核优先读已完成的 Apify 数据集和本地池。详见[状态记录](../08-project-management/STATUS_REPORT.md)。

## ERP-165 上新监控的鸥鹭补充（2026-12-24，本地 r9）

- [采集调度](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionService.java)的 STORE 在到期或手动更新且没有在途任务时优先用已批准的 Apify。未开启时沿用可用的亚马逊网页来源。两者都关闭时不调度，不用鸥鹭单独启动店铺轮询。沿用原 Apify 预留、日限额、单次限额和远端运行号。产品监控、候选池和首次可用日期补采的来源选择不变。
- [店铺补查](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchSupplement.java)在调度结果写事务外执行。主来源仍在运行或可重试时继续等待。正常商品只补标题、图片、价格及评分缺口，先读有效池记录，多件缺项时最多查一页卖家，再最多查两个 ASIN，优先标题及图片。单件缺项直接查详情。仅有搜索摘要时允许补查详情，详细资料及空结果仍按有效期复用。按 [鸥鹭卖家查询](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurStorefront.java) 和用量模块 WATCH 排查。页面读取不触发外部查询。
- 主来源最终失败时只查美国站卖家第一页。只有本次搜索返回的购物车卖家 ID 与店铺一致才能进入独立的 oalur-us 观测。无匹配、失效缓存或两边失败保留原记录。核对 [观测写入](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchCollectionTarget.java) 的来源、覆盖范围和采集任务原因。以店铺与 ASIN 跨自动来源去重，初次建档不发事件，旧缓存不重复记新，不以窗口缺失判断下架。鸥鹭上架日仅作参考，不推断亚马逊首次可用日期或覆盖人工判断。
- [详情及转候选](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchProducts.java)合并同一店铺和 ASIN 的观测，优先保留原始采集值。补充图片须通过可见店铺和精确 URL 授权。见[店铺详情](../../frontend/src/components/WatchStoreDetail.vue)与[店铺列表](../../frontend/src/views/WatchStoresView.vue)。详情可按当前结果筛选鸥鹭补充项。
- 本地继续关闭两种主采集来源。若将来开启，先核对积压计划及与产品监控共用的 Apify 预留预算。实际验证与未测范围见[状态记录](../08-project-management/STATUS_REPORT.md)。

## ERP-165 市场证据与 AI 分析复核（2026-12-24，本地 r8）

- [机会分析](../../frontend/src/components/oalur/MarketWords.vue)按选词保留周/月、统计期及命中的参考款。显示标题，按英文词重合度提示弱关联，需核对后才能连同该商品提交。该检查可能有误报或漏报，不能证明同品类。重新打开同一组合时，若当前选词或假设不同且服务端仍认可任务，点「恢复本次分析条件」复核原输入。过期任务不可沿用。
- [候选助手](../../frontend/src/components/launch/CandidateAssistant.vue)以评估页当前观察和勾选项为准。[新品开发](../../frontend/src/components/development/DevelopmentStudio.vue)区分转入快照与池内观察。无快照时按美国站 ASIN 只读补查。开发页签之间仅在同一项目、账号和站点内带入所选资料。核查 [证据投影](../../frontend/src/components/oalur/research.ts) 中的来源、ASIN、父体、字段采集时间、过期字段、销量与公开购买标识、评分数和评论数、流量词、费用及试算。选评只代表样本。
- [任务校验](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/CodexTaskController.java)与[市场来源核对](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OpportunitySource.java)在提交、领取、回传和采纳阶段检查来源变化。机会词和同批对照必须来自同一个有效查询。候选及开发核对商品身份和已附的指标，转入资料匹配原快照，最新资料匹配本地池。带市场证据的开发任务另需选品读取权限。核对模型实际输入应检查当前任务的 values.evidence 或 values.oalurEvidence，不能只看页面曲线。
- 按[连接器说明](../../scripts/codex/README.md)处理本人明确提交的任务。分析草稿、勾选采用和业务保存是三个步骤。草稿不会修改候选评估、风险处置、开发记录或上架资料。

## ERP-165 鸥鹭实测排查（2026-12-24，本地 r7）

- 对照[接口解析](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/MarketGateway.java)与[关键词页面](../../frontend/src/components/oalur/MarketWords.vue)核查原始条数、入池条数和当前页。词频和流量分布是无分页列表。分布优先读中文名称、英文名称，再用供应商类型代码。相同显示名保留各自占比。ASIN 反查仍只展示接口第一页的流量词。
- [图片解析](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurApi.java)将限定域名下的 Amazon 媒体实验路径还原为标准图片地址，再按已有规则校验。核对主图时分别看原字段、有效地址、图片授权和前端加载。空价格与空评分数应保持未知。
- [共享查询](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurPool.java)和[存储](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurStore.java)针对同一详情请求共享行情、费用、尺寸和基础资料。搜索摘要只返回部分字段时，按需补缺。内部 `_times._detail` 记录详情尝试时间，不能作为真实销售或佣金的观测时间。查旧数时看 `fieldTimes` 和 `stale`。只新增扩展资料时按有效销量判定同步状态，快照只记真实返回值。
- 查重复扣费时，先比较站点、周期、页码、参数和模式，再核对业务查询次数、`oalur_usage`、池记录和测试前后的官方额度。详情无数据和网络故障分开处理。配额为共享账户计数，不能单靠余额变化定位请求。

## ERP-165 鸥鹭统一数据池与选品（2026-12-24，本地 r6）

- [V127 数据表](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V127__oalur_pool.sql)和[统一入口](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurPool.java)负责美国站数据复用。首次启动从旧 API 快照及空结果导入一次，历史网页记录不作为有效 API 命中。按站点、操作、ASIN、周期、分页和筛选参数区分请求。标题、品牌、主图及 ASIN 反查词各 72 小时。查看 [OalurStore](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurStore.java) 的字段时间、缺失项处理、日月历史和时效边界。同一进程合并在途查询。多实例共享写入需另加协调。
- [市场接口](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/MarketController.java)的本地读取需要 `selection.read`，按需外查及个人方案写入另需 `selection.write`。监控单独授权。管理员在鸥鹭同步中管理时效和同步模式，强制刷新需要明确确认。调用统计记录业务请求与缓存命中，不作为供应商账单。API 凭据沿用原授权管理。
- [选品入口](../../frontend/src/views/MarketResearchView.vue)使用[共享客户端](../../frontend/src/api/market.ts)。搜索结果、趋势、评论与市场词可跨模块读取。收藏、成本假设、分析笔记和监控阈值按用户隔离。监控与候选仍优先保留人工及原采集字段。新增监控入口不触发即时 Apify 采集。详情为空且缺少标题或主图时，按自然月额外查询一次历史静态资料，仅补空缺。
- [成本与证据](../../frontend/src/components/oalur/MarketExtras.vue)供选品、候选和新品开发使用。机会分析通过现有 Codex 任务流按个人配对设备领取，只回填勾选的建议。项目分析明确区分转入快照和最新观察，设计和上架仍使用原有草稿与审核。缺少单品成交归因时不可将流量词当成出单词。新增研究页没有自动付费轮询。

## ERP-165 鸥鹭开放平台 API（2026-12-24，本地，替代网页采集）

- **本地 r3 已获准按需换发令牌。** 管理员通过[同步页](../../frontend/src/views/OalurSyncView.vue)的[授权弹窗](../../frontend/src/components/oalur/OalurAccount.vue)选择已保存应用或输入 AppID 与 Secret，明确确认后通过应用授权查询额度。验证不会发起商品请求。按[接入指南](https://docs.oalur.com/guide/getting-started.html)，重新获取访问令牌会使同一应用之前的令牌失效，其他系统可能需要重新鉴权。不会修改鸥鹭的 AppID 或 Secret。
- [V126](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V126__oalur_access_token.sql) 的原应用密文与访问令牌分开加密。APP 模式在[同步服务](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurSync.java)中检查同一应用，优先复用存量令牌。[客户端](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurApi.java)只在已知过期或明确的 401 时按需换发，每批或单次额度操作最多一次，仅重试被拒绝的 GET。令牌再次被拒时暂停。直接导入的访问令牌和旧版无续期授权的绑定不自动换发。状态轮询与启动本身不请求令牌。
- [诊断](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurErrors.java)依据[全局错误码](https://docs.oalur.com/guide/introduce.html)显示接口阶段、HTTP 状态、业务码和受控说明。50404 表示本次查询无数据，50405 表示尚未收录。详情无数据时继续已勾选的候选扩展，月趋势或搜索词单独成功时保存为仅资料。详情、公开购买量和自然月销量不可互填。按批次核查商品明细和快照，禁止记录原始响应、异常原文、URL、凭据或密文。每日任务使用北京时间和计划日去重。
- 管理接口需要 `system.users.manage`，业务查询按 `monitoring.read` 或 `selection.read` 鉴权并限定对应 ASIN。后端的 `erp.oalur.key-file` 指向原有独立 32 字节密钥文件，仅限所有者访问。
- [V125](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V125__oalur_official_api.sql) 使用独立 API 凭据、额度和计划日。旧网页配置和记录保留，网页凭据不再读取或使用，旧批次只供查阅。运行不需要浏览器、Node 或网页脚本。[同步服务](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurSync.java)只认 API 任务，手动整批计入当日计划。同一美国站 ASIN 合并查一次基础详情。可选月趋势、近 1 天销量和关键词只查询候选池，默认关闭。令牌失效暂停，重新验证后手动确认续传。额度、权限、网络异常保留未查项。单商品格式或身份异常继续后续商品，重试只查未处理和失败项。查看同步页时分别核对有销量、仅资料、无数据、失败和跳过。
- [快照白名单](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurSnapshots.java)通过[商品详情](https://docs.oalur.com/api/normal/product-detail.html)的 `period=last30` 读取 `sale_num`。单独保留月周期的 `amz_pub_sales`，不把销售额当销量。可选[月趋势](https://docs.oalur.com/api/normal/sales-volume.html)仅统计完整自然月，`last1` 按采集日逐次积累。[反查关键词](https://docs.oalur.com/api/flow-analysis/asin-keywords.html) 保留第一页最多 100 条有效词。单 ASIN 响应允许省略关键词记录的 ASIN，若给出冲突的 ASIN、平台或站点则排除。搜索量与日均搜索分列，未说明的周期和环比不推算。自然位、SP 广告位和建议 CPC 独立展示，缺少指标的词也保留。
- [候选需求指标](../../frontend/src/components/launch/CandidateDemand.vue)读取鸥鹭，左侧市场参考可切换核对来源，人工值需明确采纳才能改变。原 Apify 任务、预算、基线、候选观测和手填销量均独立。候选转入由 [CandidateDesk](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateDesk.java) 保存主款与参考款的鸥鹭快照。[新品开发](../../frontend/src/components/development/DevelopmentStudio.vue)按选品读取权限查看转入快照或最新美国站记录，不改写已保存的项目判断。旧项目没有历史时只能查看已同步的最新数据。
- Apify 缺项排查先确认最近一次鸥鹭快照与美国站子 ASIN 匹配。监控的[显示逻辑](../../frontend/src/components/oalur/monitorMarket.ts)不改历史和补录表单。[候选合并逻辑](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateMarket.java)用于列表、评估、主款与参考款快照。先在候选和监控采集结果间逐项补缺，再读鸥鹭，保留原始来源与时间，使用 `oalurFields` 和 `oalurObservedAt` 说明补充项。评估保留手填值及采纳日期。开发草稿的[市场依据](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/CandidateIntake.java)说明实际引用的补充项。旧项目缺项旁只显示参考值。新增可读栏位须同时核对[接口解析](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurApi.java)、后端快照白名单、前端类型与各页面的字段口径。
- 本地 r4 的[图片来源](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/oalur/OalurImages.java)对当前有效美国站目标及其最新快照逐项授权。详情优先取可信主图，缺失时从图片数组中选择合规地址。原图加载失败时[受控图片组件](../../frontend/src/components/AuthenticatedCatalogImage.vue)单次切换备用地址，继续校验读取权限。同步管理权限不授予外链草稿上传能力。排查时区分原始图、快照图和实际可用的本地缩略图。缺图、空卖点及以 ASIN 代替标题的显示占位可补充。原始数据、历史快照和人工输入保持不变。

## ERP-165 候选池和开发交接（2026-12-23，本地）

- 从 [候选池](../../frontend/src/views/CandidateWorkbenchView.vue) 及 [候选 API](../../frontend/src/api/candidates.ts) 追踪待挑选图片、范围筛选、已选对比和列表位置。收集、比较、评估、确认转入分别见 `CandidateCapture`、`CandidateCompare`、`CandidateAssessmentDialog` 和 `CandidateBrief`、`QuickDraft`。产品监控、上新监控返回的候选链接都进入[逐款详情](../../frontend/src/components/launch/CandidateQuickPick.vue)，评估在同页读写。重复 ASIN 的收集入口使用 `SelectionService.collect`，原创建接口仍按原约定返回冲突。
- 候选池单款页采用 [CandidateQuickPick](../../frontend/src/components/launch/CandidateQuickPick.vue) 和 [CandidateAssessmentDialog](../../frontend/src/components/launch/CandidateAssessmentDialog.vue) 的内联模式，共用一个编辑区和采集状态，有改动时顶部显示保存。切款、返回、暂不做及转入开发前调用 `persist`，从 `current` 读取最新版本。普通保存通过 `saved` 原位更新，状态变化再通过 `changed` 重查队列。开发项目的来源候选仍使用只读弹窗。
- [市场录入规则](../../frontend/src/components/launch/candidateMarket.ts)使用候选文档原字段，`manualMetrics` 标记手填项。候选助手通过 [candidateAnalysis](../../frontend/src/components/launch/candidateAnalysis.ts) 接收手填项目名。采集结果独立，只有明确采纳才替换已有评估值。近月购买及其来源、期间按相同优先级交给 [CandidateIntake](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/CandidateIntake.java)，不要混用采集与手填来源。
- 单款详情通过头部按钮或方向键切款。左侧[选品资料](../../frontend/src/components/launch/CandidateBrief.vue)展示市场参考，逐项核对采纳销量时同步其来源。右侧[需求指标](../../frontend/src/components/launch/CandidateDemand.vue)读取独立鸥鹭数据，切换销售区间和关键词不修改评估。不要拿购买下限或成本试算填销量。布局见 [candidateDesk.css](../../frontend/src/styles/candidateDesk.css)。
- 候选页和开发来源只读弹窗均无附件管理、操作记录和历史版本入口。收集图片、原图预览和 AI 选图仍使用候选图片接口与 `photoIds`，保留服务端版本记录用于来源核验。
- 所有候选状态统一由 [CandidateBrief](../../frontend/src/components/launch/CandidateBrief.vue) 展示选品资料。打开详情不自动写入。选品依据、改款想法、风险核查均能直接编辑，已关联开发的来源只读。
- 来源排查从 [CandidateNote](../../frontend/src/components/launch/CandidateNote.vue)、[candidateOrigins](../../frontend/src/components/launch/candidateOrigins.ts) 到 [CodexTaskController.candidateOrigins](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/CodexTaskController.java)。接口 `GET /api/v1/development/codex/candidate-origins/{id}` 要求 `selection.read`，只返回版本和字段来源状态。按已勾选并应用的任务、同一操作人的下一次保存版本、当前值核对。新采纳的字段带任务标记，旧记录缺标记时要求勾选值与保存值一致。未保存的编辑只在当前编辑区标注，切款、版本变化或查询失败时不沿用旧标记。
- 候选转开发后从[项目顶部](../../frontend/src/views/DevelopmentWorkbenchView.vue)的“更多资料”只读查阅来源候选，保留选品读取权限限制。转入时的快照仍在“选品分析”内。[项目总览](../../frontend/src/components/development/ProjectOverview.vue)单款聚焦当前任务，多款另可展开进度对照。总览与[选品分析](../../frontend/src/components/development/DevelopmentStudio.vue)优先读取最近一次保存的 `analysis.improvement`。大图从 [candidateReference](../../frontend/src/components/development/candidateReference.ts) 解析来源，交给 [CandidatePicture](../../frontend/src/components/launch/CandidatePicture.vue) 的 `large` 模式读取授权原图。附件预览和外部图片的缩略图请求需分别核实。
- 后端从 [CandidateWorkbench](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateWorkbench.java)、[CandidateDesk](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/selection/CandidateDesk.java) 跟踪候选状态。按真实项目关联、暂存标记、其他候选的优先顺序分为已转开发、暂不做、待挑选。仅用作对比参考不改变所属范围。`CandidateDesk.follow` 仅处理暂不做和恢复，校验候选和跟进版本。旧审批、旧状态流转及按审批重建接口均返回 410。
- 单款、对比和[新建项目](../../frontend/src/components/development/ProjectCreate.vue)统一经 [QuickDraft](../../frontend/src/components/launch/QuickDraft.vue) 调用 `POST /api/v1/selection/workbench/{id}/draft`。需要选品读权限及新品开发读写权限。主候选行锁保护重复请求，已有项目直接返回。版本或暂存状态变动时拒绝过期确认，显式阻断风险需先处理。确认时从参考 ID 重建快照，发布 `CandidateDraftRequested`。候选审核已取消，无需授权审核权限。
- `VisualDevelopment.quickDraft` 和 `CandidateIntake` 写入项目。原图按候选图片引用保留，参考款可单独挑选。来源和快照见 [DevelopmentSource](../../frontend/src/components/development/DevelopmentSource.vue)。项目仍需确认选品分析与风险，才能确认设计并下发打样。删除项目解除关联，候选回到待挑选。
- 2026-12-23 追加。卡片和对比图经 `CandidatePicture` 的 `gallery` 参数进入 `AuthenticatedCatalogImage`，远端图按原 URL 走授权缓存的 original，普通小图仍用 thumbnail。候选附件预览不变。助手的连接、选资料、领取、核对由 [CandidateAssistant](../../frontend/src/components/launch/CandidateAssistant.vue) 管理。[candidateAnalysis](../../frontend/src/components/launch/candidateAnalysis.ts) 统一两处候选资料，兼容历史任务的匹配输入。[useCodexTask](../../frontend/src/composables/useCodexTask.ts) 与开发模块共用任务调用、版本校验与采纳逻辑。排查回传时确认配对的是同一 ERP、账号和开发机进程。
- 候选分析沿用手动配对的 [开发机连接器](../../scripts/codex/README.md)。`CodexTaskController` 只允许 `candidate:` 范围的分析任务，按当前账号授权、来源版本及明确选中的预览读取，建议字段不含审核、风险处置或项目创建。重新编辑后旧建议不能直接覆盖评估。

## ERP-164 新品开发、定样交接和产品资料（2026-12-23，本地）

- [选品分析](../../frontend/src/components/development/DevelopmentStudio.vue)和[项目总览](../../frontend/src/components/development/ProjectOverview.vue)共用建议标签。[来源判定](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/development/AnalysisOrigins.java)核对候选版本、采纳字段和项目任务，区分直接采纳、调整后采纳和保存后再改。人工核查依据由用户填写。
- 开发机通过[连接器](../../scripts/codex/README.md)领取和回传。设计任务在 [CodexTasks](../../frontend/src/components/development/CodexTasks.vue) 预览[受限图元](../../frontend/src/components/development/designSketch.ts)，勾选后由 [DesignWorkspace](../../frontend/src/components/development/DesignWorkspace.vue) 将 PNG 作为本款设计文件上传，人工保存草稿并另选尺寸图。上架资料由 [ListingEditor](../../frontend/src/components/development/ListingEditor.vue) 和 ProductLibrary 共同维护，广告建议 `adAdvice` 按款式和站点保存，独立于广告视频 `ad`，不参与定稿必填校验。

### 产品视图与项目列表（2026-12-23 同轮追加）

- [产品管理](../../frontend/src/views/ProductsView.vue) 的 `showLibrary`、`showChildren` 控制右栏切换。同一父体下保留资料和列表，隐藏的表格不覆盖[双栏滚动记录](../../frontend/src/composables/useProductSplit.ts)。[产品资料](../../frontend/src/components/development/ProductLibrary.vue) 仅在款式栏内定位，换 SKU 时重置资料筛选，未保存时由 `leave` 确认。
- [新品开发列表](../../frontend/src/views/DevelopmentWorkbenchView.vue) 使用 `state` 筛选项目状态，`stage` 单独筛选业务阶段。`removeFromList` 和详情共用删除提示与服务端 `DELETE` 命令。超时后用原请求号及版本核对结果，版本冲突刷新列表。删除的历史保留和候选解绑逻辑见 `VisualDevelopment.java`。权限与分页测试见[列表回归](../../frontend/src/views/DevelopmentWorkbenchView.test.ts)。

### 组合版页面定位（2026-12-23 同轮更新）

- 总览从 `ProjectOverview.vue`、`deskProgress.ts` 查找款式、已下发版本、当前轮次及交接回执。全款进度和待办在折叠区。总览和打样页共用 `WorkOrderReply.vue`。界面草稿由 `workOrderDrafts.ts` 在项目页内保存，工单按项目与工单 ID 区分，审样按项目、打样单、图纸版本区分，退出项目或刷新后不保留。
- 设计与验收主画面分别在 `DesignWorkspace.vue` 与 `SamplingCompare.vue`。核对清单与退回重打在 `SamplingReview.vue`。图纸标注、暗色画布和窄屏高度需同时检查 `SamplingDrawing.vue` 和 `frontend/src/styles/unifiedDevelopment.css`。首页生产任务和刚提交实拍由 `FactorySamplingBoard.vue` 承接。
- 交接时未勾选上架资料，可由同时具备产品资料读写及开发读写、验收权限的人员在产品资料的亚马逊上架页确认补带。`ProductLibraryController` 校验权限，`ProductLibrary.importListing` 校验交接、SKU、款式、版本及文件适用范围。仅填空站点，写为草稿，保留 ERP 识别图和原交接回执。对应回归在 `StyleHandoverTest` 和 `AssetVault.test.ts`。

- 新品入口为 `frontend/src/views/DevelopmentWorkbenchView.vue`。在 `components/development/ProjectCreate.vue` 从候选、商品链接或创意立项。候选关联及源快照由 `development/VisualDevelopment.java` 处理。主流程为项目总览、选品分析、设计图纸、打样跟进、上架素材、定样入库。排查下一步指向和各款状态时，从 `ProjectOverview.vue`、`deskProgress.ts` 和实际下发记录开始。项目记录收纳资料与文件、管理及原有记录入口。
- `DevelopmentStudio.vue` 负责选品依据、人工核查、站点与交接。确认开发方向后进入 `DesignWorkspace.vue`。共用图纸最新确认版供后续下发，`StyleDesigns.java` 分别保留每款已下发的版本。改图时不可将未选款的在制单、工单、验收或已交接资料一并切到新版本。打样和上架素材可并行，按款验收，再按实际样品核对定稿。
- 工厂用首页「新品待开发」。`DevelopmentWorklist.factory()` 按每款生效版本投影工厂在制单，生产台账继续使用 `pending()`。`FactorySampling.java` 处理按款下发、开始、图纸提问、确认答复和实拍回传。`SamplingDesk.vue` 与 `FactorySamplingBoard.vue` 复用 `SamplingTask.vue`。手机需能访问 ERP，登录后打开同一打样单。回传后移出工厂待办，由新品开发逐款验收。
- `StyleTransfer.vue` 配合 `StyleHandoverController.java` 按款核验确认图纸和合格样品，尺寸图和实拍必带。事务中经产品、样品和目录图片网关建档。V119 保存逐款凭据。样品管理「定样样品」在 `PendingSamples.vue` 查看已入库样品、补填库位或批量登记。当前库位与样品状态从 `SampleHandoverGateway.java` 读取，排查回执和产品资料时区分当前库位与原交接快照。已有 SKU 的识别图不随关联被覆盖。
- 产品管理保留父体和子体双栏。右栏「产品资料」对应 `ProductLibrary.vue` 和 `development/ProductLibrary.java`，V121 记录资料索引、上传来源和操作历史。开发资料按原文件标识引用，后续新增文件存入独立对象目录。旧 SKU 说明书仍走 `SkuDocumentsPanel.vue`。ERP 识别图与各站点上架主图分开。开发及产品共用 `ListingEditor.vue`，交接后在产品资料按 SKU 和站点维护。
- 手动 Codex 流程见[开发机操作说明](../../scripts/codex/README.md)。V120 记录配对和草稿任务，`iam/CodexDelegation.java` 关联当前账号会话，`CodexBridgeSecurity.java` 仅处理桥接 POST，`CodexTaskController.java` 核对来源、权限、版本和回传字段。未配对的桥接请求返回 401。切勿记录会话、私钥或配对信息。ERP 不启动 Codex，不自动生成或发布商品。


## ERP-163 产品管理双栏（2026-12-22，本地）

- 2026-12-23 追加。父体定位的可见性由 [useProductSplit](../../frontend/src/composables/useProductSplit.ts) 观察当前行。子体待补从 `ProductsView.missingFields` 经 `ProductEditDialog` 到 `ProductForm` 的辅料页签和首个选择按钮。父体详情切换高度与子体、资料的选中态见 `productManagement.css`。

- `frontend/src/views/ProductsView.vue` 保留父体分页、筛选、列偏好和同页选择。排查显示或导出数量差异时，先核对服务端返回的 `matchingVariantIds` 和完整的 `product.variants`。前者限定可选范围，后者用于同组对照和原父体库存合计。品名和更新时间沿用服务端排序，规格只排列当前父体的可见行。
- `frontend/src/composables/useProductSplit.ts` 管理当前父体、两栏位置以及按父体和显示范围区分的子体滚动记录。会话状态在产品页读写。左栏为 `.product-parent-list`，右栏为 `.sku-table-panel .table-viewport`。样式在 `frontend/src/styles/productManagement.css`。关联客户计数仅在列可见且有权限时按当前父体读取原有关联接口，切换时忽略过期结果。
- `frontend/src/components/ProductSiblingNav.vue` 按可见顺序导航，详情和编辑分别由 `SkuDetailDialog.vue` 与 `ProductEditDialog.vue` 接入。编辑切换经 `ProductForm.vue` 的未保存保护，单子体仍走原更新接口。说明书管理页签不展示切换控件，避免中断文件操作。见[本地核验记录](../08-project-management/STATUS_REPORT.md)及[界面约定](../ui/UI_STANDARD.md)。

## ERP-157–162 生产发布交还（2026-12-22，PJM）

- 本轮 PDF、客户 UI、报关选品/滚动/数字输入/历史核对和首页晨光双栏已通过受保护 PR #64 发布。线上应用 SHA 为 `1caa133aa5d6b6879f82f21c6118ff158ea7ab63`；两公网入口独立版本匹配，健康、备份、118 项迁移集合及三供应商运行时配置通过。SMS accepted，不代表送达。
- [发布证据](../../deliverables/pjm/ERP157_162_RELEASE_EVIDENCE_2026-12-22.md)记录完整功能 SHA、PR/CI/preflight/Production/独立报告、耗时与上传数据。前后端同批，无迁移/依赖/导入契约变更；最终文档 main SHA 不是线上应用 SHA，不重复部署归档。
- 下方本轮“本地”段落保留实现和排查路径，当前发布状态以上述证据为准。ERP-156 历史证据已保留，生产业务接受及实体打印扫码等边界见状态报告。

## ERP-162 首页双栏与提醒定位（2026-12-22，本地）

- [首页](../../frontend/src/views/DashboardView.vue)的 `reminders` 读取现有清单。今日截止按北京时间与接口业务日比较，待发超时沿用商品行的最晚发货时间判断。提醒数量只覆盖已加载记录，页签总数取接口汇总。没有新增轮询或请求。
- 定位顺序见[发货双栏](../../frontend/src/components/HomeShipmentBoard.vue)的 `locate`，按国内和国外父体分组后的实际显示顺序滚动。排查字段换行和附件布局看[首页商品行](../../frontend/src/components/HomeShipmentCard.vue)。原勾选、转入、导出和发货逻辑仍在首页，管理页与全局菜单不受此改动影响。

## ERP-161 客户商品页面（2026-12-22，本地）

- 12 月 22 日修正。选择或重选已有 HS 和品名时，[客户商品报关资料](../../frontend/src/components/CustomerCustomsFields.vue)的 `useOption` 主动查询历史，并等待当前 HS 字段就绪再打开核对弹窗。历史接口的可选参数 `nameZh` 在分页前精确匹配去除首尾空白的品名。手输 HS 和“查看同 HS 历史资料”不传品名。若未弹出，先检查当前商品以外是否有未删除的同编码同品名记录，再查字段查询和历史请求的状态。
- 同轮追加后，父体默认展开，`collapsedGroups` 仅记住手动收起项。报关页按当前变体复用[商品图片](../../frontend/src/components/CustomerProductImage.vue)。新增时取所选 SKU，编辑时取分组明细，图片与报关草稿同步切换。
- [HS 选择器](../../frontend/src/components/CustomsOptionPicker.vue)打开后调用 `GET /api/v1/customers/products/customs-options`，由 [CustomerService](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/CustomerService.java) 从未删除的客户商品中提取有效编码和品名，按配对去重，前端在本次返回结果内搜索和分页。若手工输入正常但列表不可用，先核对本地后端是否已更新和 `customers.read` 权限，再排查来源记录是否同时有完整编码与品名。
- 客户管理 → 客户商品入口见[客户管理视图](../../frontend/src/views/CustomerManagementView.vue)及[页面样式](../../frontend/src/styles/customerProducts.css)。翻页按 `appliedProducts` 已提交条件取数。同客户编辑保存后，`load(true)` 保留当前页、勾选、展开和滚动位置。切换客户通过 `resetProductFilters` 清除旧上下文。新增仍预选系统默认客户，归属与当前客户不同时可显式切换。
- [父子体表格](../../frontend/src/components/CustomerProductGroupTable.vue)负责父体摘要、分组展开、标签和报关资料入口。[选品弹窗](../../frontend/src/components/CustomerSkuPicker.vue)的批量模式支持跨页选择和本页全选。批量新增移除行及分批保存时由 `removeBatchRow` 同步修正报关资料对应行。定位回归可查[列表与批量录入用例](../../frontend/e2e/customer-products.smoke.ts)及[报关历史用例](../../frontend/e2e/customs-history.smoke.ts)。

## ERP-160 报关单据编辑（2026-12-21，本地）

- [CustomsDocumentEditor](../../frontend/src/components/CustomsDocumentEditor.vue) 由单一正文视口承载单据与明细，五个单证页签和底部操作留在视口外。detailsOnly 只控制报关单资料显隐。SKU 选品确认后由 addSelected 调用 showSelectedItems，待完整单据渲染后将正文滚到商品明细，追加时定位到本次新增的第一行。点击“返回单据资料”仍由 showDocument 定位到页首。手动新增仍由 keepItem 调用 focusNewItem 定位新增明细。已选明细与前一轮的选品弹窗是两个独立界面。
- 明细、手动新增与更多资料复用 [CustomsLineNumber](../../frontend/src/components/CustomsLineNumber.vue)，整数及单价输入限制仅作用前端。价格显示补零不写回业务值，未编辑的历史或复制数据保持原始字符串。第二、第三数量继续沿用原字段精度。联动及历史兼容见[组件测试](../../frontend/src/components/CustomsDocumentEditor.test.ts)，滚动及连续输入见[浏览器测试](../../frontend/e2e/customer-customs-picker.smoke.ts)。验证记录见[状态报告](../08-project-management/STATUS_REPORT.md)。

- [报关检查提示](../../frontend/src/components/CustomsDocumentChecks.vue) 按项号合并字段，区分单据资料和商品资料。手动检查使用 missingFields，服务端导出及核对错误由 [customsValidationIssues](../../frontend/src/ui/customsDocumentFields.ts) 识别 CustomsDocuments.complete 的文案前缀和分隔符，其他错误保留原文。编辑器可跳转至对应商品，修改草稿后重新按当前内容检查。[列表导出](../../frontend/src/views/CustomsDocumentsView.vue) 先展示项号，有读取权限时按需加载出错单据的详情，单据 ID 和版本一致才显示 SKU。

## ERP-158 / ERP-159 客户资料与报关选品（2026-12-21，本地）

- [客户管理](../../frontend/src/views/CustomerManagementView.vue) 的客户信息分支通过 customerSection 切换基本资料、收货地址、发票抬头及出口资料。各分区保留草稿，客户表单先检查原生字段的有效性并切到首个错误字段，再用 validateEntries 打开不完整的抬头或地址。报关跳入的 section=export 直接定位出口区。[单项编辑](../../frontend/src/components/CustomerEntryEditor.vue) 仍只合并本地草稿。[客户卡片](../../frontend/src/components/CustomerInfoCard.vue) 复用原地址、权限、名片及更多菜单。客户商品独立表单路径保持。
- [报关 SKU 选择](../../frontend/src/components/CustomsDocumentEditor.vue) 通过 customsApi.customerList 读取发货人关联商品。[ProductCustomsService](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductCustomsService.java) 仅在指定客户时先按父体名称、父体 ID、客户 SKU、变体 ID 排序，再筛选分页。前端在每页按 productId 分组，仍按变体计数与选择。单一滚动区、分区定位和勾选检查见[浏览器用例](../../frontend/e2e/customer-customs-picker.smoke.ts)。本地包及剩余门禁见[状态报告](../08-project-management/STATUS_REPORT.md)。

## ERP-157 PDF 工具与条码复核（2026-12-21，本地）

- [PdfToolsView](../../frontend/src/views/PdfToolsView.vue) 初始化图片和 FBA 边距为 0 毫米，FBA 默认保留完整页面。手选自动去白边才调用 [labelContentBounds](../../frontend/src/utils/labelContentBounds.ts)。探测仅用于估算裁剪区域，检测留白在源页面坐标内，不代表成品的实际留白。拆分缩略图和 PDF.js 显示画布不参与文件输出。
- [pdfTools](../../frontend/src/utils/pdfTools.ts) 拆分复制原页，FBA 按可见区域、旋转和非零原点等比嵌入源页，空白页保留页序。四种导出给阅读器写入按实际尺寸打印的偏好。检查表单时先判断 XFA，避免库读取时丢弃其内容。打印机驱动仍可能缩放或裁切。
- [pdfImageInput](../../frontend/src/utils/pdfImageInput.ts) 在输入时记录原始宽高比，普通 JPEG 使用原字节，需旋转或镜像的 JPEG 以全分辨率 PNG 校正。现有 PNG 嵌入器只保留 8 位通道，遇到 16 位 PNG 明确报错。编辑器的新增图片与矩形按原图层顺序独立嵌入，复制和缩放保持图像比例，文字和高亮仍为独立透明图层。排查时用 [PDF 浏览器测试](../../frontend/e2e/pdf-closeout.smoke.ts) 核对样本像素、旋转和勾选位置。导出条码仍须按实际打印机、纸张和扫码设备试印确认。

## ERP-156 发布交还（2026-12-18，PJM）

- ERP-156 已通过受保护PR #62及实际Production部署，线上应用为 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`，两公网入口独立HTTP200版本匹配。备份、健康、118项迁移集合及供应商配置文件/进程匹配检查通过；短信accepted，不代表送达。
- 详细运行链接、时间、传输和验收边界见[发布证据](../../deliverables/pjm/ERP156_RELEASE_EVIDENCE_2026-12-18.md)及[状态报告](../08-project-management/STATUS_REPORT.md)。本轮仅前端/文档，无迁移或生产配置变化；不得为纯文档归档SHA重新部署。
- 以下ERP-156及此前“本地”段落描述实现与历史交接，当前发布状态以上述证据为准。未额外写入真实业务单据或测试外部图片存储。

## ERP-156 发货备注和图片装量（2026-12-17，本地）

- 客户订单选品可能把特殊需求带入行备注，安排发货后原备注和客户商品快照分别保留。首页、管理列表和图片使用 [separateRequirements](../../frontend/src/ui/shipmentRemark.ts) 比较两段原文，仅忽略首尾空白和换行符差异。富文本样式仍对应原备注的字符位置。详情、历史、编辑和转单保留原字段。
- [shipmentImageNotes](../../frontend/src/ui/shipmentImageNotes.ts) 在附加日期前识别独立装量短句。[ShipmentImageExport](../../frontend/src/components/ShipmentImageExport.vue) 按发货记录核对数值或单位差异，同一 SKU 的不同单据各自选择。只对本次图片生效，关闭、离页或重新加载时丢弃选择和失效结果。[shipmentExport](../../frontend/src/ui/shipmentExport.ts) 在国外图片的箱数下方绘制已保存的装量和发货单位，不按数量除以箱数推算。排查时先核对原备注、特殊需求、装量和单位，再核对导出选择与日期。

## ERP-155 管理页图片导出（2026-12-16，本地）

- [DashboardMaintenanceView](../../frontend/src/views/DashboardMaintenanceView.vue) 按已应用状态和当前分区读取本页勾选行，沿用列表顺序。待处理、今日待发、往日未发、已发货可导出。已归档和已转入记录不开放勾选。管理页切换分区、重新加载或离开时，关闭旧预览并丢弃迟到结果。外箱标 PDF 的 50 条限制独立于图片。
- 管理页与首页今日发货共用 [ShipmentImageExport](../../frontend/src/components/ShipmentImageExport.vue) 的预览、文件名、缺图提示和临时链接回收，以及 [shipmentExport](../../frontend/src/ui/shipmentExport.ts) 的 PNG 绘制。待发取 plannedShipDate，今日管理取 shipDate，首页继续以 businessDate 标题导出。多日清单在备注区逐条加注计划日期，保留原备注和特殊需求。每次导出复用父体请求，每个变体只解码一次，最多同时处理 4 张原图。导出只读，无新增接口、权限或迁移。

## ERP-155 发货数量校验（2026-12-16，本地）

- [shipmentAmounts](../../frontend/src/ui/shipmentAmounts.ts) 统一处理表单步长、上下限、保存前提示和原记录检查。新建用客户商品计价单位，编辑保留原绑定时用发货单位快照，客户订单安排用订单行单位。订单原单保留计价精度，以千分位计算可安排余量。不足 1 个单位的余量显示原值，禁用该行并提示核对原单。所有单位的发货数量、箱数、已填的每箱装量统一为正整数。分箱只有在能整除时才推算每箱装量。
- [ShipmentQuantity](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/ShipmentQuantity.java) 按数值校验正整数，不区分计量单位。数据库返回的 1.000 视为整数，1.25 会被拒绝。箱数在发货及订单安排请求反序列化时即拒绝小数，避免自动截断。排查时同时看 DashboardService、ShipmentDispatchService 和 OrderFulfillmentService。历史异常记录先在完整编辑中更正，不自动改写。订单原单计价和采购运单不共用本规则。

## ERP-155 国外待发按箱转入今日（2026-12-16，本地）

- 首页和发货管理的单条、批量操作共用 [ShipmentTransferBoxes](../../frontend/src/components/ShipmentTransferBoxes.vue) 和 [shipmentTransfer](../../frontend/src/ui/shipmentTransfer.ts)。同一条记录、同一版本遇到未确认结果时保留原参数和请求键。国内沿用整单流程。客户商品选择器由订单、国内外发货和开票复用，检查挂到 body 的弹窗时同时验证分页下拉。
- [DashboardService.transfer](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardService.java) 对国外记录加锁并核对版本、箱数与装量。部分转单在一个事务中扣减待发、保留原单并创建本次转出快照及今日记录，沿用既有一对一关联。整单转出时按剩余实数处理尾箱。实际发货不再扣待发。退回部分批次时只重开自己的快照，单列一条待发，避免覆盖后续操作。排查时用原单的 `DASHBOARD_PENDING_SHIPMENT_SPLIT`、转入和接收事件核对本次数量及余量。
- 同轮追加国外排序及卡片。[DashboardRepository](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/DashboardRepository.java) 的 `FAMILY_ORDER` 用筛选结果中父体最近一次创建时间倒序排列父体，组内以变体的最小 SKU 编码快照、变体 ID 和记录创建时间倒序、记录 ID 保持稳定。首页国内记录仍按原创建时间和 ID 排序，管理页仅在显式 FBA 分区使用新规则，先排序再按明细分页。同组可能在相邻两页间续排。
- [HomeShipmentBoard](../../frontend/src/components/HomeShipmentBoard.vue) 以父体为单位复用商品详情请求。[foreignShipmentFamilies](../../frontend/src/utils/homeShipmentGroups.ts) 按 productId 和 variantId 聚拢记录，单条缺失父体键时独立展示。展示和选中导出共用分组顺序，单据仍按自己的 ID 处理。不要用商品名、客户商品编号或发货批次替代父体键。
- 原有四项物流字段退出发货界面和导出，保留数据库与接口兼容。国外搜索仅在物流信息中匹配店铺和标签编码。无新增迁移。验证范围及待办见[状态报告](../08-project-management/STATUS_REPORT.md)的 ERP-155 记录。

## ERP-150～154 正式交接（2026-12-16）

用户已授权将本轮五项改动交给 PJM 发布。验证和未覆盖项见[状态报告](../08-project-management/STATUS_REPORT.md)的 ERP-150～154 统一验证记录。交接时共 81 个未提交路径，基线 `4df3755e1169e25301cae887312d195a048216cc`。生产相对基线新增 [V117](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V117__shipment_remark_format.sql) 与 [V118](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V118__monitoring_read_indexes.sql)。PJM 接管后独立复核、提交、合并并核验部署。下方本地记录保留各阶段证据。

## ERP-154 上新监控与产品监控性能排查（2026-12-16，本地未提交）

[上新监控](../../frontend/src/views/WatchStoresView.vue)首屏分别取店铺和北京时间当天汇总。计数异常先核对 [WatchWorkbench](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchWorkbench.java) 的上海时区边界及 [WatchRepository](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/watch/WatchRepository.java) 的首次发现时间、人工覆盖和移除条件。[店铺详情](../../frontend/src/components/WatchStoreDetail.vue) 打开后才加载单店记录。单店历史仍在客户端分页，排查超大店铺时需区分列表耗时与详情下载和解析耗时。

[共用采集状态](../../frontend/src/composables/useCollectionStatus.ts) 使用当前页、勾选店铺及在途目标，按 50 个 ID 分批读。无目标时不请求状态列表。[采集服务](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/collection/CollectionService.java) 对指定范围返回活动任务和与客户端已知任务 ID、状态不同的结果。空增量保留旧值。首轮建立基准，后续成功或部分完成才触发业务刷新。旧调用无 ids、known 时仍走完整查询。仅按创建时间过滤会漏掉原任务完成。

[产品列表](../../frontend/src/views/ProductMonitoringView.vue) 区分已提交条件和输入草稿。[MonitoringService](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/monitoring/MonitoringService.java) 对常用筛选先查数量和当页 ID，再取完整行。标题、标签、监控人仍按候选字段在 Java 精确过滤。详情可关闭默认历史，前端单独取所需页。数据库索引见 [V118](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V118__monitoring_read_indexes.sql)。

## ERP-153 采购运单图片（2026-12-16，本地未提交）

[管理运单](../../frontend/src/components/PurchaseShipmentsDialog.vue)和旧物流弹窗经 [useWaybillUpload](../../frontend/src/ui/useWaybillUpload.ts) 上报进度。仅当前草稿保留本地对象 URL，替换、移除、卸载和会话变更时释放。已保存图片从采购列表、详情中的管理运单、收货及首页通过 PurchaseItemImage 的 waybill 参数打开 [WaybillViewer](../../frontend/src/components/WaybillViewer.vue)。检查加载失败时先看鉴权的 original 请求，预览不放大缓存缩略图。其他用途保持原渐进预览。

后端 [CatalogImageService](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/catalogmedia/CatalogImageService.java) 对 PURCHASE_WAYBILL 走 storeWaybill，JPEG 方向归一后按原分辨率重新编码，PNG 和 WebP 按原 PNG 规则存储。回执 mediaType 与 thumbnailMediaType 可能不同。新运单资产和变体引用同一个 320px 上限的 PNG 缩略文件，清理按键去重，历史独立变体与回填逻辑保留。将历史资料带入运单先核对归属，再用独立键复制规范化文件，避免再次压缩或将规范化后的存储大小误作新上传大小。

## ERP-152 发货管理提效与列表样式（2026-12-16，本地未提交）

[发货管理页](../../frontend/src/views/DashboardMaintenanceView.vue) 负责分区、选择、导航保护和刷新。单行与[批量确认](../../frontend/src/components/ShipmentBatchDialog.vue) 共用 executeShipment，使用记录 ID 和版本区分请求，网络结果未知时复用原键及转单内容。每行独立提交，关闭批量结果后重新读取清单。[快速编辑](../../frontend/src/components/ShipmentQuickEdit.vue) 沿用现有更新接口及更正原因，省略国外物流字段，由 DashboardService.retainContext 沿用原快照。转单返回值用于查看目标记录，[详情及历史](../../frontend/src/components/ShipmentRecordDialog.vue) 以返回的记录类型读取审计事件，前端在返回的事件中检索。

订单号查询通过 OrderFulfillment.matchingAllocationIds 获取关联分配 ID，DashboardRepository.filters 与其他关键字条件并列，来源订单、状态、日期和类型仍叠加约束。排查头身错位要从首页通过管理入口进入，检查表格计算样式为 table。采购弹窗有全局 shipment-list 和 shipment-remark 样式，发货管理使用独立类名。见[浏览器回归](../../frontend/e2e/shipment-management.smoke.ts)。

## ERP-151 国内和国外发货管理（2026-12-16，本地未提交）

[管理页](../../frontend/src/views/DashboardMaintenanceView.vue) 的两个入口共用分区逻辑。当前浏览器会话按入口记住上次选择的类型。草稿、已提交筛选与页码在当前页面按类型独立保存。订单来源固定国内，今日发货按订单新增跳转待发货的订单安排。时间范围按北京时间计算，今日和往日均查询 ACTIVE，分别传 period=TODAY、OVERDUE。省略 period 保留旧调用行为。DashboardRepository.workload 按来源订单范围统计，不受页码、关键词和日期筛选影响。

新建或更换客户商品时由 CustomerProductLookup.shippingUnit 取计价单位，原绑定编辑和转单保留数量单位，订单安排继续取订单单位。历史不回填。LabelService.snapshots 锁定源记录后拒绝跨类型导出。批量/转单失败先查 [重试判定](../../frontend/src/ui/shipmentRetry.ts)，明确拒绝可更正，超时、限流、失联及服务器错误沿用原键和原内容。排查时结合发货版本和命令记录，刷新后先核对结果，避免重复录入。

## ERP-150 发货备注与管理页（2026-12-15，本地未提交）

首页数量列定位看 `HomeShipmentCard.vue` 国内样式。两张管理表由 `DashboardMaintenanceView.vue` 和 [局部样式](../../frontend/src/styles/shipmentMaintenance.css) 控制，订单来源、上传、转单和发货仍走原接口。格式录入看 [ShipmentRemarkEditor.vue](../../frontend/src/components/ShipmentRemarkEditor.vue)，显示看 [ShipmentRemark.vue](../../frontend/src/components/ShipmentRemark.vue)，二者共用 [shipmentRemark.ts](../../frontend/src/ui/shipmentRemark.ts)。

`remark` 保持原文，`remarkFormat` 为可选样式串，与 UTF-16 下标对应。0 常规、1 加粗、2 标红、3 加粗标红，禁止将备注解释为 HTML。DashboardService 校验后同步裁去首尾空白对应样式，DashboardRepository.shipmentContext 写入 [V117](../../deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/resources/db/migration/V117__shipment_remark_format.sql) 新增的两列。旧请求省略格式且原文相同则保留，显式空串清除。排查时核对普通编辑、国外批量、转单前后原文、样式长度与快照。统计和图片导出保持纯文本。备份、运行包与验证范围见[状态报告](../08-project-management/STATUS_REPORT.md)。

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

## ERP-141～149 统一验证与发布接管（2026-12-15）

本轮累计改动已经到用户授权的正式发布交接节点，覆盖下方各节“完整门禁待交接/发布待授权”的历史阶段。完整前端993项、后端538通过/1外部探针条件跳过、生产构建浏览器20项及模块/发货18组检查通过。分支 `fix/ERP-141-development-ui`、HEAD `d0c4ca3d873996d517ad1fe985acbe1476085356`；75项未提交，正式交接后PJM独占接管提交/合并/部署，Codex不跟踪生产。精确命令、70项应用指纹、文件清单、验证边界见[正式交接](../../deliverables/pjm/ERP141_149_RELEASE_HANDOFF_2026-12-15.md)和[状态报告](../08-project-management/STATUS_REPORT.md)。

新增排查入口：`development/DevelopmentExports.java` 的后台生成在失败时先回滚生成事务，再独立条件落FAILED；检查项目仍存在，避免缺文件或已删项目的任务永久QUEUED、阻塞后续导出。`DevelopmentExportsTest`以真实事务代理/调度入口覆盖失败持久化、后续成功及删除项目；`VisualDevelopmentTest`使用独立H2测试库，不与其他上下文共享后台队列。若导出停滞，依次查EXPORT状态、HANDOVER文件可用性、项目删除状态和后台日志。

本地最终包 `.local/releases/backend/erp141149-verified-20261215/backend.jar` 已在原tmux/mysql配置下运行，健康UP、5173首页200；与前一本地包116份迁移资源一致。**相对生产基线仍有V116**，PJM发布需按既有备份与迁移流程处理；历史外箱标名称/附件保持。没有生产上线或业务验收结论。

## ERP-148 / ERP-149 首页运单与国外导出入口（2026-12-15，本地未提交）

首页图片运单由 `DashboardPurchaseReceipts.vue` 调用 `PurchaseItemImage.vue` 的可选label入口，沿用ImagePreviewDialog和AuthenticatedCatalogImage原图/鉴权/重试，不走物流轨迹接口。`purchaseWaybills` 支持旧图片运单无单号的回退，已有真实运单优先。

`HomeShipmentBoard.vue` 两栏标题各自全选，`DashboardView.vue` 全选/个选均按shipmentType互斥，切换类别清除另一类；底部显示选中类别，导出/外箱标/一键发货复用同一选择。`shipmentExport.ts` 国内渲染保持，国外独立黄底字段表格、每组最多5商品；创建服务拒绝混选，禁止只靠UI判断。无文件折叠或备注截断，过大画布提示分批。国外每箱装量文案加全角括号。

单商品竖图预览追加修正：`DashboardView.vue` / `styles/main.css` 的 `.shipment-export-preview` 限定视口宽高，操作区独立占位，图片区用剩余空间contain；预览不再按宽度撑高，原PNG生成和下载不变。定位预览尺寸问题应检查该容器，不能缩小生成画布来规避。

34项相关检查、类型/lint、合成浏览器及国内/国外实际PNG通过；追加预览在1440×960检查国外1/11件、国内1件，390×844检查国外1件，按钮/图片无溢出、原图尺寸保持，单文件lint通过。精确命令见[状态报告](../08-project-management/STATUS_REPORT.md)。Vite本地生效，无后端/迁移/重启；同轮累计71项未提交、Codex独占，完整门禁待正式交接，未发布生产。

## ERP-146 / ERP-147 新文件名与PDF矩形导出（2026-12-15，本地未提交）

新外箱标单份文件名由 `cartonlabel/LabelFileName.java` 生成 `MMdd-数量单位-产品名称-外箱标.pdf`，并写入现有 `LabelTypes.Snapshot.fileName`；`LabelService` 附件/下载取冻结名称，旧JSON无此字段走legacyCarton，旧附件/快照/PDF不修改。新多商品包去掉100x100，旧包名称保持。排查历史名称先检查快照fileName是否存在，不可用新规则重算旧记录；无需迁移。

PDF编辑 `PdfToolsView.renderLayers` 按原图层顺序输出相邻栅格组和矢量矩形，`utils/pdfTools.overlayPdf` 处理旋转裁剪坐标。实心矩形只填充、空心按选色描边，避免透明PNG边缘灰黑线；不得把矩形全部置顶而改变文字/图片遮挡关系。白底导出对比及四种旋转/非零裁剪框/图层颜色局部检查通过。

14项后端、38项前端定向检查（含修正断言后的13项复验）、类型/lint通过；完整门禁与累计回归仍待正式交接，精确命令/限制见[状态报告](../08-project-management/STATUS_REPORT.md)。当前本地运行包 `.local/releases/backend/erp146147-label-pdf-20261215/backend.jar`，原ERP-145包和配置保留；103份迁移字节不变、mysql隔离配置不变、8080健康UP、5173源码已生效。沿用Codex独占当前分支，累计65项未提交，未发布生产。

## ERP-145 首页客户与国外卡片修订（2026-12-14，本地未提交）

2026-12-15留白与备注修订：`HomeShipmentBoard.vue` 两栏空白为浅灰、看板最小高度覆盖可用列表区；`HomeShipmentCard.vue` 国内末行保留底边，宽屏商品资料/备注/数量并排，1100px及以下备注回到下方且不截断。两页签共用布局，保留吸顶与原操作。桌面位置/背景/单条和空栏、1024/390长备注局部检查及两组件lint通过；精确证据见状态报告，完整门禁仍待正式交接。

2026-12-15国内行对齐补充：两页签继续共用 `HomeShipmentCard.vue`，国内日期区统一最小32px，修正今日无转入按钮时日期区仅16px、图片/附件位置随之上移的问题。相同内容含有/无说明书的桌面几何对齐、窄屏无溢出和选择/取消检查通过；精确命令见状态报告。当前累计71项未提交、同一独占写槽，完整门禁仍待正式交接。

2026-12-15用户补充覆盖下文旧布局：`HomeShipmentCard.vue` 国外每箱装量移到箱数右侧，商品标/外箱标/有文件的说明书各占一行，长文件名自然换行；仅国外首页局部覆盖，国内及管理页不变。单文件lint与合成桌面/窄屏局部检查通过，命令及待统一验证见状态报告。

同轮吸顶补充：`HomeShipmentBoard.vue` 国内/国外标题在外层TableViewport顶部吸顶；栏容器使用overflow:clip而非hidden，桌面等高拉伸保证短栏/空栏标题不提前离开。窄屏各栏标题仅在所属区间吸顶。局部桌面/窄屏滚动与单文件lint通过，精确命令和证据见状态报告最新节；仍57项未提交、完整门禁待正式交接。

`HomeShipmentCard.vue` 国内品名下恢复客户/客户编码、仍逐行不分组，国外不展示默认客户资料，首页均隐藏SKU显示字段；该规则覆盖下方旧“隐藏国内客户”。数量/箱数22px分区，国外按头部商品/数量、标签/装量、备注、完整物流、日期与文件排列，50/50及每行两卡保持。选择、车辆转入、一键发货和文件预览沿用原事件/API。

`ShipmentManuals.vue` 新增状态事件，`ShipmentDocuments.vue` 仅compact首页在当前SKU确有MANUAL文件时显示说明书，空/加载隐藏、错误独立提示；原管理页默认占位不变。排查顺序：商品/绑定SKU→MANUAL接口与状态事件→compact可见性→预览鉴权。SKU更换清除旧状态并忽略旧响应，窄国外卡说明书跨文件区整行。

28项定向检查（含4项修正测试容器后的说明书复验）、类型/5文件lint及桌面/窄屏合成检查通过，本地5173生效，无后端/迁移/重启。累计57项未提交，Codex继续独占写槽；精确命令和待统一门禁见[状态报告](../08-project-management/STATUS_REPORT.md)，未发布生产。

## ERP-145 首页底部操作栏（2026-12-14，本地未提交）

`DashboardView.vue` 底部改为左侧全选/已选数量/管理入口、右侧两个次级导出和主“一键发货”，均32px图标文字按钮；原选择/权限/确认/导出处理不变。仅今日/待发货首页启用 `.shipment-home-page` 弹性布局，头尾按实际高度占位，中间原 TableViewport 滚动且局部取消其估算max-height，保证窄屏多行操作仍在视口；共享TableViewport、新品和采购布局不改。700px以下导出两列、主发货跨整行。

3项现有定向检查及单文件lint、1440/390合成布局/确认取消检查通过，5173生效。55项未提交、Codex独占写槽，完整门禁和待验项见[状态报告](../08-project-management/STATUS_REPORT.md)；无后端/迁移/发布。

## ERP-145 首页顶部工具栏（2026-12-14，本地未提交）

`DashboardView.vue` 将原独立说明/刷新栏与页签合并为 `.dashboard-worklist-header`：四个分段页签使用首页专属 `.dashboard-toolbar-tabs`，避免影响公共页签样式；保留原ID、计数、切换、采购忙碌及刷新处理。桌面左侧页签/右侧说明与刷新，1100px以下说明第二行、页签内部横向滚动且刷新保持可见。下方已恢复的车辆图标、一键发货和双栏布局不变。3项原功能测试及2文件lint、桌面/窄屏局部合成检查通过，5173已生效；55项未提交、Codex独占写槽、完整门禁待统一交接，见[状态报告](../08-project-management/STATUS_REPORT.md)。无后端/迁移/发布。

## ERP-145 首页发货操作恢复（2026-12-14，本地未提交）

用户最新要求覆盖下方“最终确认仅管理页”描述：`HomeShipmentCard.vue` 的“今日发货”已恢复原车辆图标，`DashboardView.vue` 底部恢复勾选后的“一键发货”。首页可确认国内/国外已发货记录，沿用原 dispatch API、管理权限、版本、逐条幂等键及部分成功后仅重试剩余项；AccessDialog 展示选中记录，取消无写入，提交锁和刷新失败后的成功反馈保持。原管理页仍可维护/确认。

仅2个前端应用文件和既有测试/文档变化，15项定向测试、类型/3文件lint和桌面合成浏览器检查通过，5173当前源码已生效，无后端/迁移/重启。分支/基线、55项未提交和Codex独占写槽不变；精确验证及待统一门禁见[状态报告](../08-project-management/STATUS_REPORT.md)，未生产发布。

## ERP-145 首页待发货补齐（2026-12-14，本地未提交）

同轮追加已恢复首页国内/国外待发货“今日发货”按钮：`HomeShipmentCard.vue` → `HomeShipmentBoard.vue` → `DashboardView.vue` 的转入事件接回原 API 与 AccessDialog 确认，权限、版本、幂等重试、成功本地移除及刷新失败反馈保持。首页备注字段始终可见、空值“—”，特殊需求保留；最晚日期红色700字重，`ShipmentDocuments.vue` compact 文案为“商品标”。本节覆盖先前“首页维护动作全部回管理页”的表述：待发货转入可在首页操作，最终确认发货仍在管理页。

仅前端及测试/文档变化，5173当前源码生效，无后端/迁移/重启；3文件14项定向测试、类型、5文件lint和桌面合成浏览器检查通过。累计55项未提交，Codex继续独占当前写槽；完整门禁及待验项见[状态报告](../08-project-management/STATUS_REPORT.md)，未发布生产。

## ERP-145 紧凑修正入口（2026-12-14，本地未提交）

本节覆盖下方 ERP-145 初版分组、表单及本地运行包说明。`HomeShipmentBoard.vue` / `HomeShipmentCard.vue` 以“国内 / 国外”各50%展示，国内连续商品行、国外每行两张小卡；无客户/订单/批次分组，不显示客户编码、批次名称、目的站点和“自营FBA备货”。`ShipmentDocuments.vue` 的可选 compact 仅用于首页文件单行展示。长备注与日期保留，行高自然增长，常规合成内容实测国内113px、国外229px。

维护入口仍为 `DashboardMaintenanceView.vue`，新增国外发货通过 `FbaShipmentBatchEditor.vue` 一次录入多商品，不再要求批次名/目的站点。店铺/仓库/运输/货件/地址在单行编辑中维护；`DashboardTypes`、`DashboardRepository`、`DashboardService` 通过现有 `fba_line` JSON 的可选 details 保存逐行物流信息，无覆盖时读取旧批次资料。`ShipmentBatchService` 接受空名称/站点；历史关联和批次API仍保留作兼容，旧客户端省略 details 不清空已存值，转单与发货快照保留有效资料。排查顺序为类型/主体关联→逐行 details 或批次回退→转单/快照→平铺渲染；此次无迁移变化。

本地运行包为 `.local/releases/backend/erp145-compact-shipping-20261214/backend.jar`，8080健康UP、5173当前源码已生效，旧包/配置/迁移前备份和持久业务数据保留。19项后端、35项前端定向检查及补充2项历史检查、类型/lint、桌面合成预览通过；完整门禁和多视口继续留正式交接。分支/基线不变，Codex保持当前迭代独占写槽，累计55项未提交，无暂存/无关修改，未生产发布/业务验收。精确命令、运行包SHA及待验项见[状态报告](../08-project-management/STATUS_REPORT.md)。

## ERP-145 统一发货与首页双栏入口（2026-12-14，本地未提交）

沿用 ERP-141～144 当前迭代、分支和 Codex 独占写槽。国内/FBA共用 `DashboardController`、`DashboardService` 的今日/待发货生命周期；新增 `ShipmentBatchController` / `ShipmentBatchService` 位于 dashboard 同模块，创建/追加批次原子提交并复用 dashboard_command 幂等记录。`DashboardExceptionHandler` 覆盖新控制器。V116添加 `dashboard_fba_batch` 与发货行 `shipment_type/fba_batch_id/fba_line`，历史行默认 DOMESTIC；`ShipmentDispatchService` 保存独立 FBA快照，后续批次修改不改写流水。

前端 `DashboardMaintenanceView.vue` 仍为唯一发货维护入口，`FbaShipmentBatchEditor.vue` 复用 AccessDialog、既有主体/商品选择器及日期控件，提供新批次、批次编辑、追加商品。单行编辑保留批次/标签/装量；搜索含批次与标签。`DashboardView.vue` 接入 `HomeShipmentBoard.vue` / `HomeShipmentCard.vue`，国内/FBA等宽分栏；FBA按批次+日期分组，两卡一行，不截断批次。原10条首页限制移除；首页维护动作回到既有管理页，文件预览和导出保留。

本地运行包 `.local/releases/backend/erp145-shipment-batches-20261214/backend.jar`，MySQL已完成V116，原配置/数据/文件保留；迁移前备份及旧包在忽略目录 `.local/backups/erp145-before-v116-20261214/`。本地8080健康UP、Vite5173已生效；18项后端、34项前端定向检查及桌面合成预览通过。排查顺序：发货类型/批次关联→批次主体与客户商品归属→转单保留→流水冻结快照→首页分组。完整门禁与前轮待验项留正式交接，详见[状态报告](../08-project-management/STATUS_REPORT.md)。累计54项未提交，未发布/未业务验收。

## ERP-144 供应商信息卡片入口（2026-12-13，本地未提交）

同 ERP-141～143 迭代，Codex 继续独占写槽。`SuppliersView.vue` 用新增 `SupplierInfoCard.vue` 替代供应商宽表，TableViewport/固定分页及原搜索、选择/导出状态保留。卡片以事件复用父级详情、编辑、复制、启停及删除；继续使用 SupplierImage/SupplierContactValue/RowMoreActions，写与删除权限独立。原编辑、影响和删除关联保护组件未改，无新API或迁移。

Vite5173已生效，后端仍沿用ERP-142包；8项相关定向检查及桌面合成预览通过。完整门禁、供应商多尺寸/全流程和前轮待验项在正式迭代交接统一执行，详见[状态报告](../08-project-management/STATUS_REPORT.md)。累计32项未提交文件，无提交/发布授权。

## ERP-143 客户信息卡片入口（2026-12-13，本地未提交）

同轮编辑追加：抬头/地址在父客户表单显示摘要卡片，`CustomerEntryEditor.vue` 复用AccessDialog编辑独立本地草稿；确认后通过apply事件合入父表单，仍由客户保存一次提交。`validateEntries`负责原字段折叠后的必填/电话校验，子编辑器存在时阻止父保存与导航；地址默认补位和全部旧字段保持。无新后端接口，验证及待验详见状态报告顶部追加记录。

与ERP-141/142同一本地迭代及Codex独占写槽。`CustomerManagementView.vue` 的 `kind=info` 使用新增 `CustomerInfoCard.vue` 网格，默认收货地址由既有 `customerAddresses` 兼容读取；卡片通过事件复用原编辑、设默认、模板和名片预览，客户商品路由带customerId。`kind=products` 仍为原分组表格，API及权限不变。Vite5173已生效，无后端或数据库改动；定向检查/桌面合成预览及完整待验项见[状态报告](../08-project-management/STATUS_REPORT.md)，尚未提交/发布。

## ERP-142 候选简要评估与开发来源（2026-12-12，本地未提交）

同 ERP-141 迭代，Codex 继续独占写槽。`CandidateWorkbench.initialize` 对新工作台设置 `assessmentMode=SIMPLE`，`LaunchRules` 对候选简要模式仅要求机会/方向/风险初判并保留已知风险阻断；`LaunchWorkspace` 允许 NEW直接SUBMIT，简要候选免单独风险复核。旧详细候选、开发域完整规则和最终审核权限保持。前端简要保存显式切换旧可编辑评估模式，原详细字段不清空。

通过仍由 `CandidateApproved` 公开事件触发 `VisualDevelopment.approved`；从来源workspace复制开发方向/市场/规格/验收要求，保存完整快照及转入数量说明。`DevelopmentSource.vue` 在开发产品资料页展示只读来源并链接候选；重复创建跳过已有项目，删除后重建也携带工作台快照。审核结果不明时读回状态，不自动重放命令。排查链路：候选状态与版本→事件/事务→开发候选映射→来源快照；不要直接让模块引用另一模块内部类。

本地包已更新为 `.local/releases/backend/erp142-candidate-development-20261212/backend.jar`，无迁移，数据及上一运行包保留。20后端、37前端相关定向检查通过；完整门禁/多尺寸验收和异步导出日志复核留到正式交接。详见[状态报告](../08-project-management/STATUS_REPORT.md)，未提交/未发布。

## ERP-141 删除命令与本地运行更新（2026-12-12，同轮追加）

范围扩展经PJM确认：`VisualDevelopment.command`支持所有生命周期的项目逻辑删除，项目行锁覆盖已删除行以便原DELETE请求重试；指纹/操作者/修订检查及追加审计保留。解除候选关联，不删除产品、快照或文件；删除后项目接口不可访问。前端详情提供确认删除，新建首屏去掉目标，详情仍可维护。

本地运行包为 `.local/releases/backend/erp141-development-delete-20261212/backend.jar`；115项迁移资源与上一包一致，mysql数据与配置保留，8080健康UP、Vite5173使用当前源码。11项后端/18项前端定向检查通过；完整门禁留到正式交接。分支/所有权沿用下节，全部未提交；详见[状态报告](../08-project-management/STATUS_REPORT.md)。

## ERP-141 新品开发 UI 入口（2026-12-12，本地未提交）

PJM 已授予 Codex 独占写槽，分支 `fix/ERP-141-development-ui`，基线 `d0c4ca3d873996d517ad1fe985acbe1476085356`。工作台沿用 ERP-117 的视觉开发数据模型与 API，本轮仅调整 `DevelopmentWorkbenchView.vue`、开发编辑/上传组件和 `visualDevelopment.css`：筛选宽度、卡片与列表、当前阶段、设计图文双列、键盘页签和40px表单控件。旧五阶段规范不替代当前 DESIGN / SAMPLE / HANDOVER 模型。

本地5173 Vite读取当前源码，无后端/迁移/生产配置改动；详细验证和待统一验收项见[状态报告](../08-project-management/STATUS_REPORT.md)。全部未提交，正式发布仍待用户指令；不要据工作区干净历史记录自行接管写槽。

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

## ERP-138 外箱附件命名及删除入口（2026-12-09，本地未提交）


同轮追加：LabelService 从本模块导出历史提供旧export ID，ShipmentGeneratedDocuments 派生其附件ID，在发货锁和生成事务内替换旧自动附件；手动上传与不可变历史保持。客户订单号通过 `OrderFulfillment.customerOrderReference` 读取当前客户订单外部编号（兼容旧合同字段），不再回退系统编号。合同字段默认当前客户编号优先；历史错误系统号不再复用。本地最新运行包为 `.local/releases/backend/erp138-carton-replacement-20261209/backend.jar`，无迁移。

- 本轮写槽属于 Codex，分支 `fix/ERP-138-shipment-carton-labels`，正式发布仍等待用户交接指令。
- 文件名统一在 cartonlabel 内部 `LabelFileName` 生成，由 LabelService 传给 dashboard 公开服务 ShipmentGeneratedDocuments；导出 API 增加 `fileName`，前端单商品下载采用该值，历史快照确保重复下载名称稳定。多商品总 PDF 保留原批量命名。
- 删除路径：ShipmentFiles → `dashboardApi.deleteCartonLabel` → `DELETE /api/v1/shipment-documents/today-shipments/{shipmentId}/{documentId}`。事务中锁发货记录、核对完整归属且限定 CARTON_LABEL，追加 `SHIPMENT_DOCUMENT_DELETE` 审计；生成历史不删除，删除后原请求重试也不重建附件。底层私有对象保留，不做本轮外的存储清理。
- 本地实现、定向检查、服务及待统一验证记录见 [ERP-138 本地记录](../../deliverables/pjm/ERP138_LOCAL_2026-12-09.md)。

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

## ERP-132～137 统一验证及发布交接（2026-12-09）

本轮累计应用门禁已通过：后端516通过/1专用OSS跳过，前端928项通过；Safari地址/图库/外箱标真实组件验收、生成后文件更新和系统打印入口已验。正式交接后PJM独占写槽，负责提交、受保护合并、部署、双入口版本和最终短信回执；Codex不追踪线上发布。

分支`fix/ERP-132-133-files-monitor-images`，基线`85d13ba2422f36afaa8940e4050d2a90034a0147`，当前全部未提交，无无关修改。没有新迁移/生产配置变更，保留现有Apify预算和public来源。本地ERP137后端及Vite继续运行。详见[正式交接](../../deliverables/pjm/ERP132_137_RELEASE_HANDOFF_2026-12-09.md)。下方待统一验证文字为历史阶段记录，生产成功须由PJM另记。

## ERP-136/137 客户地址与标签关联（2026-12-09，本地未发布）

新增地址入口为CustomerOrderEditor → CustomerAddressDialog → `POST /api/v1/customers/{id}/addresses`，追加地址独立加锁，不覆盖整份客户。外箱标自动字段从LabelService.draft经OrderFulfillment发货快照读取，无订单时CustomerShippingAddressLookup取默认地址；地点简称在shortDestination处理。生成链路LabelService → LabelPdf.split → dashboard公开边界ShipmentGeneratedDocuments，整批历史与逐发货标签同时保存；前端shipmentDocuments事件只刷新对应附件。

当前本地运行包 `.local/releases/backend/erp137-address-carton-label-20261209/backend.jar`，8080 health UP、5173 HTTP200；旧包/启动脚本已保留，数据库与私有配置保持。

无迁移/新生产配置；旧历史不回填。PJM确认ERP-132–137同轮，Codex独占写槽；本地未提交未发布。测试和待统一验收项见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md#erp-136--erp-137-同轮追加2026-12-09)。

## ERP-134/135 同轮本地追加（2026-12-09，未发布）

PJM将首页同订单日期合并与监控多图并入ERP-132/133，沿用当前分支/独占写槽。首页分组在 `frontend/src/utils/homeShipmentGroups.ts` 与 `DashboardShipmentRow.vue`；监控图库贯通 `ApifyAdapter.productObservation`、`MonitoringService.validateFields`、`JsonExternalImageSource` 和 `MonitorImageGallery.vue`，不新增表。旧数据只有首图，副图待后续正常采集，不额外触发付费任务。

新本地包 `.local/releases/backend/erp135-monitor-gallery-20261209/backend.jar`；旧包/启动脚本保留，MySQL及采集隔离不变。定向检查与待办见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md#erp-134--erp-135-同轮追加2026-12-09)。全部未提交/未发布；完整门禁与UI验收留至交接。

## ERP-132/133 当前本地修改（2026-12-08，未发布）

分支 `fix/ERP-132-133-files-monitor-images`，全部未提交。发货文件绿色加粗在共享 `ShipmentDocuments.vue`；产品监控图片加载失败排查入口为 `catalogmedia/ExternalImageService.register`、`catalog_external_image` 的首次调度时间与 JDBC/DB 时区，而非默认重新运行 Apify。已修正应用时间写入及未启动镜像恢复，保留失败退避和活动租约。

本地最新运行包 `.local/releases/backend/erp133-monitor-images-20261208/backend.jar`，`jiugeng-mvp` 后端 health UP、Vite5173 HTTP200，旧包/启动脚本保留，无迁移及生产改动。定向测试通过，完整门禁与UI验收等待迭代交接。见[本地记录](../../deliverables/pjm/ERP132_133_FILES_MONITOR_IMAGES_LOCAL_2026-12-08.md)。下方已发布信息仍为生产版本依据。

## ERP-129/130/131 已发布（2026-12-08）

当前结论为实际部署成功，下方未提交/待发布段落仅为阶段历史。

- 功能提交 `a69a1a882504022d28c37768036f131838572501`，受保护 [PR #51](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/51) 五项检查通过并合入。应用SHA `5c2855719c8adcd913d73319bd603a2af6e383c6`。
- [Production 48009055708](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/48009055708) success；实际Deploy through restricted SSH command成功（07:19:20–07:21:39 UTC，即15:19:20–15:21:39 CST），不是skipped。工作流创建至结束6分18秒、deploy步骤2分19秒；客户端elapsed127.412秒、transfer86.74秒、statusQueries1、retries0，不将不同计时口径混用。
- 精确候选与上传前预检通过；发布后result `ok:true, issues:[]`，双入口校验通过。PJM再次以随机查询参数独立读取HTTPS域名和IP8081/version.json，均HTTP200且等于应用SHA。
- 快递100、Apify、amazon_public均configured，发布后检查包含文件/进程匹配。本次未改生产env/工具/凭据、未新增迁移；保留此前daily US$3、product US$0.03及public来源设置。预检合法上限不替代新的精确数值直查，本次未另用管理通道打印四项实际值。
- 成功短信accepted，仅代表供应商受理，不代表手机送达；未人工重发。回执位于Git忽略目录 `.local/erp129131-rollout/receipts/`，不提交运行环境或业务数据。
- 自动CI及本地完整门禁通过；本地Safari合成PDF/PNG预览打印已验证。生产已登录真实发货数据的四入口预览/打印、Chrome原生打印及物理打印机尚未独立验收，不扩大结论。没有写生产业务数据进行测试。
- 仅文档归档不触发额外Production或短信。本地持久服务、数据库、上传文件和采集隔离均未改动。

## ERP-129/130/131 发布交接（2026-12-08）

用户已授权发布，累计前后端完整门禁通过（后端508通过/1既有跳过，前端906通过），Safari预览/打印窗口已验；文件左对齐补修后构建通过。PJM接管提交/合并/部署和结果闭合，当前仍全部未提交，未核实线上。无新增迁移或生产配置变更。见[正式交接](../../deliverables/pjm/ERP129_131_RELEASE_HANDOFF_2026-12-08.md)；下节本地模块/运行入口说明继续有效。

## ERP-129/130/131 当前本地迭代（2026-12-08）

PJM 授予 Codex 独占写槽，沿用 `fix/ERP-129-homepage-periodic-refresh`，基线 `00e7238c30140ccdfc4d7f8965d965ad9f49f094`。本轮首页取消定时刷新、发货文件合并预览打印、首页创建时间倒序均未提交/未发布。发货文件入口共用 `ShipmentDocuments.vue` / `ShipmentDocumentPreview.vue`，原鉴权下载端点返回 Blob；首页排序在 `DashboardRepository.homeToday/homePendingShipments`，须先排序后截取10条。

最新本地后端为 `.local/releases/backend/erp131-home-created-sort-20261208/backend.jar`，已在 `jiugeng-mvp` 重启，MySQL/8080 health UP，Vite5173可用；无新增迁移，旧产物/启动脚本已保留，数据和采集隔离不变。下文更早的本地运行包不再是当前入口，生产发布事实仍以 ERP-127/128 为准。定向检查及统一门禁待办见[状态报告](../08-project-management/STATUS_REPORT.md)顶部。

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

# 九更 ERP 项目接手指南

## ERP-126 配置契约（2026-12-08，仅本地）

供应商配置policy位于 `infra/production/provider-requirements.json`，固定字段/校验在 `scripts/production/provider_config.py`；构建与候选契约为schema 2，主机仍走既有stage-preflight。运行前文件检查与运行后进程比较分开，Apify staged会明确报告pending_activation。首次需要安装新主机工具，不能凭旧main预检通过认定覆盖；顺序见[生产说明](../../infra/production/README.md#erp-126-provider-configuration-contract)。本轮未提交/未部署，PJM授予的本地写槽与当前远程发布分开，后续必须重新协调。精确基线/文件/测试与待验边界见[本地记录](../../deliverables/pjm/ERP126_PROVIDER_CONFIG_CONTRACT_LOCAL_2026-12-08.md)。

## ERP-122/123/124/125 发布接管入口（2026-12-07）

用户已授权正式交接并发布，统一应用门禁完成；所有累计修改未提交，准确状态、文件清单和操作责任见[发布交接](../../deliverables/pjm/ERP122_125_RELEASE_HANDOFF_2026-12-07.md)。本记录写入时Codex收尾持槽，正式交接消息后释放给PJM；后续会话必须重新核对，不凭本段自动占槽。PJM独立提交/受保护合并/部署，最终回执包含实际deploy、双入口SHA及短信。Codex不轮询线上发布。

当前本地Apify已禁用，后端重启health UP，原结果保留；生产启用前必须安全供应凭据、完成V115及共享供应商预算切换。2026-12-07 UTC已预留US$1.0000；同日不能从生产空台账重新获得额度。步骤及幂等预算结转SQL见[生产配置说明](../../infra/production/README.md#erp-124125-external-provider-configuration-and-cutover)。禁止同时启用两个环境的独立US$1额度，不充值。下方条目保留阶段历史，不覆盖本节。

## ERP-124/125 当前本地集成（2026-12-07）

当前迭代继续在 `feature/ERP-122-shipment-supplier-ui`，由 Codex 持有 PJM 授予的独占写槽，全部未提交。新增物流接口位于 `purchase/PurchaseTrackingController` / `Kuaidi100Tracking`，共用前端物流弹窗；监控来源位于 `collection/ApifyAdapter` / `ApifyRuns`，V115 持久化付费运行与预算预留。外部接口均在事务外调用，凭据仅服务端受保护配置。用户授权本地自动采集每日最多 US$1，不充值。

本地后端已覆盖下节旧 ERP-122 路径，使用 `.local/releases/backend/erp124-125-integrations-20261207/backend.jar`，mysql/8080、前端5173不变；V115 前已有数据库备份。快递100和 Apify 配置、受限令牌有效期、真实联调结果、22/27项定向验证及局限见[实施记录](../../deliverables/pjm/ERP124_125_INTEGRATIONS_LOCAL_2026-12-07.md)。店铺采集是最新窗口，不能推断全量/下架；本地预算不足不能解释成抓取系统故障。生产配置和发布尚未执行，待用户明确交接后由 PJM 负责。

## ERP-123 当前发布工具改动（2026-12-07，仅本地）

PJM 已确认与 ERP-122 同轮，由 Codex 独占写槽，基线及本地服务沿用下节。SSH 连接复用/按 ACK 续传在 `release_control.py` / `upload_release.py`；并行产物绑定在 `build_parts.py`；独立终态回执在 `release-result.yml` / `release_result.py`。52 项定向测试通过，9 个主机工具无变化，无服务器升级动作。当前全部未提交、未部署；远端真实运行和性能待下一次授权发布。

先读[ERP-123 实施与待验边界](../../deliverables/pjm/ERP123_RELEASE_EFFICIENCY_LOCAL_2026-12-07.md)和[生产恢复/最终回执规则](../../infra/production/README.md#erp-123-upload-efficiency-and-final-receipts)。PJM 负责每次发布最终结果；远程等待不占本地写槽，后续归档另行协调。跨工作流成品复用未实现；只重跑失败 job 不可混用前一 attempt 的组件。

## ERP-122 当前本地运行与写槽（2026-12-07）

PJM 已将本地独占写槽交给 Codex；分支 `feature/ERP-122-shipment-supplier-ui`，基线 `2871502fea906b59d71ba9cee87737d9aaa142bc`，本轮未提交、仅本地开发。供应商/待发货管理按创建时间倒序，首页待发货新增确认转入今日发货；接口仍为 `dashboardApi.transferToToday`，新增可传入原幂等键以安全重试。细节、精确检查命令及待验边界见[ERP-122 状态](../08-project-management/STATUS_REPORT.md#erp-122-local)。

本地后端现为 `.local/releases/backend/erp122-shipment-supplier-20261207/backend.jar`，覆盖下方旧运行路径；原 tmux/8080、前端5173、mysql profile 不变，114项迁移资源与旧包完全一致。旧包与启动脚本保留，health UP、前端HTTP200。PJM 的 ERP-121 后续远程发布核验不占本地槽；下面 ERP-121 未提交/待发布文字属于前次交接阶段，本轮不代替 PJM 更新其线上结论。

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

## 最新正式发布交接（2026-12-07）

用户已授权将ERP117/118/119/120累计内容交PJM提交远端main并部署。先读[DEL-063交接](../../deliverables/pjm/ERP119_ERP120_RELEASE_HANDOFF_2026-12-07.md)：115项累计变更已通过PR #42合入，完整门禁及UI检查结果、迁移/存储边界、精确基线和本地运行路径均在该文档。正式交接消息后写槽转PJM；下面“Codex持槽/待发布授权”是历史记录。不得以HEAD构建替代未提交累计树，不可重复应用已整合的d281813。线上状态由PJM核验实际部署与version.json，本地通过不代表已上线。

## ERP-120 最新运行包及图片导出（2026-12-07）

当前后端运行 `.local/releases/backend/erp120-quantities-image-20261207/backend.jar`，覆盖下节较早的整合包路径；仍为原tmux/8080和前端5173，数据库迁移资源未变。备货计划区分建议数量与实际备货数量、保存箱数；图片导出入口在详情/列表更多操作，代码 `ReplenishmentImageExport.vue` / `ui/replenishmentImageExport.ts`，快照接口 `GET /api/v1/fba/replenishment-plans/{id}/image-data` 校验export权限。图片使用既有鉴权原图加载路径，Excel仍读取缓存。旧整合包及启动脚本备份保留，定向检查及待验边界见[ERP120记录](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。当前累计改动未提交/发布，Codex仍持写槽。

## 当前本地统一运行入口（2026-12-07）

用户/PJM已授权将ERP117/118源提交 `d28181314cb33963d69041639bd99ace775e7c8b` 整合入ERP119/120未提交工作树。原 `tmux jiugeng-mvp` 的backend8080现在运行 `.local/releases/backend/erp120-integrated-20261207/backend.jar`，frontend5173仍使用当前统一源码；V114已成功，本地数据与附件保留。入口 `/fba/replenishment-plans` 可供用户测试。旧包、完整MySQL备份、配置及整合前脏文件归档均留在忽略目录，位置和验证边界见[ERP120最新追加](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。工作树不是main/生产基线；不要因HEAD仍d352a9覆盖当前累计代码，写槽仍属Codex，需先协调。本节覆盖下面“持久环境不能直接切换”的早期限制；未经验证不能直接运行旧JAR配新迁移库。

## ERP-120 备货计划入口（2026-12-07）

用户授权在ERP119分支继续开发。前端入口 `/fba/replenishment-plans`，代码 `ReplenishmentPlansView` / `ReplenishmentEditor` / `ReplenishmentDetail`；后端位于customer模块 `Replenishment*`，API `/api/v1/fba/replenishment-plans`，新增V114及 `replenishment.read/write/delete/export` 权限。计算不写库存；读产品走公开批量边界，导出只读取已有图片缓存。本地实现尚未提交/发布；现有持久环境包含另一轮迁移，不能直接覆盖，详见[实施记录及集成限制](../../deliverables/pjm/ERP120_FBA_REPLENISHMENT_LOCAL_2026-12-07.md)。

## ERP-119 鉴权连接池排障入口（2026-12-04）

图片和文件列表同时出现约10秒500时，先核查Hikari超时及`IamRepository.findActiveSession`的调用栈；其RowMapper原先会嵌套借连接读取权限。本地已修为先完成会话查询再查权限，线上暂以池上限20缓解。恢复证据、版本、回退备份及测试边界见[ERP-119记录](../../deliverables/pjm/ERP119_AUTH_POOL_RECOVERY_LOCAL_2026-12-04.md)。这不是新代码上线声明；发布前须按记录完成门禁及PJM流程。


| 字段 | 内容 |
| --- | --- |
| 项目 | 九更亚马逊 ERP |
| Owner | PJM（维护责任）；Codex（本次整理） |
| 版本 / 状态 | v0.1 / In Review |
| 更新时间 | 2026-11-27 |
| 审批人 | 待 PJM 复核；本文记录实现事实，不新增业务批准 |
| 核实基线 | 见[当前状态报告](../08-project-management/STATUS_REPORT.md)；此指南不是实时线上状态 |

## 最新交接：ERP-117 / ERP-118（2026-12-02）

用户已要求main提交与上线；请先读[DEL-062累计发布交接](../../deliverables/pjm/ERP117_ERP118_RELEASE_HANDOFF_2026-12-02.md)。864前端、471后端通过/1外部条件跳过、20浏览器场景及受影响多尺寸检查通过。当前全部未提交，正式释放后PJM独占接管提交/合并/发布与线上核验；Codex不跟踪发布。V112/V113与前后端同发；生产文件备份脚本须单独核对同步，旧开发清理不自动执行。下方记录保留模块定位，开发阶段未授权表述以本节为准。

## 当前追加任务：ERP-118 客户商品（2026-12-02）

用户批准并入ERP-117未提交迭代，PJM分配ERP-118并继续授予Codex独占写入；同一分支，不提交/推送/发布。最新运行包为 `.local/releases/backend/erp118-confirm-orders-20261202/backend.jar`，健康UP，已备份本地库后应用V113；ERP-117实现完整保留。精确检查命令、证据与待验范围见[状态报告](../08-project-management/STATUS_REPORT.md)顶部。

客户商品入口由 `CustomerManagementView` 使用 `CustomerProductGroupTable`，后端 `customer/CustomerProductGroups` 按当前客户/父体分页；公开 `ProductLookup.customerPresentations` 提供批量父体名称、图片、规格及源SKU状态，不读取其他模块内部类型。平铺 `/customers/products` 仍用于既有选择器。批量下单先经 `/customers/products/order-selection` 只读核验最多100个ID与客户归属，再通过共享 `CustomerOrderEditor.seed` 带入订单；最终保存仍由共享 `ordersApi.save` 执行。用户同轮追加取消客户订单草稿：`CustomerOrderService.save`创建直接CONFIRMED，收货资料选填，开票抬头/商品/金额/幂等保护保留；安排发货仍要求完整收货信息。V113将未删除DRAFT保留内容转CONFIRMED、递增版本；已删除和终态订单不变。旧CONFIRM/DELETE命令已关闭，取消/关闭仍保留历史。迁移后的旧单若缺开票抬头，需补齐后才能生成发票。

## 当前本地迭代：ERP-117 新品开发（2026-11-29）

先读 [DEL-061 本地实施记录](../../deliverables/pjm/ERP117_VISUAL_DEVELOPMENT_LOCAL_2026-11-29.md)。独占分支`feature/ERP-117-visual-development`，改动未提交，尚无本轮发布授权。前端`DevelopmentWorkbenchView`已替换为图片工作台和独立详情；后端`VisualDevelopment`/`DevelopmentFiles`/`DevelopmentExports`与V112拥有新模型。旧`DevelopmentWorkbench`/`DevelopmentController`仅保留停用配置，默认入口由`RetiredDevelopmentController`返回410，不可重新启用旧监听。

候选用`DevelopmentLinked`公开事件回写新项目ID，不能再假定候选ID等于开发ID；首页/生产列表使用`DevelopmentWorklist`新投影。文件原件在私有文件目录/对象存储，数据库保存元数据。`EmployeeDirectory`、`ProductLookup`为跨模块查询入口。源稿人工关联预览；后台导出使用冻结交接快照。旧开发清理是独立维护脚本，不在Flyway中自动执行。

本地备份、V112迁移和限定旧数据清理已完成；其他业务摘要一致。当前本地运行包、实际检查及待统一门禁见DEL-061；不能沿用下方ERP-116的旧JAR或“待交接”描述作为当前事实。

## 最新发布交接：ERP-116（2026-11-29）

用户已授权提交main及部署。请先读 [DEL-059交接](../../deliverables/pjm/ERP116_RELEASE_HANDOFF_2026-11-29.md)：858前端测试、471后端通过/1条件跳过、6浏览器冒烟及成本页三尺寸检查通过。本轮未提交，正式交接后由PJM独占提交/合并/发布并核实线上版本；Codex不跟踪发布。本轮无新迁移，保留当前本地持久服务、数据库、上传文件和隔离配置。以下待门禁/未授权表述为开发阶段记录，已由本节覆盖。

## 当前本地迭代：ERP-116 产品成本（2026-11-27）

QA收尾追加（2026-11-28）：`utils/costReview.ts`负责生效关联差异、审计业务字段展示、下载文件名；`directives/costDialog.ts`负责当前层焦点约束与关闭返回焦点。ProductCostsView将提交结果与刷新结果分开，同步锁防止重复提交，成功先更新本地行再刷新；副作用保护仍由后端版本/来源校验与事务兜底。CostService保存相同草稿不增revision/审计，审计新形状 `{value:{snapshot,remark}}` 与旧 `{value:snapshot}` 同时可读，生效记录前一生效快照。当前本地包更新为 `.local/releases/backend/erp116-cost-qa-20261128/backend.jar`，下方较早包路径为阶段记录；无新迁移，完整累计门禁待用户交接。


实时金额入口（2026-11-28）：`utils/productCost.ts::liveProductCost` 用 BigInt 十进制定点计算，材料单价3位、数量10位、行金额3位再合计，与 CostService.preview 对齐。编辑期间无远程preview，保存仍服务器核验；“查看合计”已删除。版本详情改逐版本列表和行内操作，CostVersionPanel compact承载展开明细。验证证据见状态报告。

2026-11-28 用户最新简化口径覆盖下方早期设置：固定1套产品、价格/金额3位、状态仅草稿/已生效。`utils/productCost.ts`负责显示与旧输入折合每套，`CostPriceInput.vue`负责输入期间保留文本、失焦3位；选择辅料/加工项目在明细行完成。`CostService.preview`逐行3位舍入再汇总，`initial`自动带入产品辅料，UI删除手动读取与计算设置；无数据库迁移或历史清理。当前本地包 `.local/releases/backend/erp116-simple-cost-20261128/backend.jar`，旧包保留；校验和待办见状态报告最新子节，下面较早包名不再是运行入口。

PJM已释放干净工作区并授予Codex独占槽；分支 `feature/ERP-116-product-cost-summary`，仅本地开发，无本轮发布授权。父体分页入口为 `materialinventory/CostGroupService` 的 `/product-costs/groups`，轻量父体选项 `/parents`；旧SKU列表仍服务成本复制。`ProductCostsView`维护已应用筛选与展开组，父体只分组、子体显示成本合计（物料＋人工/成品单位）。生效优先、仅草稿明确标记、缺价不当零；不能为简化列表删除版本/来源校验或修改核算。图片层级样式限定 `productCosts.css`。

本地JAR更新为 `.local/releases/backend/erp116-product-cost-summary-20261127/backend.jar`；无迁移，保留原数据/存储隔离和旧运行包。定向检查结果、未完成统一门禁见[状态报告](../08-project-management/STATUS_REPORT.md)。以下ERP-115阶段记录为历史，不代表当前写入槽。

## ERP-115 最新交接（2026-11-27）

PJM后续结果：PR #35已受保护合入应用main `7fed4af671a6572afc788554e9b3d1d0fe42aca9`，CI全部通过；Production上传600秒仅接收9797632字节后超时，本轮尚未上线。线上仍为`38ec537461c0ac6e13780120391bdf849f2e8449`，V111无生产迁移成功证据。准确链接、恢复条件与边界见[当前状态报告](../08-project-management/STATUS_REPORT.md#erp-115-pjm发布结果2026-11-27部署阻塞)。不得盲目重试或删除锁；保留现有本地隔离及官网分流。

用户已授权提交main及部署，见[ERP-115发布交接](../../deliverables/pjm/ERP115_RELEASE_HANDOFF_2026-11-27.md)。835前端测试、464后端通过/1既有跳过、6个浏览器场景及三尺寸受影响界面检查通过；修改未提交，正式交接后由PJM独占执行提交/合并/CI/CD/发布核验。Codex不跟踪线上结果。V111与运单接口要求前后端同发；保留本地服务与数据隔离。下文未授权/待验证为实施阶段历史。

## 当前本地修复：ERP-115（2026-11-27）

客户/订单/工厂样式入口（2026-11-27）：`frontend/src/styles/businessWorkbench.css`统一9个菜单入口及相关弹窗，显式business-workbench/business-dialog命名空间、仅屏幕样式。客户/历史发票仍用原表单但固定头尾；CustomerOrderEditor使用原生dialog；订单发票、操作、物流和安排发货复用AccessDialog。外置页脚提交按钮必须保留form关联，Esc走cancel并保留未保存保护。FactoryPicker/FactoryEditor/OrderShipmentDialog自行导入样式，保证其他入口独立使用时同样生效。含TableViewport的选择器/工厂详情采用确定高度，避免恢复自动高度反馈；不修改全局TableViewport或打印规则。客户/工厂次要动作使用RowMoreActions，注意Teleport后危险动作颜色与只读访问权限。验证范围与待办见状态报告最新追加。


首页收货反馈路径：`DashboardPurchaseReceipts.vue`首列以createdAt对应采购日期替代单号，并展示商品备注；与采购列表同用商品独立行/订单信息rowspan，确保跨列分隔线连续；`PurchaseReceiveFlow.vue`通过updated刷新列表、completed传出成功消息。进行中反馈留在当前模态窗子树内，完成关闭后由首页或采购详情承接Toast。不要在刷新时卸载已打开弹窗，或只把成功提示放在即将销毁的组件中。

最新供应商关联采购扩展：`SupplierManagementController.relations`在原关联分页上补充purchaseName（采购行留存首项名称与项数），`SupplierRelations.vue`展示名称＋单号，原code/name字段不改语义。当前本地运行包更新为`.local/releases/backend/erp115-supplier-purchase-name-20261127/backend.jar`；无新增迁移，旧运行包段落为历史。

详情布局调查路径：采购详情采用`PurchasesView.vue`的`purchase-detail-dialog`专用固定高度框架，样式位于`purchaseManagement.css`；`PurchaseOrderDetailView.vue`将页签内容放入弹性滚动区。不要恢复自动高度弹窗与TableViewport动态测量互相依赖，已复现该组合造成逐帧收缩。全局TableViewport未修改。

最新追加商品级备注：`PurchaseTypes.LineInput/LineView`、`PurchaseRepository`及V111维护每个采购明细的remark；`PurchaseLineRemarkEditor.vue`是草稿内的锚定备注编辑器，不会独立提交订单。`purchaseImageExport.ts`合并商品备注和历史整单备注，`purchaseHistory.ts`展示商品备注变更。`copyPurchaseLogistics.ts`统一复制公司及单号，兼容HTTP入口。当前本地JAR为`.local/releases/backend/erp115-item-remarks-20261127/backend.jar`，V111已在备份后应用；详见状态报告最新追加段。

最新实现为统一运单业务：采购列表/详情只进入PurchaseShipmentsDialog；PurchaseReceiveFlow对每张运单独立分块确认，首页复用并在单块成功后刷新。PurchaseManagementController新增批量摘要、带幂等及已收下界保护的运单修改；旧单据物流有运单时禁止再写。历史图片转运单必须通过CatalogImageGateway.copyOrderWaybill复制，不能直接复用绑定ID。无结构迁移、无历史收货回填。最新本地包 `.local/releases/backend/erp115-waybills-images-20261127/backend.jar`，替代下文较早ERP-115运行包；完整检查见状态报告，仍未提交/发布。

采购历史展示入口为 `frontend/src/utils/purchaseHistory.ts`，通过 `ProductHistoryTable` 的purchase模式和当前采购明细映射历史引用；不修改存量审计。`PurchaseShipmentsDialog` 负责批次列表/登记，保留purchasePending恢复逻辑，登记请求ID统一使用createRequestId。新增范围及实际检查见状态报告，本轮仍未提交/发布。

PJM已交出新的独占写入槽，分支 `fix/ERP-115-material-save-idempotency`，基线及检查见[状态报告](../08-project-management/STATUS_REPORT.md)。辅料主数据/供应商无变化不重复写入审计，正常保存不再闪现待确认警告；真实未知结果保留原请求。同轮继续调整采购列表：辅料优先、集中供应商筛选、日期范围与按钮布局；`PurchasePicker` 的 `filterSuppliers` 仅用于历史查询，不放宽建单供应商规则。累计检查待用户交接时统一完成。当前本地运行包 `.local/releases/backend/erp115-20261127/backend.jar`，无迁移，数据隔离不变。仅本地修复，尚未授权本轮发布；下方ERP-113/114的未提交说法为历史，DEL-057发布事实以状态报告PJM记录为准。

## 最新发布交接：ERP-113 / ERP-114（2026-11-26）

用户已授权本轮提交main并部署，先读[DEL-057交接](../../deliverables/pjm/ERP113_ERP114_RELEASE_HANDOFF_2026-11-26.md)。前后端完整门禁与三尺寸受影响页面检查通过；正式交接消息接受后由PJM独占写入和发布，Codex不跟踪线上结果。当前全部未提交，文件指纹及归属见交接；保留本地运行服务和数据隔离。下段未授权/待验证是历史实施阶段，当前状态以本节及状态报告顶部为准。

## 当前本地迭代入口：ERP-113 / ERP-114（2026-11-26，实施阶段记录）

PJM 已将独占写入槽交给 Codex；分支、基线、未提交范围与定向检查详见[状态报告](../08-project-management/STATUS_REPORT.md)。采购图片备注30px；辅料库存原因候选、安全库存列表编辑及采购收货跳转为当前新改动，尚未授权发布。库存原因UI共用 `frontend/src/components/InventoryReason.vue`；原因候选接口在 materialinventory，真实收货关联查询在 purchase，避免反向依赖。V110已在本地应用，旧运行包/数据库备份路径见状态报告；当前本地JAR为 `.local/releases/backend/erp114-sort-20261126/backend.jar`，不要沿用下文“数据同步未换JAR”推断当前运行版本。

辅料历史读取现通过 IAM `AuditHistoryLookup.HistoryScope` 合并辅料档案和指定安全库存审计，统一分页；不要通过复制审计或跨模块直查来补历史。展示层在 `materialHistory.ts` 与共享历史表的 material 模式，避免修改其他模块的创建记录规则。

## 本地测试数据入口（2026-11-26）

用户已授权将本地 ERP 数据替换为当天11:02 CST生产快照，详细备份、验证和恢复位置见[状态报告](../08-project-management/STATUS_REPORT.md)。使用线上账号重新登录本地，复制来的会话/找回令牌已清除。此次只同步数据，未切换本地应用 JAR，不代表本地应用版本与线上相同。

后续本地启动继续使用 `.local/runtime/run-backend.sh` 与 `jiugeng-mvp`。运行脚本固定 `ERP_STORAGE_PROVIDER=local`，禁用 Amazon 采集、仓库同步与图片后台刷新，移除 OSS 凭据环境路径；导入暂存使用 `.local/runtime/import-staging`。保留这些隔离项，不能为“还原环境”重新连接生产 OSS，否则测试删除图片/附件可能影响线上。快照及旧数据备份仅在 Git 忽略的 `.local/backups/`，禁止提交、公开或输出业务内容。普通重启仍不授权再次清库。

## 最新发布交接：ERP-112 官网及辅料/采购累计迭代（2026-11-25）

用户已授权提交远端 main 并部署，先读 [DEL-056 交接](../../deliverables/pjm/ERP112_MATERIAL_PURCHASE_RELEASE_HANDOFF_2026-11-25.md)。前端完整门禁802测试、后端456项（1项OSS探针跳过）、三尺寸受影响页面浏览器检查及官网构建/契约均通过。当前仍未提交；正式交接消息接受后由 PJM 独占写入、提交/合并/发布，Codex 不跟踪线上结果。保留现有官网与域名分流，不能用旧模板覆盖当前 Caddy。下方未授权/待统一验证为历史阶段。

## 最新维护入口：ERP-112 官网首次上线（2026-11-25）

用户直接授权 Codex 完成首次部署与服务器配置，后续自动 CI/CD 归 PJM。官网源码与独立构建在 [website](../../website/README.md)，生产使用官网专用 `/srv/jiugeng-website/current`；默认 IP 的 HTTP 80 为官网，IP:8081 为原 ERP 完整前端/API，内部 8080/4173 不变。2026-11-25 21:54 已启用根域官网、www跳根域、erp子域ERP及三域HTTPS，原IP/8081按用户确认保留。Caddy管理证书续期，全局采用 `auto_https disable_redirects` 与显式域名HTTP跳转，避免改变IP行为。精确版本、配置备份、验证边界和当前未提交工作区见[状态报告最新节](../08-project-management/STATUS_REPORT.md)。

后续维护需区分官网的 `website-version.json` 与 ERP 的 `version.json`。现有 ERP main push 流程尚未隔离官网路径，PJM 接管自动发布前需落实路径检查与独立产物发布；不要用 ERP 应用发布替代官网部署，也不要覆盖当前 Caddy 分流。下面“尚无官网代码 / 尚未实施”为历史阶段。

## 最新交接入口：ERP-104 与官网需求（2026-11-25，历史阶段）

先读[ERP-104发布交接](../../deliverables/pjm/ERP-104_RELEASE_HANDOFF_2026-11-25.md)和状态报告最新节。本轮辅料价格/字色/布局及样品面包屑已统一验证，用户授权PJM提交main并部署；正式交接后PJM独占写入，Codex不等待线上结果。不能沿用下方历史任务写入权。

[官网PRD DEL-054](../01-product/JIUGENG_CORPORATE_WEBSITE_PRD_v0.1_DRAFT.md)正文v0.6为最新需求：静态展示、自主设计、默认IP官网、临时完整ERP8081对所有外网放行、内部后端不变。尚无官网代码或入口配置实施；不要执行旧版18080端口迁移建议。PJM结束本轮并释放干净工作区后，才分配官网开发。

## 当前 ERP-103 报关文件入口（2026-11-24，本地）

先读 [DEL-053](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md) 末尾 PJM 实际发布结果：本轮已受保护合并并完成应用生产发布；准确 SHA、备份/迁移证据边界与归档进展见状态报告，不沿用历史 Codex 写入槽。`CustomsDocuments` 列表返回创建时间及截图/发票标记并按创建时间倒序；`CustomsFileStatus` 统一两处标签。`CustomsAttachmentPreview` 在 `#app` 内显示鉴权图/PDF/Excel，PDF 复用连续只读文档。Excel 由 customs 内部 `CustomsSpreadsheetPreview` 提取缓存值，不调用外部预览服务；预览接口只读，现有下载接口继续保留。完整验证、应用发布及迁移证据边界见 DEL-053 末尾；下方本地实施段为历史技术记录。

## 2026-11-24 累计发布交接入口

PJM 更新：DEL-052 已经受保护 PR #24 合并并完成应用生产发布；精确 SHA、CI/实际部署/入口版本及限制集中在[状态报告](../08-project-management/STATUS_REPORT.md)与 DEL-052 发布核验附录。按维护主题归档，不新增 ERP 编号。以下“本地未提交/待验证”是阶段快照；不代表当前锁或发布状态。归档文档 PR 的最终部署由同一 PJM 会话闭合，不要求 Codex 等待。

先读 [DEL-052](../../deliverables/pjm/PDF_HS_RELEASE_HANDOFF_2026-11-24.md) 和状态报告最新节：PDF 连续工作区、快捷操作/原图保真及客户商品 HS 历史引用已完成统一验证，用户授权提交 main / 部署。正式发送后 PJM 唯一写入并负责发布；Codex 不跟踪上线。下文“待交接”是开发阶段记录，不能沿用其写入锁或发布状态。

HS 核对弹窗 Teleport 到 `#app`，保持统一控件主题作用域。切勿直接移到 body：会导致原生 select 未隐藏、自定义触发器样式丢失；真实页面浏览器场景在 `frontend/e2e/customs-history.smoke.ts`，验证确认后只保存当前商品。PDF 全页/复制/缩放/导出场景在 `frontend/e2e/pdf-closeout.smoke.ts`。

## 客户商品 HS 历史引用入口（2026-11-24，本地）

[DEL-051 实施记录](../../deliverables/pjm/CUSTOMER_HS_HISTORY_LOCAL_2026-11-24.md) 与 PDF 属同一未提交迭代。`CustomerCustomsFields` 管历史查询、防迟到响应及独立核对草稿，复用 `CustomsFields` 的字段查询和 AccessDialog；只有确认才更新客户商品表单。后端入口为 customer 模块 `/customers/products/customs-history`，只读取已保存客户商品，不查询或改写其他模块内部类型。当前本地运行包见 DEL-051；完整验证/发布仍等交接指令。

## 当前 PDF 工作区入口（2026-11-24，本地未提交）

先读 [连续工作区实施记录](../../deliverables/pjm/PDF_CONTINUOUS_WORKSPACE_LOCAL_2026-11-24.md) 和状态报告最新节确认分支/写入权；旧 DEL-049 的未提交描述已是历史阶段。`PdfContinuousDocument.vue` 管多页布局、缩略图导航、滚动页码及显示缩放；`PdfToolsView.vue` 持有按页标注和导出数据；`PdfPagePreview.vue` 的 lazy/size 管离屏释放与比例占位。不要把缩放值写回 PDF 坐标或恢复 12 页分组。默认拆分方式为提取合并。 图片转 PDF 默认跟随尺寸；96 DPI 只换算纸张，不代表像素重采样。`pdfImageInput.ts` 普通 JPEG/PNG 保留原字节，EXIF 方向修正使用全像素无损 PNG，界面小图不得进入导出。FBA 全页预览也复用 `PdfContinuousDocument` 的 readonly 模式，Ctrl/Command＋滚轮在画布内缩放。删除键统一在 PDF 工作区处理，必须避开可编辑输入。完整门禁和视觉验收仍待本轮交接。

## 最新交接入口：图片性能与 PDF（2026-11-23）

用户已明确授权本轮全部累计改动提交远端 main 并部署。分支 `feature/ERP-101-image-performance`，基线 `dfba431424226445db34aa1c937915d85edef9dd`，实施内容仍未提交。完整前后端门禁通过，最终后端 lease 防护定向 8 项通过，三尺寸共 13 个独立浏览器场景通过；跳过与边界见 [DEL-049 发布交接](../../deliverables/pjm/IMAGE_PDF_RELEASE_HANDOFF_2026-11-23.md)。正式发送交接后唯一写入权归 PJM，Codex 停止修改，不跟踪线上发布。PJM 须同步实际 Caddy 缺省缓存头并使用最终 SHA 构建，不能复用本地旧 JAR。

本节覆盖下方开发阶段“无发布授权 / 待统一验证”的历史表述；不表示已提交、已合并、已部署或已业务验收。

## 先恢复上下文，再开始任务

1. 阅读根目录 [AGENTS.md](../../AGENTS.md)，检查实际分支、HEAD 和工作区。确认当前任务、修改归属和写入权；共享工作区不得并行改动。
2. 阅读状态报告的“当前交接与后续工作”，分清用户目标、已完成内容与尚未核实的事项。不能把待排查事项当作已授权的实施任务。
3. 从下表定位业务页面、API 和后端模块，读取相关任务记录、代码与测试。不要先逐份读取所有 Sprint 0 文档。
4. 有分歧时分别记下“历史批准规则”“当前实现”“现场观察”。代码可以证明实现，不自动证明业务批准；旧规划也不能覆盖近期明确的用户需求。
5. 多文件或跨层变更先给出短计划，按 [AGENTS.md](../../AGENTS.md) 实施和交接。合并和线上发布/重启仍由任务授权及 PJM 流程决定；用户已于 2026-11-21 长期授权按开发需要自主重启本地持久服务，无需逐次确认。

本次用户直接授权文档维护，没有新增 PJM ERP 编号；维护分支例外和当前未提交状态记在状态报告中，不应复制为后续业务任务的通用分支规则。

## 当前同迭代 PDF 追加（2026-11-23，本地未提交）

先读 [DEL-048 PDF 收尾记录](../../deliverables/pjm/PDF_CLOSEOUT_LOCAL_2026-11-23.md)，仅批准 3、5、6、8、9、10、12、15、19，其他清单项未实施。沿用下节图片性能分支及 Codex 写入权，保留所有累计修改和 PDF 源文件命名约定，完整验证仍待用户交接指令。

`PdfToolsView.vue` 保持四个页签独立内存状态；`pdfPreviewPool.ts` 管共享 PDF.js 文档引用和两路渲染，`PdfPagePreview` 管可见区域/取消/重试；`pdfImageInput` 管 JPEG/PNG 编码及导入预算，预览小图不能误用于导出。`PdfTextLayer` 与导出共用 `pdfTextLayout` 的 PDF 点坐标文字绘制。图层数组顺序就是绘制顺序，复制图片必须拥有独立 Blob URL；释放共享文档时不得中断其他持有者。本模块不上传原文件、不保存草稿，无后端迁移。

## 当前图片性能迭代（ERP-101，2026-11-23，本地未提交）

接手先读 [DEL-047 图片性能实施记录](../../deliverables/pjm/ERP-101_IMAGE_PERFORMANCE_LOCAL_2026-11-23.md)。当前分支 `feature/ERP-101-image-performance`，基线 `dfba431424226445db34aa1c937915d85edef9dd`，PJM 明确分配任务和 Codex 唯一写入权；用户批准 1–7、保持显示大小、不接 CDN。以下旧迭代的未提交状态已经过时，当前待验和运行包以 DEL-047 为准。

图片调查从 `catalogmedia/CatalogImageVariants`（历史衍生图回填）、`ImageHttpResponse`（鉴权后的私有缓存）、`ExternalImageService/Fetcher`（外链镜像/条件更新/来源安全）、`LocalCatalogImageStore`（内存与持久读缓存）开始。各领域公开 `ExternalImageSource` 提供自己的 URL 和权限，禁止直接依赖别的领域内部类型。V107 新增镜像/衍生图/清理/草稿授权记录；原受控图片与独立业务快照不改写。

前端统一入口 `AuthenticatedCatalogImage`、`api/catalog.ts` 与 `utils/catalogImageCache.ts`。真实认证环境外链经后端受控存储；保留的 mock 环境仍直接显示模拟外链且关闭后台抓取。URL 字段变化立即重新解析；同 URL 内容默认每小时条件检查、至少每日完整检查，失败保留上次成功内容。此前“外链只保存 URL”描述仅代表历史行为，镜像并非独立冻结快照。列表/弹窗的视觉尺寸不变。

生产代理旧配置强制 `no-store` 会抵消后端缓存。仓库 Caddy 模板已使用 `?Cache-Control` 仅在响应缺少该头时兜底；未来 PJM 发布需检查实际配置并校验/重载，不应认为 JAR 部署自动完成代理变更。本轮仅本地实现，待用户交接指令再统一验证，无提交或部署授权。

## 2026-11-23 累计迭代交接入口

用户已授权发布辅料、供应商、采购及样品操作 UI，最终统一验证与写入权移交见 [DEL-046](../../deliverables/pjm/OPERATIONS_RELEASE_HANDOFF_2026-11-23.md)。正式移交后提交/合并/CI/CD/发布核实归 PJM，Codex 不继续编辑或跟踪发布。以下开发阶段的未提交/待验描述需结合该记录读取。

交接修复：`InventoryOpeningImportService` 对期初数量和安全库存按档案单位预校验，避免计数单位小数到提交才失败；`RowMoreActions` 等布局定位完成再聚焦，并只在滚动导致触发按钮位置变化时关闭，忽略弹层自身及已完成定位的排队滚动事件。保留菜单内部滚动和 Escape 焦点恢复。

## 当前采购管理追加（2026-11-22，本地待统一验收）

先读 [DEL-045 采购收尾](../../deliverables/pjm/PURCHASE_CLOSEOUT_LOCAL_2026-11-22.md)：1–22 与 24 已实现；23/25 排除。辅料、供应商、采购仍是同一未提交累计迭代，不新开写入槽。当前本地运行包和 V105/V106 证据以 DEL-045 为准。

后端 `PurchaseManagementController` 承担 SQL 分页/保存去重/搜索选择/导出/批次/分页历史；`PurchaseCloseout` 管数量、留存图片和批次收货。`ProductPurchaseInventory` 是公开产品入库接口，新收货与库存同事务；旧产品收货不补账。档案停用不阻断原约定收货，但新增/增加数量继续验证有效关联。已有发货或收货后禁止编辑明细/删除；批次数量不可改，本轮不做退货纠错。

前端 `PurchasesView`、`PurchaseOrderDetailView` 和首页共用 `PurchaseReceiveFlow`；`purchasePending` 按用户隔离原请求恢复，不能对结果不明操作生成新请求。`PurchaseShipmentsDialog` 管多运单及分项数量；`PurchasePicker` 分页搜索；`PurchaseRelatedItem` 复用只读关联档案/库存。`purchaseAmounts` 保留四位单价，行金额精确舍入；`.purchase-ui` 是本模块样式边界。外链图只留 URL，受控图独立复制；新产品单位件，旧单位不偷偷换算。完整验收留到用户要求交接时。

## 当前供应商管理追加（2026-11-21，本地待统一验收）

先读 [DEL-044 供应商收尾](../../deliverables/pjm/SUPPLIER_CLOSEOUT_LOCAL_2026-11-21.md)，范围 1–20、排除 P3；沿用当前辅料累计分支和 Codex 写入权，未提交。前端 `SuppliersView` 接入服务端分页，`SupplierEditor` 保留原请求与冲突草稿；`SupplierDetailDialog` 是列表、产品和辅料共用只读入口，`SupplierRelations` 按业务权限与类型分页，删除检查也复用。

后端新增 `supplier/SupplierManagementController` `/manage` 接口与 V104 幂等表。旧 API 保留兼容，新增影响确认和原请求保护适用于新管理接口；历史电话/微信审计继续脱敏。`CatalogImageGateway.copyForSupplier` 独立复制受控图，不能共享来源资产。样式限定 `.supplier-ui`，备注展开而非撑高行。完整质量/回归在用户要求交接时执行；供应商阶段运行包和备份见 DEL-044，当前包已由 DEL-045 取代。

## 当前辅料管理增量（ERP-100，2026-11-21，本地待统一验收）

先读 [DEL-043 实施与待验记录](../../deliverables/pjm/ERP-100_MATERIAL_CLOSEOUT.md)。当前分支 `feature/ERP-100-material-closeout`，基线 `f87d7c98b9a32a1c73a4441abcfb8caad5f668d3`，用户批准 1–22、排除 23/24，Codex 独占写入，尚未提交。下方产品/样品增量已在该基线中，保留其技术地图，不继承历史未提交状态。

`MaterialsView` 按认证模式分流 `MaterialsManagement` 与保留的 `MaterialsMockView`。新接口集中在 `api/materialManagement.ts`、后端 `materialinventory/MaterialManagementController`，通过 `/manage/capabilities` 避免旧运行包误写。编辑器用聚合资料与单事务保存，不恢复逐个供应商/成本分步保存；原请求恢复按用户隔离。版本覆盖新管理接口，旧选择器兼容 API 仍保留。

`MaterialEditor/DetailDialog/InventoryDialog/SupplierDetail/Image` 使用 `.materials-ui` 紧凑样式；列表 SQL 分页及当前页余额/成本，供应商搜索和详情页签按需加载。`MaterialQuantity` 与前端 `ui/materialQuantity.ts` 明确测量单位四位/计数单位整数，包装换算使用精确字符串；基础单位使用后不得通过编辑或导入切换。

V102 增加版本与幂等记录，V103 回填权限依赖及既有删除能力；不要把依赖补全理解成授予库存出入库/成本修改权限。`SupplierAssignmentGateway`、`CatalogImageGateway` 是公开跨模块接口。`PurchasesView` 只接收人工可修改的安全库存差额，不含已排除的报价/自动采购建议。完整验证与具体运行包见实施记录，不能把局部用例通过视为发布验收。

用户最新协作规则：系统修改先本地累计，用户要求交接时统一验证；之后提交/合并/部署与发布结果由 PJM 处理，Codex 不轮询、不等待线上发布。本地持久服务可自主同步/重启，迁移前备份，保留业务数据和文件。

## 当前产品管理增量（2026-11-20，本地待验）

接手未提交工作时先读 [19 项实施记录](../../deliverables/pjm/PRODUCT_CLOSEOUT_LOCAL_2026-11-20.md)。不要仅按 main 推断本地行为：

- `product/ProductPageService` 与 `ProductPageController` 为产品主列表按父体 SQL 分页入口；页面返回全部子体及匹配 ID，父体库存不能只累计匹配子体。旧 `/skus` 仍兼容其他选择器调用。
- `product/ProductInventoryService` / `ProductInventoryController` 与 V99 管理整数件数、幂等请求和追加流水；不自动衔接旧采购/发货数据。列表 UI 与 `ProductInventoryDialog.vue` 使用 `api/productManagement.ts`。
- `ProductService.updateSku` 及对应 PUT 路由只保存目标子体。新增/复制子体仍走聚合保存；复制供应商、辅料和规格，不复制身份、库存或流水。
- `iam/PermissionCatalog` 运行时展开依赖，V98 回填已有角色并增加授权版本；产品只读依赖关联只读，维护依赖关联维护。库存入出库、产品删除依旧单独授权。
- `catalogdeletion/CatalogRestoreService` 和 `ProductRestoreDialog.vue` 查询/恢复逻辑删除资料；先父后子，客户商品不自动恢复。非零库存子体不能删除。
- 代码、迁移、用例已经维护；2026-11-20 21:40 本地故障修复已同步运行 JAR 并应用 V98/V99，针对性 8 个测试通过。性能和完整业务流程尚待交接验收，线上未更新。运行入口与故障证据见实施记录；不得再假定旧 JAR 提供新的分页接口。

### 同迭代 UI 追加入口

16 项 UI 优化已本地实现，详见上述实施记录末节。视觉样式集中于 `frontend/src/styles/productManagement.css`，作用域 `.product-ui`；`ProductUiState` 统一产品状态反馈，`ProductHistoryTable` 统一父/子体及兼容详情的前后值日志。`ProductForm.focusField` 从列表缺项入口定位字段，单个已存子体编辑使用父体摘要。库存表单新增预览和就地提示，但 API 与服务端记账规则不变；后续模型不要恢复满屏空库存窗口或单子体父体只读整栏。完整验证仍在迭代交接时进行。

## 当前样品管理增量（2026-11-21，本地待验）

接手先读 [17 项样品收尾记录](../../deliverables/pjm/SAMPLE_CLOSEOUT_LOCAL_2026-11-21.md)，范围明确排除 P3。样品列表不再逐行读取完整产品详情，`ProductLookup.samplePresentations` 批量提供当前关联信息；`CatalogImageGateway.copyForSample` 独立留存受控图片。样品名称/规格是登记资料，当前产品名称/状态独立展示，历史未留图记录明确标注。

V100 包含逻辑删除、恢复唯一约束、图片快照和幂等请求；V101 补 samples.read → products.read 及传递只读依赖。`SampleController` 提供版本能力探测、详情/分页历史、库位建议、重复记录定位、勾选读取和 CSV 导出。前端 `SamplesView`、`SampleDetailDialog`、`SampleLabelDialog` 使用样品命名空间 `sampleManagement.css`，待确认请求按登录用户隔离并保持原请求编号。不能移除旧后端写保护；先核实本地运行版本和迁移状态。本地是否同步以实施记录最新证据为准。

## 系统与业务地图

以下是代码定位地图，表示存在实现入口，不表示全系统每条流程都已完成生产验收。

前端相对根目录为 `frontend/src/`；后端模块相对根目录为 `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/`。

| 业务 | 主要前端入口 | 后端模块 |
| --- | --- | --- |
| 产品、SKU、辅料、成本、供应商 | `views/ProductsView.vue`、`ProductDetailView.vue`、`MaterialsView.vue`、`ProductCostsView.vue`、`SuppliersView.vue` | `product`、`materialinventory`、`supplier` |
| 客户资料、客户商品、订单、发票 | `views/CustomerManagementView.vue`、`CustomerOrdersView.vue`、`OrderInvoicesView.vue` | `customer` |
| 采购、收货、辅料流水 | `views/PurchasesView.vue`、`PurchaseOrderDetailView.vue`、`InventoryLedgerView.vue` | `purchase`、`materialinventory` |
| 首页、待发货、今日发货、发货统计 | `views/DashboardView.vue`、`DashboardMaintenanceView.vue`、`ShipmentStatisticsView.vue` | `dashboard` |
| 报关、货代文件、HS、标签 | `views/CustomsDocumentsView.vue`；`api/customsDocuments.ts`、`forwarders.ts`、`cartonLabels.ts` | `customs`、`forwarder`、`hs`、`cartonlabel` |
| 财务账单、工厂业务 | `views/FinanceBillsView.vue`、`FactoryExpensesView.vue`；`api/finance.ts`、`factory.ts` | `finance`、`factory` |
| 样品、新品开发、上架工作台 | `views/SamplesView.vue`、`DevelopmentWorkbenchView.vue`、`LaunchWorkbenchView.vue` | `sample`、`development`、`launch` |
| 候选池、产品监控、店铺上新、采集 | `views/CandidateWorkbenchView.vue`、`ProductMonitoringView.vue`、`WatchStoresView.vue` | `selection`、`monitoring`、`watch`、`collection` |
| 用户、角色、权限、审计 | `views/UsersView.vue`、`RolesView.vue`、`AuditView.vue`；`state/session.ts` | `iam` |
| 导入、受保护图片、对象存储、删除关联检查 | `views/ImportsView.vue`；`api/catalog.ts`、`components/AuthenticatedCatalogImage.vue` | `importexport`、`catalogmedia`、`objectstorage`、`catalogdeletion` |

完整页面与入口以 [router/index.ts](../../frontend/src/router/index.ts) 和 [config/navigation.ts](../../frontend/src/config/navigation.ts) 为准；菜单是否显示受权限影响，不能据菜单缺失断定功能未实现。角色和 capability 请核对 [capabilities.ts](../../frontend/src/auth/capabilities.ts)、session 及后端 IAM，不把早期“三角色”概括当成当前权限全集。

## 关键业务规则与近期变化

- 产品父体 / 子体提供内部主档和关联标识；客户商品维护客户独立的 SKU 编码，原客户产品编码仍为独立字段。产品界面不再要求人工填写内部编码。不要根据早期编码规范恢复旧字段。
- 报关资料的主要编辑入口已迁到客户商品，按商品独立维护；关联资料、历史快照和兼容字段不能因为界面迁移而直接删除。
- 财务账单主体、账户历史已增加客户关联。客户、商品、订单、发货、发票之间存在关联，不可把删除操作简化为任意删行。
- 产品图片使用受保护图片组件；有外部图片 URL 的路径需要分别排查。新优化包含可视区域懒加载、重复请求合并、会话隔离的短期内存缓存和上传优化。
- 业务时间显示统一北京时间；日期字段保留日历日期，时间戳提交仍采用明确的时区转换。历史采集计划的指定时区不可为统一显示而重排。
- UI 沿用紧凑导航、共享筛选/日期控件、TableViewport、ListPagination 和弹窗键盘导航；完整规则及后续修订见 [UI_STANDARD.md](../ui/UI_STANDARD.md)。

## 技术与数据路径

- 前端采用 Vue 3、TypeScript、Vite；共享壳层为 [AdminLayout.vue](../../frontend/src/layouts/AdminLayout.vue)，样式入口为 [main.css](../../frontend/src/styles/main.css)，API 封装在 `frontend/src/api/`。工具版本以 [package.json](../../frontend/package.json) 与锁文件为准。
- 后端为 Java 21、Spring Boot、Spring Modulith 模块化单体，使用 JDBC 和 Flyway。模块依赖应通过公开接口/事件，不引入对其他领域内部类型的依赖。版本见 [pom.xml](../../deliverables/backend/sprint-0/jiugeng-erp-backend/pom.xml)。
- 数据迁移既有 `src/main/resources/db/migration/` 的 SQL，也有 `src/main/java/db/migration/` 的 Java 迁移。仓库迁移文件存在不证明线上已执行；数据库 schema 版本需独立核实。不要修改已经发布的迁移来“修正历史”。
- `mock`、`test`、`mysql` 路径并存；`mockdata` 下的模拟控制器由 mock profile 激活。生产服务配置指定 mysql。不能把模拟数据或本地测试结果当成线上业务事实。
- [runtime.ts](../../frontend/src/config/runtime.ts) 要求配置 API 地址；开发认证默认 mock，生产默认 password。生产构建使用 `/api` 和 password，见 `frontend/.env.production`。开发时接入真实认证需显式核对模式，不把访问地址和认证模式混为一谈。
- 生产方案由 [infra/production](../../infra/production/README.md) 和 [Production 工作流](../../.github/workflows/production.yml) 定义：GitHub 构建，受限 SSH 部署，Ubuntu 上 systemd / Caddy / MySQL；图片和附件通过本地持久目录及对象存储实现。旧架构中的 Redis、MinIO、Compose 是历史规划/环境信息，不能未经配置和依赖核实就当作当前生产必需组件。
- 运行凭据、真实账户、业务数据和主机私有配置不纳入接手文档。只保留配置项名称和安全的代码路径，避免打印 `.env` 私有文件或配置目录内容。

## 验证入口

**验证节奏（用户约定，2026-11-20）：** 用户要求交接项目经理时，才结束一个小迭代并统一验证累计改动。实施期间默认不逐项运行完整测试、回归或多尺寸浏览器验收，仅在实际错误或关键行为不确定时做必要局部检查。记录“本地已修改，待迭代统一验证”及待验证清单；交接前执行受影响门禁，复用未被后续改动影响的有效结果。此约定不改变提交与发布须等待用户指令的边界。

以下命令在对应目录运行。安装依赖、构建和测试可能写文件，须遵守共享写入权，不在调研阶段自动执行。

| 场景 | 目录 | 命令 |
| --- | --- | --- |
| 前端完整门禁 | `frontend/` | `pnpm quality`（lint、Vitest、类型检查、构建） |
| 浏览器构建冒烟 | `frontend/` | `pnpm exec playwright test`（预先构建并安装所需浏览器） |
| 后端完整门禁 | 后端工程目录 | `./mvnw clean verify` |
| 导入契约 | `deliverables/backend/sprint-0/import-contract/tests/` | 依次执行 `npm ci --ignore-scripts`、`npm test`、`python3 validate_contract.py` |
| 发布工具改动 | 仓库根目录 | `python3 -m unittest discover -s scripts/production -p 'test_*.py'`；对改动 shell 执行 `bash -n` |
| 全部改动 | 仓库根目录 | `git diff --check`，审阅完整 diff 和 status |
| 仅文档改动 | 仓库根目录 | 检查新增/修改链接、代码路径、元数据、历史保留和证据一致性；无需运行应用完整门禁 |

Vitest 测试多数与源码同目录；浏览器冒烟在 `frontend/e2e/`，使用独立 4188 端口；后端测试在 `src/test/java/`。CI 的具体门禁见 [.github/workflows/ci.yml](../../.github/workflows/ci.yml)。本地持久服务沿用 `jiugeng-mvp` tmux 和既有配置，用户已授权开发期间自主同步、启动和重启，无需逐次确认。MySQL 数据在应用重启后保留；禁止把重启当作清库授权。涉及迁移先备份、保留旧运行包，重启后做必要健康与接口检查；纯文档维护无需重启。

## “合入了，但线上好像没生效”的只读排查

1. 找到具体功能提交，使用 `git merge-base --is-ancestor <功能SHA> <目标SHA>` 确认包含关系；退出码 0 才表示祖先关系成立。
2. 使用 `gh run list --workflow production.yml --limit 5 --json databaseId,headSha,status,conclusion,url`，再用 `gh run view <运行ID> --json jobs,headSha,url` 看实际 deploy 步骤。工作流整体显示成功但发布 job 被跳过，不证明已发布；手动重跑要看最终那次执行。
3. 核对用户实际访问的入口，读取该入口 `/version.json`，比较完整 SHA。不要仅检查本地 HEAD 或另一入口的版本；公网地址使用受控渠道获取，不在文档写入生产标识或凭据。
4. 如仍存疑，从该入口 `index.html` 指向的实际资源核对代码特征。版本文件代表前端发布版本，不能单独证明浏览器已加载新 bundle、所有后端实例一致或数据库已完成迁移。
5. 确认部署后再检查具体问题：浏览器旧页面、首次/重复请求、资源体积、接口耗时、错误码、缓存失效、代理/对象存储链路。记录实际测量，不能用“可能缓存”代替结论。

`release.py` 将完整 SHA 写入 `frontend/version.json` 并打包校验清单；`receive.sh` 检查健康和服务端前端版本。发布门禁包括仓库变量 `PRODUCTION_DEPLOY_ENABLED` 和服务器端开关；是否启用须现场核对。只读排查不授权修改门禁、重跑发布或重启线上服务。

发布恢复路径（2026-11-27补充）：主机接收脚本不随应用包自动更新，必须先经授权备份/安装并校验，再启用新版workflow。`staged_upload.py`与`upload_release.py`提供分块续传，网络上传与部署锁分离；安装及实测证据见状态报告。Production在上传前留存原包、摘要与provenance；网络失败使用`retry-deployment.yml`指定原Production run和完整SHA，复用已测试产物，禁止反复重跑历史Production全流程。重试核对当前main应用源码（允许纯文档变化），最终激活在锁内校验上传前的当前版本；确认丢失不自动重发激活，先核对线上版本。旧两参数deploy保留兼容，不具备新增防倒退条件。人工管理通道与受限发布通道职责不同；SSH agent无身份不等于没有已有受限部署配置，先检查项目受控本地配置的存在性，禁止输出私钥/环境值。详细协议、磁盘配额、主机安装顺序见[生产运维说明](../../infra/production/README.md)。

图片缓存案例（ERP-101 本地实现）：`utils/catalogImageCache.ts` 是会话隔离的 60 秒内存缓存，限制 32 MiB / 200 条；页面刷新清空。普通有效图片另有浏览器私有缓存，过期/刷新仍向服务端鉴权并用 ETag 校验，可返回 304；待绑定和敏感用途图片仍 no-store。应分别测量首次访问、内存命中、刷新后的 304 及来源更新；不能只看网络请求数量。`window.jiugengImageDiagnostics()` 与 `scripts/diagnostics/catalog-image-performance.js` 输出匿名耗时/大小，不输出图片地址或账号信息。

## 文档如何保持有效

| 发生的变化 | 必须同步的记录 |
| --- | --- |
| 功能或业务规则变化 | 对应任务记录；涉及 UI 则更新 UI 规范；状态报告记录影响和验证结果 |
| 模块、代码入口、运行方式变化 | 本指南；必要时更新架构/开发/运维文档并说明旧基线差异 |
| 合并或发布 | 状态报告写入完整 SHA、证据链接、核实时间和范围；不把测试通过当作发布 |
| 中断、换模型、尚有未完成工作 | [交接模板](../../templates/SESSION_HANDOFF_TEMPLATE.md)；状态报告指向具体交接文件 |
| 新增正式文档 | [总索引](../INDEX.md) 与 [交付物总账](../DELIVERABLE_REGISTER.md) |

每个任务的实施者负责在交接前更新记录，PJM 负责复核与验收。入口保持简短，版本事实集中到状态报告。旧报告归档；已批准的历史文档保留原文和审批状态，新发现的差异以带日期的说明补充。不得把历史报告中的未解决风险原样复制成今天仍然存在的故障。

这些规则依赖后续任务执行者遵守，目前没有新增定时自动维护或强制 CI 文档同步检查。


### 样品库位历史新规则（2026-11-24，本地 ERP-103 同迭代追加）

`sample/SampleController.recordLocationChange` 是样品记录的唯一写入口：仅库位实际修改时追加 `SAMPLE_UPDATE`，快照只有 `locationCode`。新增、复制、移除、恢复及其他字段不记入样品变更记录。前端 `sampleHistory.ts` 只解释库位；列表不展示来源/所属产品列，详情不展示来源标记，关联产品查看入口仍保留。

V108 是用户明确要求的一次性旧样品历史清理，限定共用 `audit_event` 的样品 BUSINESS 五类动作，不清空整个审计表。迁移前必须备份；本地已应用，生产未应用，PJM 发布时需审查清理范围并确认备份。旧历史无法通过回退 JAR 恢复，只能从迁移前备份恢复对应范围，不能整库覆盖后续业务。实施与验证证据见 [DEL-053](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md)。


### 供应商详情精简与旧记录清理（2026-11-24，本地同迭代）

供应商详情仅保留基础资料/关联业务；SupplierEditor 成功保存统一关闭，不再保存并继续；SupplierDeleteDialog 仅做删除及关联检查，停用走列表独立入口。删除菜单 Teleport 到 body，红字样式须覆盖该位置。

V109 用户授权一次性清除 SUPPLIER_CREATE/UPDATE/DELETE/ARCHIVED_LINK_REMOVE 的 BUSINESS 旧记录；不能仅按 resource_type SUPPLIER 清表，因为 `MATERIAL_SUPPLIERS_REPLACE` 辅料记录也使用该资源类型。后台未来操作审计与接口保留。本地已备份/应用，生产待 PJM 获授权后备份并迁移。详见 [DEL-053](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md)。


### SKU 编辑布局与库存原因选填（2026-11-24，本地同迭代）

单 SKU 编辑 `ProductForm` 多一个父体上下文，`productManagement.css` 用三行 grid 防止顶部被撑开；供应商维护链接使用同页路由保留 sessionStorage，既有离开路由的草稿保护仍有效。`ProductInventoryDialog` 隐藏新盘盈/盘亏入口，但 operations 字典/旧 pending 恢复保留；`ProductInventoryController/Service` 允许原因 null/空白并归一为空串，仍校验最多 500 字与请求重复一致性，无 schema 变更。当前本地运行包为 product-sku-fixes-20261124，证据见 [DEL-053](../../deliverables/pjm/ERP-103_CUSTOMS_FILES_LOCAL_2026-11-24.md)。


### 未保存确认入口（2026-11-24，本地 ERP-103 追加）

关闭草稿使用 `frontend/src/components/UnsavedChangesDialog.vue`（AccessDialog 已接入）。异步路由/刷新/返回保护通过 `frontend/src/state/uiConfirmation.ts` 的 `confirmAction(message, { unsaved: true, discardLabel })`，由 UiConfirmationHost 呈现同一组件；不用页面私有确认卡或自动按文本猜测类型。原表单保持挂载、Esc/继续不丢输入；结果不明的幂等 pending 请求仍按独立语义确认。本地未提交状态和局部验证见 DEL-053，完整门禁留交接。


### 辅料成本价简化（2026-11-25，本地待发布）

同迭代补充：MaterialManagementController.impact 不再因单纯价格记录禁删；MaterialService.delete 在真实业务引用检查后，通过 CostService.saveField 清除当前价格并追加审计，再删除主数据，全部同事务。历史核价数据无需迁移或手工先清价格；历史审计保留。采购图片生成位于 frontend/src/ui/purchaseImageExport.ts，备注来源为采购单 remark，随每条明细导出红色加粗文字。

用户确认官网 ERP-112 已停止编辑，授权合入当前本地迭代。MaterialEditor 通过聚合接口可选 `cost: { netPrice, version }` 保存；缺省表示保持原值，金额 null 表示清空。CostService.saveField/alignUnit 同步金额与单位、追加成本审计及辅料 MATERIAL_COST_UPDATE 历史，无成本查看权限时隐藏历史金额。原 material.costPrice 和旧请求哈希格式保留用于待确认请求重试；simpleCostVersion 能力标记避免新前端连接旧后端时丢价格。

基础单位锁定不再由 material_standard_cost 单独触发；库存、采购、产品用量及 sku_cost_version 引用仍保护单位。导入单位修正也同步成本单位，无新迁移。辅料保存复用 utils/requestId.ts 兼容 HTTP；其他页面直接 randomUUID 调用未在此轮扩展修复。运行包与检查见状态报告最新节。
