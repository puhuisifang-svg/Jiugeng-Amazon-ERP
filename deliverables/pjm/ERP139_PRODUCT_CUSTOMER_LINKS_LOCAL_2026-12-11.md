# ERP-139 产品关联客户：本地实现记录

## 范围与所有权

2026-12-11 PJM 分配 ERP-139，授予 Codex 本地独占写槽；分支 `feature/ERP-139-product-customer-links`，基线/HEAD `113376010b60720f648eef01a3a4145c5ee14277`。全部修改未提交，未授权发布。已核对本轮修改范围，无无关文件。

## 行为

- 产品新建、编辑及新增 SKU 的编辑区域增加“关联客户”页签，支持按名称搜索和逐 SKU 勾选。新 SKU 默认勾选可用的默认客户，可取消或增加其他客户。
- 历史 SKU 按非删除客户商品的真实关系回显，不凭默认客户补勾；停用客户商品仍显示已关联。已有关系锁定勾选，取消关联仍去客户商品管理，本轮不引入删除操作。
- 产品保存与所选客户商品创建在同一事务内完成；任一客户停用、权限不足或编码冲突则全部回滚。重复勾选/保存不重复创建；现有价格、状态和资料保持，新建价格为空、单位沿用“套”。
- 加载新建默认值时禁用保存，失败提示并可重试，保留已填写资料；异步参考数据本身不触发未保存提示，也不会掩盖用户的实际修改。
- 最小选择接口只返回客户名称、状态和关联；需 products.write。无 customers.read 时仅显示默认客户；新增其他客户商品需 customers.write，默认客户保持原有产品创建授权语义。

## 代码路径

后端相对于 `deliverables/backend/sprint-0/jiugeng-erp-backend/src/`：
- `main/java/com/jiugeng/erp/product/ProductController.java`：接收逐 SKU customerIds，创建/整表编辑/单 SKU 编辑统一发布事件。
- `main/java/com/jiugeng/erp/product/ProductService.java`：创建重载，原服务调用保留旧默认关联。
- `main/java/com/jiugeng/erp/product/ProductCustomerSelection.java`：公开同步事件，避免产品依赖客户内部实现。
- `main/java/com/jiugeng/erp/customer/DefaultCustomerProductRegistration.java`：锁定客户、去重、验证、创建和审计。
- `main/java/com/jiugeng/erp/customer/ProductCustomerLinks.java`：分页最小客户选项和当前 SKU 关联查询。
- `test/java/com/jiugeng/erp/product/ProductControllerTest.java`：关联创建、历史回显、软删除重建、权限、回滚及单 SKU 检查。

前端相对于 `frontend/src/`：`api/domain.ts`、`api/customers.ts`、`components/ProductForm.vue`、新增 `components/ProductCustomerPanel.vue` 和 `components/ProductCustomerLinks.test.ts`。

兼容语义：创建时 customerIds 缺省仍关联默认客户，空数组明确不关联；编辑缺省不调整关联，显式列表仅补建缺失关系。无数据库迁移，无生产配置改动，不批量修改历史资料。

## 定向验证

- 后端目录：`./mvnw -Dtest=ProductControllerTest,ApplicationModulesTest package`：26项通过，0失败/错误，打包成功；含模块边界验证。
- 测试用户辅助方法完善后：`./mvnw -Dtest=ProductControllerTest test`：25项通过，0失败/错误。前序失败均为新测试的权限角色夹具问题，修正后已通过。
- 前端目录：`pnpm exec vitest run src/components/ProductCustomerLinks.test.ts src/components/ProductForm.test.ts src/components/ProductFormProtection.test.ts`：3文件16项通过。前序新测试 RouterLink/原生dialog环境缺失已补齐。
- 前端目录：`pnpm exec vue-tsc --noEmit`：通过。
- 前端目录：`pnpm exec eslint src/components/ProductForm.vue src/components/ProductCustomerPanel.vue src/components/ProductCustomerLinks.test.ts src/api/customers.ts src/api/domain.ts --max-warnings=0`：通过。
- 根目录：`git diff --check`：通过。

## 本地运行及待办

使用既有 tmux `jiugeng-mvp`，后端运行包更新为 `.local/releases/backend/erp139-product-customer-links-20261211/backend.jar`。上一 ERP-138 包保留，原启动器副本保存在同目录 `previous-run-backend.sh`。保持 mysql profile、持久数据、上传文件、凭据及本地外部服务隔离配置。无迁移，无需应用新表结构。

直连 `http://127.0.0.1:8080/actuator/health` 返回 HTTP200/UP；`http://127.0.0.1:5173/` 返回 HTTP200。前端由原 Vite 服务读取本轮源码。

按用户验证节奏，完整 `./mvnw clean verify`、`pnpm quality` 和浏览器视口/实际交互验收留到本轮正式交接统一执行。本轮仅定向验证，不声称完整回归、业务验收、合并或部署。客户并发停用/重名编码冲突由保存事务反馈；真实环境批量建档需用户测试确认。
