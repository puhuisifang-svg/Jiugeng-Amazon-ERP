# ERP-140 客户订单不含税单价：本地记录

PJM 已确认作为 ERP-139 同轮追加，Codex 独占写槽。分支 `feature/ERP-139-product-customer-links`，基线 `113376010b60720f648eef01a3a4145c5ee14277`。ERP-139 修改保留；本任务未提交/未发布，无无关改动。

## 修改

- `frontend/src/components/CustomerOrderEditor.vue`：原生 number 改为 decimal 键盘的文本金额输入，保留逐键输入的小数点；失焦/提交按字符串补足2位小数，避免浮点舍入。允许非负金额、最多8位整数和2位小数，无效输入明确提示、不截断。
- 客户商品带入的 `12.500000` 等数据库补零值规范为 `12.50`；缺价仍为空。历史订单有意义的高精度原价未变动时保留，不因编辑其他字段被舍入。
- `frontend/src/components/CustomerOrderEditor.test.ts`：补充小数连续输入、补零、金额计算、无效/超精度拦截、数据库补零和历史精度保持。
- 只读检查后端 `CustomerOrderTypes.LineInput` 原本允许6位小数，`CustomerOrderService` 使用 BigDecimal 计算并保存原明细JSON，金额按2位舍入；未发现整数截断。没有改后端契约、共享发票精度或数据库结构。

## 验证

在 frontend 目录执行：
- `pnpm exec vitest run src/components/CustomerOrderEditor.test.ts`：1文件10项通过。
- `pnpm exec eslint src/components/CustomerOrderEditor.vue src/components/CustomerOrderEditor.test.ts --max-warnings=0`：通过。
- `pnpm exec vue-tsc --noEmit`：通过。
根目录 `git diff --check`：通过。

本地原 Vite 服务读取新源码，不需重启后端，不修改本地/线上业务数据。尚未在用户报错的Windows浏览器实机复现原整数限制，不将原生number控件猜测描述为已确认根因；本轮通过金额输入方式规避并明确精度。完整门禁、浏览器交互/视口验收与 ERP-139 在用户正式交接时统一进行。
