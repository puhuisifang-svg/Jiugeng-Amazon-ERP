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

# ERP-126 供应商配置契约与发布前置检查

## 归属和范围

用户要求解决重复配置阻塞。PJM于2026-12-08指派ERP-126，创建 `feature/ERP-126-provider-config-contract`，基线 `b5dba64a4a44c4bb22c6db00ad72f9137c098b9c`，授予Codex独占本地写槽；基线为当前发布候选上追加配置回执，PJM明确允许以此干净基线开发。实施阶段不并入ERP-122/125当前发布；现用户已明确授权ERP-126上线，由PJM接管提交/合并/部署，Codex协助前置主机工具安装。全部改动未提交，无其他任务脏文件。本地服务未重启。

## 问题与实现

现有预检已经在构建前运行，但契约只覆盖工具/主机/备份/迁移；配置存在性未被覆盖，旧的绿色预检不能证明新供应商已配置。

实施计划及结果：
1. 将版本所需供应商配置声明加入构建包和候选SHA契约。`infra/production/provider-requirements.json`不含凭据；schema 2要求有效policy，候选通过git对象读取，不执行候选代码。
2. 固定主机探针读取私有env文件和服务进程。新增`provider_config.py`，状态只含字段校验结果、布尔比较及开关状态；拒绝缺项、占位符、重复/非法语法、超预算值、非私有文件、Spring/JVM覆盖或拼错的供应商变量。不输出值、前缀或凭据哈希，不调用外部API。
3. 构建前检查将要加载的文件，激活前沿用锁内检查，发布后比较实际进程加载值。错误一次列出字段及处理建议；预期禁用为pending_activation，不能被宣称已启用。最终发布回执保留这个区别。

主机变更为10个HOST_FILES（新增provider_config.py，修改deploy_contract.py/host_checks.py）；需要未来授权发布时由PJM先完成受控安装及精确候选预检。当前线上九工具未触碰。旧main候选读取器不会读取新policy，首次升级必须用审定本地新CLI核验，不能用旧绿色回执覆盖新能力；之后由main流程自动读取。首次升级顺序及错误码见[生产说明](../../infra/production/README.md#erp-126-provider-configuration-contract)。

文件：`scripts/production/provider_config.py`、`deploy_contract.py`、`candidate_contract.py`、`host_checks.py`、`release_control.py`、`release_result.py`、`test_provider_config.py`、`test_release_efficiency.py`；`infra/production/provider-requirements.json`及README；本记录、STATUS_REPORT、PROJECT_HANDOVER。

## 局部验证

均在仓库根目录，未访问生产/付费API：

- `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts/production -p 'test_provider_config.py' -v`：9项通过。后续收紧错误状态后以相同命令（不带-v）重跑9项通过。
- `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts/production -p 'test_release_checks.py' -v`：18项通过，包含存储覆盖、备份、安装失败回滚、锁前置、受限SSH、短信隔离及主机检查回归。
- `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts/production -p 'test_release_efficiency.py' -v`：原13项通过；新增发布成功但供应商待启用及异常回执用例后，不带-v重跑14项通过。
- `git diff --check`及本次新增文档相对链接路径检查：通过。

合计41项受影响工具测试通过。未改应用代码或工作流；未执行前后端全量门禁、全体工具回归或生产预检，用户正式交接时按累计改动统一验证。以上不代表已合并、部署或业务验收。

## 边界及待办

- 当前Apify policy是staged：必须有完整配置，但允许关闭；要求持续启用时，需PJM在迁移/预算切换完成后审定改为enabled。不能在部署脚本里偷偷开启付费运行。
- 探针证明配置格式、安全范围和服务加载一致，不证明凭据未过期、第三方服务可达或真实业务返回成功；付费验收仍须走已有台账，不可绕过预算。
- 最大每日US$1、商品US$0.03、店铺US$0.50及3页按现有授权限制；未来扩大需单独授权和规则审查。
- 新供应商属性必须同步registry/policy/example/绑定测试/运维说明；当前两家属性有CI覆盖清单测试。新第三方接入仍需评审，并非自动发现所有业务依赖。
- 不扩大SSH、不清理业务数据、不更改本地和线上开关；PJM负责当前发布及其后Apify启用闭环，本ERP-126需另外获得发布指令。

## 正式发布交接（2026-12-08）

用户明确授权“安排上线，阿里云控制台已打开”。累计全工具门禁：仓库根目录 `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts/production -p 'test_*.py'`，62项通过；日志中的Transfer interrupted为故障注入测试，不是线上失败。`for script in scripts/production/*.sh; do bash -n "$script" || exit; done`、`actionlint`、`git diff --check`通过。应用、依赖和工作流未改，前后端应用门禁沿用ERP-122/125已有证据，不重复本地运行。

当前仍未提交；13个改动/新增文件均属ERP-126，无其他任务改动。PJM收到正式交接后接管本地提交及精确候选审查；主机工具安装另行授予独占槽，必须完成备份、安装哈希校验和新CLI精确候选预检后才可合并。当前不声明已安装/部署，Apify是否启用须由PJM核实当前发布及V115后另行闭环。
