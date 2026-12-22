# ERP-157–162 生产发布证据（2026-12-22，PJM）

## 提交与保护门禁

- 用户授权本轮提交、合入远端 main 并部署。PJM 独占共享工作区；未委派其他写入者，未重启本地服务。
- 基线：`b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`；44 个授权路径（38 修改、6 新增）均已纳入，无 `.local`、日志包或无关文件。
- 完整功能提交：`678cece0b1258d1978c08f1b4d89f59090cd9dcc`。
- [发布 PR #64](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/64) 按保护合并，应用 main SHA：`1caa133aa5d6b6879f82f21c6118ff158ea7ab63`。未 force push、绕过保护或添加 Co-authored-by。
- [候选 preflight](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51001607628) 从可信 main 运行，输入及回执 revision 精确匹配功能提交，`ok=true`、`issues=[]`。
- [PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51001608815) 五项必需检查全部成功后才合并；[应用 main CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51002233874) 全部成功。

## 功能与验证

- PDF 默认零附加边距、拆分选页与原页/原图保真；客户信息及客户商品 UI；报关父体选品、正文滚动、数字输入和分项校验；HS+品名历史核对；首页晨光双栏与移除顶部刷新按钮。
- 前后端同批发布，无数据库迁移、依赖、导入契约或部署配置变更。
- 复用交接时有效本地门禁：前端 `pnpm quality` 199 文件 / 1112 测试；后端 `./mvnw clean verify` 556 总、555 通过、1 OSS 条件跳过；Playwright 28 通过。1280×800、800×600、360×800 首页与发货合成回归通过，PDF 合成条码 92 次解码匹配。
- Production 独立执行完整门禁：前端同为 199 文件 / 1112 测试、Playwright 28；后端 556 总、0 失败、0 错误、1 OSS 条件跳过；部署工具、秘密扫描及导入契约检查通过。纯文档归档不重跑本地应用门禁。

## 实际部署与耗时

- [Production 51002234250](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51002234250)，attempt 1，completed/success。preflight、backend、frontend、checks、release 均成功。
- 同 run/attempt 前后端产物验证后组装；完整测试发布包在上传前保留。实际 `Deploy through restricted SSH command` success，非 skipped；日志确认备份完成及 Deployment verified。无重试、无恢复流程或重复激活。
- UTC 07:38:51–07:44:51（北京时间 15:38:51–15:44:51），完整流水线 360 秒（6 分钟）；实际 deploy UTC 07:42:35–07:44:48（北京时间 15:42:35–15:44:48），133 秒（2 分 13 秒）。这些不是停机时长。
- 上传确认 83,200,219 字节，80 块、1 次状态查询、0 重试。传输 80.257 秒、上传客户端总耗时 120.677 秒；activationAttempted / activationAcknowledged 均 true。

## 回执与独立线上核验

- `release-checks-51002234250-1` 的 result.json 为 postdeploy，revision 匹配应用 SHA，`ok=true`、`issues=[]`，host revision 同样匹配。11 项主机检查全部 true，涵盖健康、服务、前后端版本、SQL/文件备份、锁和迁移等。
- 使用候选读取器生成该应用 SHA 的 requirements，逐集合比较实际迁移身份：118 项完全相同，无新增迁移；正常 Flyway 启动校验保留。
- kuaidi100、apify、amazon_public 均 configured；fileSafe / sourcesSafe 及全部 runtimeMatches 为 true。未改监控预算、凭据、采集配置、主机工具、部署锁、备份或续传策略。未发起额外付费探测。
- PJM 独立禁止重定向，携带 no-cache 与唯一查询参数请求 [HTTPS version.json](https://erp.jiugengerp.cn/version.json) 及 [IP version.json](http://101.201.105.14:8081/version.json)，两者 HTTP 200，revision 均为 `1caa133aa5d6b6879f82f21c6118ff158ea7ab63`。
- SMS 回执 `accepted`：仅供应商受理，不代表手机送达；未手工重发，未归档业务标识。
- [独立 Release result](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51003233974) 成功，报告 deployment=verified、publicVerified=true、sms=accepted、elapsedSeconds=360。

## 文档归档与剩余边界

- 保留 [旧归档 PR #63](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/63) 的 ERP-156 完整证据，在原分支合入当前 main 并解决两份文档的历史段落冲突；该 PR 同时归档本次发布。相对应用 main 仅文档变更，不为最终文档 SHA 重复部署。
- 未执行真实业务单据写入或外部存储业务验收；实体打印机、扫码枪、真实数据规模下 HS 查询耗时及用户业务接受仍待相应场景确认。保留 PDF 大分块提示。供应商配置有效不等于真实外部业务结果或短信送达。
- 回执与元数据只保留于被忽略的 `.local/erp162-pjm-release/`，不将原始日志、凭据、运行配置或业务数据纳入 Git。

参见[状态报告](../../docs/08-project-management/STATUS_REPORT.md)和[接手指南](../../docs/04-engineering/PROJECT_HANDOVER.md)。
