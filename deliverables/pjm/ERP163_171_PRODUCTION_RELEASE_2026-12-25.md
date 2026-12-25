# ERP-163～171 生产发布回执（2026-12-25）

## 结果与版本

- 用户明确授权全量发布，PJM 接管；266 个文件与交接清单匹配，未遗漏新增文件。功能提交 `599199aac19133163883b08dce0a7b2822ade8f9`。
- [PR #65](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/65) 五项 CI 全部成功并受保护合并。线上应用 SHA：`e8dd7280d782892769d96df69468814caa30c9d4`。
- [精确候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51737791902) 回执候选匹配，`ok:true`、`issues:[]`。
- [Production 51738387018 attempt 1](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51738387018) completed/success；实际 `Deploy through restricted SSH command` success，2026-12-25 06:22:42～06:24:56 UTC（北京时间14:22:42～14:24:56），耗时134秒，非跳过。完整流程06:18:29～06:25:01 UTC，共392秒（6分32秒），不等于停机时间。
- PJM 独立带 no-cache 查询 [HTTPS版本](https://erp.jiugengerp.cn/version.json) 和 [IP版本](http://101.201.105.14:8081/version.json)，均HTTP200且完整 revision 等于上述应用SHA。

## 备份、迁移与结果报告

- deploy日志明确返回 `Database backup completed` 与目标SHA的 `Deployment verified`。发布后回执 `stage:postdeploy`、`ok:true`、`issues:[]`；11项主机检查全部true，包含 `backup_sql`、`backup_files`、健康、服务和迁移集合。
- 生产迁移清单包含完整130项（117 SQL＋13 Java），新增V119～V130全部在实际清单内；没有降库或清理历史数据。备份证明限于既有数据库及本地目录覆盖，不扩大为全OSS备份或已演练恢复。
- 快递100、Apify、amazon_public 均configured，文件／运行时匹配。未改托管配置、预算、开关、令牌或既有预留机制，未发起独立付费验证。
- 用户授权本轮全量发布，Codex 依据 ERP-165 r9/r11 的既有变更范围澄清交接措辞，保留候选的 STORE Apify 优先与鸥鹭补缺，未另改预算或生产开关。这是本次受托方对其交接表述的澄清，并非用户在发布过程中另发 STORE 确认。按原候选发布，没有为澄清改动代码。
- [Release result 51739252939](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51739252939) success，报告确认实际部署与双入口版本匹配。短信 `accepted` 仅表示供应商受理，不代表手机送达；没有人工重发。
- 上传83,727,131字节、80块、1次状态查询、0重试；传输79.537秒、客户端总耗时122.666秒，激活attempted/acknowledged均true。Maven及pnpm缓存均命中。
- 本地忽略目录 `.local/erp163171-release/production-receipts/` 留存部署回执，`final-result/` 留存最终结果报告。原包由Production artifact留存，不提交凭据、业务数据或运行包。

## 明确边界

- 鸥鹭独立密钥文件及账号绑定不属于既有三供应商检查，本轮未通过管理员通道独立核验，不能宣称已绑定；没有复制开发机密钥、凭据、额度、数据库或Codex配对。未配置允许启动但无法绑定，有效独立配置仍需安全管理通道核实。
- 没有额外真实订单写入、鸥鹭/Apify付费探针、生产Codex配对或实体打印验收。复杂HS查询与首页大规模数据性能、文件/OSS跨资源原子性不在本次发布健康证据范围内。
- 本次归档仅文档，不为文档main SHA重复部署或发送短信；本地持久服务及数据未更改。
