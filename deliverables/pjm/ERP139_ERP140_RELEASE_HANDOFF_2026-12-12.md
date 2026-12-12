# ERP-139 / ERP-140 统一验证与发布交接

- 项目：九更亚马逊 ERP
- 状态：In Review；2026-12-12，Asia/Shanghai；待 PJM 独立复核
- 授权：用户本日要求统一测试通过后提交远端 main 并部署。正式交接消息发出后 Codex 释放独占写槽，由 PJM 负责提交、受保护合并、CI/CD、部署与最终回执；Codex 不追踪发布。

## 精确工作区

- 仓库：`/Users/thinkperfect/.openclaw/workspace-jiugeng_pjm/jiugeng-amazon-erp`
- 分支：`feature/ERP-139-product-customer-links`
- 基线 / HEAD：`113376010b60720f648eef01a3a4145c5ee14277`
- 实施提交：全部未提交。所有工作区变化属于 ERP-139、ERP-140 及本次验证/交接文档，没有无关变更，未暂存。
- 应用文件共 15 项，完整内容指纹：`.local/qa/erp139140/application-sha256.txt`；该清单自身 SHA256：`3036b62a2fd49f67e0575f7f67c233939ee9abd0dd7f47ab2fce15c27f940b33`。PJM 接管时需重新检查当前状态和指纹，不能依赖历史写槽。

## 完成内容

- ERP-139：新增产品及 SKU 的“关联客户”页签，新 SKU 默认勾选默认客户；历史按实际客户商品回显。已有关系锁定、保留价格和资料；新增关联随产品同一事务保存，失败回滚，重复保存不重复建档。最小查询仅返回选择需要的字段，并检查客户权限。加载失败保留表单并阻止提交，支持重试。
- ERP-140：新增客户订单不含税单价允许小数，输入时保留小数点，失焦/保存补足两位；拒绝负数和超出两位的新金额。历史未修改的有效高精度金额不强制舍入，数据库补零值正确回显。
- 本轮统一检查补齐两项旧测试的客户关联接口模拟；浏览器检查后修正“搜索客户”标签窄列折行。
- 无数据库迁移、生产配置、CI/CD 或凭据变更。无需改变已有监控预算及供应商配置。
- 详细本地实现：[ERP-139](ERP139_PRODUCT_CUSTOMER_LINKS_LOCAL_2026-12-11.md)、[ERP-140](ERP140_ORDER_UNIT_PRICE_LOCAL_2026-12-11.md)。

## 应用文件清单

- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/DefaultCustomerProductRegistration.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/customer/ProductCustomerLinks.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductController.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductCustomerSelection.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/product/ProductService.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/product/ProductControllerTest.java`
- `frontend/src/api/customers.ts`
- `frontend/src/api/domain.ts`
- `frontend/src/components/CustomerOrderEditor.test.ts`
- `frontend/src/components/CustomerOrderEditor.vue`
- `frontend/src/components/ProductCustomerLinks.test.ts`
- `frontend/src/components/ProductCustomerPanel.vue`
- `frontend/src/components/ProductForm.vue`
- `frontend/src/components/ProductSupplierFilter.test.ts`
- `frontend/src/views/ProductsView.test.ts`

文档：`docs/ui/UI_STANDARD.md`、`docs/04-engineering/PROJECT_HANDOVER.md`、`docs/08-project-management/STATUS_REPORT.md`、`docs/DELIVERABLE_REGISTER.md`，及上述两份本地记录、本交接文档。

## 统一验证证据

执行日期均为 2026-12-12；证据保存在 Git 忽略目录 `.local/qa/erp139140/`，没有生产数据或凭据。

| 工作目录 | 命令 | 结果 |
| --- | --- | --- |
| `deliverables/backend/sprint-0/jiugeng-erp-backend` | `./mvnw clean verify` | BUILD SUCCESS；523项，522通过，1项既有外部OSS条件跳过，0失败/错误；含模块边界检查 |
| `frontend` | `pnpm quality` | lint、类型、192文件940项测试、构建全部通过 |
| `frontend` | `pnpm exec eslint src/components/ProductCustomerPanel.vue --max-warnings=0` | 最后标签布局微调后通过 |
| `frontend` | `pnpm exec vitest run src/components/ProductCustomerLinks.test.ts` | 最后布局微调后5项通过 |
| `frontend` | `pnpm build` | 最后布局微调后通过；包含类型检查 |
| 仓库根 | `node .local/qa/erp139140/browser.mjs` | Chromium真实组件+合成数据，1280×800、800×600、360×800共9项通过 |
| 仓库根 | `git diff --check` | 通过 |

完整前端检查初次有2项失败，均为旧测试缺少新接口模拟；补齐后完整940项通过。最终只调整标签不换行布局，复用完整门禁，补跑该组件lint/5项测试/类型与构建/9项浏览器场景。后端代码未在完整门禁后变化。

浏览器验证覆盖默认勾选、切换客户并提交、历史关联锁定、12.50逐键输入及提交、窄屏横向滚动和按钮可达性；没有真实业务写入。截图、`browser-results.json`、`browser.mjs`及`qa.html`均保留在本地证据目录。临时 `frontend/erp139140-qa.html` 已删除；复验时将证据目录qa.html暂时复制至此前端路径，运行后删除。

原始日志：`backend-verify.log`、`frontend-quality.log`、`frontend-final-build.log`。跳过项为既有 `OssConnectivityTest`；没有执行外部OSS专用写探针。构建保留既有PDF大分块警告。Safari、Windows实机、实物打印不在本轮验证内。

## 发布与下一步

- 实现和本地统一验证：完成；提交/合并/部署/业务验收：尚未核实，不能据此声称已上线。
- 本地 `jiugeng-mvp` 持久服务继续运行，本轮验证不重启、不清库，既有数据库、上传文件、配置和运行包保留。
- PJM：核对指纹和最终差异，提交本轮文件，按现有受保护流程合入 main；发布预检与生产实际 deploy 步骤必须成功，分别核对目标站点与受控备用入口 `/version.json` 的预期应用 SHA，再给用户最终回执。短信只按已有成功发布流程发送，不人工重复发送。
- 无未解决的本轮测试失败；历史客户关联为增量操作，删除仍在客户商品管理中完成。本轮没有进行历史数据清理。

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

