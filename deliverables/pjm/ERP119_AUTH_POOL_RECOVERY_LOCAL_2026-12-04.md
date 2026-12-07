# ERP-119：线上连接池恢复与本地鉴权修复

- Owner：PJM；当前实施者：Codex。2026-12-04，Asia/Shanghai。
- 状态：线上临时缓解已验证；本地代码及定向测试完成，未提交、未发布，待 PJM 复核。
- 授权：用户要求“先解决线上问题，再本地修改代码”。PJM 明确委托一次受控扩池/重启，暂停并行操作，并授予独占写槽。未授权本次新代码发布。

## 工作区与隔离

- 仓库：`jiugeng-amazon-erp`，分支 `fix/ERP-119-auth-pool-exhaustion`。
- 基线及 HEAD：`d352a902667f2970bb9e50668075ab02322d734e`，与本次核验的线上代码一致。
- PJM 已将原事故文档提交 `6a760b5acbccd283f54a9b8ee290864a7d688c3e`，保留在 ERP-117 分支。此修复分支不包含 ERP-117/118。
- 本轮修改仅鉴权仓库、其回归测试、本记录及状态/接手/索引文档。代码未提交。接手必须重新核对分支、HEAD、工作区及写槽。

## 线上恢复证据

1. 云助手预检 `t-bj0751pz3jnj1mo`：MySQL `max_connections=40`、当前连接 6；运行时连接池上限 5、最小空闲 1。服务活动、版本一致；未发现部署进程。
2. 云助手恢复 `t-bj0751q47s0xjpc`：以非阻塞 `flock` 获取 `/run/lock/jiugeng-deploy.lock`，避免并行部署；核对版本与数据库余量，备份配置并保留权限，仅将 `DATABASE_POOL_MAX_SIZE=5` 改为 `20`，执行一次 `systemctl restart jiugeng`。预设健康失败恢复原配置并重启，实际未触发回退。
3. 15:01:18 开始，26 秒完成，健康 `UP`，进程实际池上限 20，应用 release 未变。备份保留于服务器 `/etc/jiugeng/backend.env.erp119-20261204T070118Z.bak`，本文不记录其内容。
4. 已登录 Safari 首页两次刷新：4 条待发货图片均恢复，图片预览可显示；文件列表不再加载失败，相关接口观察约 0.6–1.5 秒。当前各栏返回“未上传”，因此未验证真实文件下载，不据此断言存储数据完整性。
5. 云助手复查 `t-bj0751qcbgglf5s`，15:03:50：自重启以来连接池超时 0、`SQLTransientConnectionException` 0；数据库连接 12、运行 2、最大连接错误 0。`/actuator/health` 为 `UP`，`https://erp.jiugengerp.cn/version.json` 返回 `d352a902667f2970bb9e50668075ab02322d734e`。

本次是配置缓解，不是新应用发布。没有修改业务数据、官网、数据库上限或存储配置。观察窗口有限，扩池不能消除根因。

## 根因与本地修改

`IamRepository.findActiveSession` 原先在 JDBC RowMapper 尚持有会话查询连接时调用 `roles.capabilities`，权限查询再借连接。多个请求占满池后相互等待，最终约 10 秒超时，影响图片、文件列表等所有需鉴权的接口。

修改为先完成会话结果映射与 JDBC 资源释放，再查询当前角色权限构建 Principal。保持原会话有效期、撤销、账号禁用/锁定/删除条件；每次请求重新计算权限，无新增权限缓存，无迁移。

文件：
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/main/java/com/jiugeng/erp/iam/IamRepository.java`
- `deliverables/backend/sprint-0/jiugeng-erp-backend/src/test/java/com/jiugeng/erp/iam/IamSessionPoolTest.java`

## 验证

工作目录均为 `deliverables/backend/sprint-0/jiugeng-erp-backend`，Java 21，隔离 H2 临时库及真实迁移，不使用业务数据库。

- 原代码：`./mvnw -q -Dtest=IamSessionPoolTest#authenticatesWithOneConnection test` 确认在鉴权调用处出现 `CannotGetJdbcConnection` / `SQLTransientConnectionException`（单连接池）。测试夹具最初也限制了 Flyway 连接，已改为独立迁移连接后再复现，不能将夹具失败算作根因证据。
- 修复后首次未清理构建运行 34 项，33 通过、1 角色权限迁移断言失败。查明 `target/classes` 残留其他分支 V112/V113 迁移，未修改业务断言规避。
- `./mvnw -q -Dtest=IamSessionPoolTest,IamControllerTest,RoleControllerTest,PresetRoleControllerTest clean test`：34 项全部通过，0 失败/错误/跳过。
- 新增 5 项覆盖：单连接池鉴权；池大小 1 和 5、20 并发各循环 5 次（各 100 次鉴权）；未知/过期/撤销会话及不可用账号；权限撤销、重新授予、角色禁用/删除实时生效，强制改密标记保留。并发结束后借出连接和等待线程均为 0。
- `git diff --check` 通过；本记录及状态/接手/索引链接路径检查通过。
- 当前尚未到用户要求发布交接的统一门禁节点，未执行全量 `./mvnw clean verify`，未进行线上压力测试。无前端改动，不重复前端门禁。

## 后续及边界

- 新代码尚未合并或上线；线上仍依赖池上限 20 的临时缓解。发布前需完整后端门禁、PJM 代码复核及用户发布指令。
- 未替换本地持久运行包或重启本地业务服务，避免将此线上基线覆盖本地 ERP-117/118 运行环境；本轮测试为独立进程，均已退出。
- 其他模块 RowMapper 内嵌查询、文件下载期间持有连接、首页请求数量可另行审查；本修复仅处理已证实的全局鉴权根因。
- 历史个别 404 不与此次连接超时混同；没有为本任务删除/修改业务记录。
- PJM 后续整合时须保留 ERP-117/118 分支及其事故归档，避免把旧状态报告覆盖回新版本；本分支的文档仅追加本次事实。
