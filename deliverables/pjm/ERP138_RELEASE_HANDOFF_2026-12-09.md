# ERP-138 正式发布交接

- Owner：Codex 实施与统一验证；正式消息交接后 PJM 独占写槽。
- 状态：v1.0 / 待 PJM 复核、提交与发布；2026-12-09 14:26，Asia/Shanghai。
- 用户已明确授权“本轮修改统一测试通过后，提交远端 main，并部署线上”。PJM 负责提交、受保护合并、生产发布及最终回执；Codex 不追踪线上发布。

## 工作区与范围

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`。
- 分支：`fix/ERP-138-shipment-carton-labels`；基线及当前 HEAD：`2d8685bd59242963b564368839b23aebce9500cb`。
- 实施内容全部**未提交**，没有实施提交 SHA。当前变更均归属 ERP-138，无无关修改、无暂存文件。PJM 接手时须重新核对状态。
- 16 个应用文件指纹存于 Git 忽略的 `.local/qa/erp138/application-sha256.txt`，清单 SHA256：`d3103580133c1853c44a0e6614be8fc6beeec6b0a2c6517bf42c5c4af0de5ad8`。
- 需求与阶段实施见[本地记录](ERP138_LOCAL_2026-12-09.md)；本交接替代其中“等待用户授权／待统一验证”的阶段状态。

## 行为与改动

1. 首页今日发货、待发货同订单合并的计划日期垂直居中。
2. 新生成的逐发货外箱附件与单商品下载名为 `MM-dd-数量单位-产品名称-外箱标_100x100.pdf`。取计划日期和生成快照名称，处理非法字符及长文件名；多商品合并 PDF 保留批量命名。
3. 今日发货管理支持删除每个外箱附件，确认弹窗、防重复操作、权限及 ACTIVE 状态/完整归属检查、成功失败反馈和审计齐备。生成历史及私有存储对象保留，不清理底层存储。
4. 再次生成在事务中替换同一发货/客户商品的旧自动生成附件，保留手动上传文件和不可变导出历史。按确定性附件 ID 识别，旧请求重试不会把旧附件恢复。
5. 合同号优先带出当前客户订单的 `externalNumber`，旧记录兼容 `contractNumber`；不回退系统订单号，清理上次生成中与系统订单号相同的错误默认值，仍可手动修改。

应用文件（以下路径相对仓库）：

- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelFileName.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/cartonlabel/LabelTypes.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/OrderFulfillment.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/OrderFulfillmentService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentDocumentController.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/dashboard/ShipmentGeneratedDocuments.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/cartonlabel/LabelControllerTest.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/cartonlabel/LabelFileNameTest.java`
- `frontend/src/api/cartonLabels.ts`
- `frontend/src/api/dashboard.ts`
- `frontend/src/components/CartonLabelExport.test.ts`
- `frontend/src/components/CartonLabelExport.vue`
- `frontend/src/components/ShipmentFiles.test.ts`
- `frontend/src/components/ShipmentFiles.vue`
- `frontend/src/views/DashboardView.vue`

文档包括本交接、本地记录、`docs/04-engineering/PROJECT_HANDOVER.md`、`docs/08-project-management/STATUS_REPORT.md`、`docs/ui/UI_STANDARD.md` 和 `docs/DELIVERABLE_REGISTER.md`。

## 统一验证

2026-12-09 14:21–14:23 执行，全部进程 exit 0；之后仅清理临时 UI 页面并补充文档，应用文件未再修改。

| 工作目录 | 完整命令 | 结果 |
| --- | --- | --- |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `./mvnw clean verify` | 520 项：519 通过、0 失败、0 错误、1 跳过；BUILD SUCCESS，91 秒 |
| `frontend` | `pnpm quality` | ESLint、Vue/TS 类型、Vite 构建通过；191 文件、933 项测试通过 |
| 仓库根目录 | `git diff --check` | 通过 |

- 交接时 Python 逐一检查6份本轮文档的232个本地Markdown链接：0缺失；16项应用文件SHA256与测试完成时一致。最后重查分支/HEAD/status及本地健康通过。
- 唯一跳过是既有 `OssConnectivityTest` 外部 OSS 专用条件测试；没有额外写真实 OSS 或付费采集。前端仅有既有大 chunk 构建提示，不是构建失败。
- 回归覆盖：权限、非法归属/文件类型/发货状态、重复删除、删除后下载404、生成历史保留、重新生成替换内容、手动文件保留、旧请求不恢复旧附件、客户编号优先级及系统号清理、重复生成/不确定结果重试保护、文件名边界。
- Safari 本地真实组件、合成内存 API 验收：1280×800 今日发货三条同订单日期居中；800×600 待发货表格滚动可用；360×800 长外箱文件名和删除入口不重叠，确认弹窗可达，删除成功反馈且手动附件保留。1280×800 导出弹窗正确带出合成客户订单号，PDF 预览可读，确认生成后成功提示、附件立即更新且手动附件保留。
- 合成页不访问业务 API，不改业务数据。临时页面已从 frontend 移除，源文件和门禁日志保留于 Git 忽略的 `.local/qa/erp138/`；独立验收标签页已关闭。
- 本轮未重新验证 Chrome、实物打印、生产真实订单写入；前一迭代未变动的预览/打印链路证据见 [ERP-132～137 交接](ERP132_137_RELEASE_HANDOFF_2026-12-09.md)。不把合成组件验收扩大为业务验收。

## 服务、限制与发布要求

- 没有数据库迁移，迁移集合仍115；没有新增生产环境变量、权限、主机工具或供应商配置要求。保留既有 Apify 预算/public 来源及暂停语义。
- 本地 tmux `jiugeng-mvp` 保持运行，后端包 `.local/releases/backend/erp138-carton-replacement-20261209/backend.jar`，旧包和启动器副本保留；8080 health UP、5173 HTTP200。没有重建数据库或清理上传文件。
- 既存附件不批量重命名；旧自动附件在下次生成时替换。底层对象和历史 PDF 保留是既定边界。
- 合同字段仍沿用既有64字符限制，未扩大标签模板容量；超长客户订单号仍需手动缩短后预览。本轮没有扩大这一限制。
- 当前已实现、已本地测试；尚未提交/合并/部署，业务接受未核实。

## PJM 下一步

1. 接手独占写槽，重查 branch/status/HEAD 和16项应用指纹，检查完整 diff；将 ERP-138 应用与文档原子提交，遵循受保护 PR 合并至 main。
2. 对精确候选 SHA 执行已有 release preflight、Production，保留现有生产配置；遵循流水线门禁，不以本地测试代替 CI。
3. 确认实际 deploy 步骤不是 skipped，发布结果回执通过，目标 HTTPS ERP 域名及 IP:8081 `/version.json` 与发布应用 SHA 一致；不为最终文档归档 SHA 重复部署。
4. 给用户明确最终结果（应用 SHA、PR/workflow、两个入口版本及健康校验、短信受理状态或具体阻塞）；短信 accepted 只代表供应商受理。更新状态报告与接手记录。
5. Codex 在正式交接后释放写槽，不继续编辑、重启或轮询线上发布。PJM 如变更应用需重新判断受影响门禁。
