# ERP-156 发布证据

## 已完成

- 用户授权本轮部署线上；PJM 接管独占槽，核对16项文件（含两个新文件）与远端基线一致，没有遗漏或无关变更。
- 实施提交：`d26b41f3ead29d0f356d477a3cecfbc8b02a3bf7`。
- [PR #62](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/pull/62) 按五项必需检查合入，应用SHA：`b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。
- [PR CI](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/50097807653)及[候选预检](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/50097805571)成功。预检输入与回执revision精确匹配实施提交，ok=true、issues=[]。
- [Production 50098848117](https://github.com/puhuisifang-svg/Jiugeng-Amazon-ERP/actions/runs/50098848117)，attempt 1，completed/success。实际Deploy through restricted SSH command成功，未跳过；数据库备份完成，Deployment verified。

## 时间与传输

- 工作流 UTC 2026-12-17 16:17:20–16:23:22，即北京时间2026-12-18 00:17:20–00:23:22，共6分02秒。
- 实际deploy UTC 16:21:12–16:23:19，即北京时间00:21:12–00:23:19，共2分07秒。
- 完整上传83,179,224字节；80块，1次状态查询，0重试。transferSeconds=72.735、elapsedSeconds=113.589。activationAttempted及activationAcknowledged均true。

## 独立核验

- PJM下载 `release-checks-50098848117-1`，留在忽略目录 `.local/erp156-release/production/`；result.json为postdeploy、ok=true、issues=[]，host revision匹配目标。
- 11项host checks全部true，包括备份文件/SQL、健康、服务、前后端版本、锁与迁移；迁移集合118项包含V117/V118，本轮无新增迁移。三供应商configured，fileSafe/sourcesSafe及全部runtimeMatches为true。
- 使用Python urllib携带Cache-Control:no-cache与独立查询参数读取 `https://erp.jiugengerp.cn/version.json`、`http://101.201.105.14:8081/version.json`，均HTTP200，revision均为 `b958a4c2d71b46c47ba3c7c30ebd12b1e4023d66`。
- 短信回执status=accepted，仅表示供应商受理，未证明手机送达；未人工重复发送。
- 本轮未修改监控预算、采集来源、主机配置、后端或数据。原包由Production留存在私有artifact，不使用本地运行包发布。

## 验证与边界

- 复用未改变代码的本地门禁：pnpm quality（199文件1082测试、lint/types/build）、Playwright 22项及三视口15组合成场景；首页和管理页相同数据PNG逐字节一致。
- Production完整应用门禁通过，后端553项、0失败/错误、1项既有外部OSS探测条件跳过。未因本次仅前端变更而跳过正式流水线。
- 未另行执行真实订单写入、外部图片存储业务验收；复杂装箱表述和数值冲突不自动改写，原始数据与富文本保持。
- 本次归档仅文档，不触发新Production，不以归档main SHA代替实际线上应用SHA。本地服务、数据库、上传文件和采集隔离保持不变。

参见[状态报告](../../docs/08-project-management/STATUS_REPORT.md)与[接手指南](../../docs/04-engineering/PROJECT_HANDOVER.md)。
