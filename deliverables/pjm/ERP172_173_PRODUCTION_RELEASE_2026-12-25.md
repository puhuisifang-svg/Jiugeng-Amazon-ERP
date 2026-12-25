# ERP-172/173 生产发布回执 · 2026-12-25

## 发布与核验

- 交接清单 SHA-256 `1f67888c3df71e3e4295e1499c688c581c36164bb8200620043484977778f633`，44 项（含 6 项新增）逐文件与暂存内容一致。候选 `af65f88c98159c36a4096b966e3286e5347ea722`，[精确预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744010724) 匹配、无问题；[五项 CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744011519) 均通过。[PR #68](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/68) 按保护合并，应用 SHA `a14c9dda21e898d67f53a0e0c3aa04a2c709f990`，合并树与候选一致。
- [Production 51744498713](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744498713) attempt 1 成功，北京时间 15:05:24–15:12:13，共 409 秒。[Deploy through restricted SSH command](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51744498713/job/159964620866#step:6:1) 实际执行成功，15:09:51–15:12:09，138 秒，非停机时长。80 块、1 次状态查询、0 重试，传输 86.955 秒，激活已确认。
- 部署日志确认 Database backup completed、Deployment verified 及目标 SHA。发布后 ok=true、issues 为空，11 项主机检查全通过，含数据库和本地开发目录文件备份、健康、服务及迁移。发布前后 130 项实际迁移清单完全一致。备份不代表全 OSS 备份或恢复演练。三项既有供应商配置检查通过，文件与运行值匹配，不涵盖鸥鹭绑定或图片存储。
- 无缓存 GET [HTTPS 版本](https://erp.jiugengerp.cn/version.json) 与 [IP 版本](http://101.201.105.14:8081/version.json)，均 HTTP 200，revision 与应用 SHA 一致。[Release result](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/51745396766) 为 verified、publicVerified=true；短信 accepted 仅表明供应商受理，非送达。脱敏工作流回执保留在本机忽略目录 `.local/erp172173-release/`。

## 只读验收与限制

- HTTPS 的[鸥鹭同步](https://erp.jiugengerp.cn/selection/oalur)、[系统额度设置](https://erp.jiugengerp.cn/system/oalur-quota) 均返回 200 且入口 HTML 匹配 Production。核对首页脚本、两页脚本、候选池、新品开发、私有预览共 6 个线上 JS 摘要均匹配。匿名 GET 状态和额度接口均返回 401。
- 核对该次运行前端产物 423 项文件。隔离 Chromium 1280×800、800×600、360×800，全部 API 合成拦截：两个入口均可打开配置弹窗，恢复状态禁止新建，候选卡片与详情复用预览，放大才读取原图。未生成密钥、绑定、换发令牌、调整额度、触发采集、付费同步或写入业务数据。
- PJM 无可用的已登录只读浏览器自动化通道。真实管理员入口未验证，候选及开发真实图片各 0 个测速样本，不能推算耗时或提速比例。未验证私有 OSS 读写及服务器首次初始化权限。后续由原授权浏览器只读复核；注意旧候选图片首次访问可按设计补齐私有存储。首次初始化及密钥单独备份由管理员另行决定。
