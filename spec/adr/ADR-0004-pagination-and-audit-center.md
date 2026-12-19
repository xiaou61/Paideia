# ADR-0004 · 统一分页与管理员操作审计中心

- 状态：Accepted
- 日期：2026-12-19
- 相关：[api/api.md](../api/api.md)、[frontend/ux.md](../frontend/ux.md)、[operations/audit-and-tracing.md](../operations/audit-and-tracing.md)

## 背景

用户强调所有列表页必须统一分页，并需要一个专门的管理员操作日志中心统一记录所有操作。早期审计只记录动作、路径、目标与结果，登录失败、refresh、logout 未入库，也没有请求参数与变更前后差异。

## 决策

1. **统一分页契约**：后端 `PageQuery(page,size)`（默认 1/10，size 最大 100）与 `PageResult<T>(items,total,page,size)`；所有列表接口分页。前端 `PagedTable` 固定默认每页 10、可选 10/20/50、总数与快速跳页；工作台会话列表独立分页器同规则。
2. **审计拦截**：`@AuditAction` 标注写接口，`AuditLogInterceptor.afterCompletion` 在请求结束后写 `audit_logs`；`AuditRequestCachingFilter` 对 JSON 请求缓存 64KB 以捕获请求体；写审计失败不影响业务。
3. **认证事件显式记录**：`AuthController` 手动记录 `auth.login/login.failed/refresh/refresh.failed/logout`（`workspace_id=0` 全局事件，管理端可见）。
4. **差异与脱敏**：`AuditChanges` ThreadLocal 捕获服务层 before/after，落 `changes_json`；`request_json` 与 `changes_json` 经 `WebAuditSupport` 递归脱敏并截断；新增迁移 `V20261219180000__audit_details.sql`。
5. **关联与界面**：`run.start` 用请求属性补 `targetId=runId`；管理端「操作日志」页统一 `PagedTable` + 筛选 + 详情抽屉（请求 JSON、变更 diff、错误、UA），并与运行追踪互链。

## 后果

- 正面：所有列表行为一致；审计覆盖登录/失败/刷新/退出及全部写操作，可追溯到参数与字段变化。
- 代价：每个新列表接口必须返回 `PageResult`；每个新写接口必须加 `@AuditAction` 并按需调用 `AuditChanges`；请求体缓存有 64KB 上限。
- 约束：审计表暂不自动清理；敏感字段新增时必须同步脱敏名单。

## 备选方案与否决原因

- 仅用 AOP 切面统一记录请求体：无法获得服务层 before/after；改为拦截器 + `AuditChanges` 组合。
- 审计异步写入：合规追溯要求更偏强一致，当前同步写入足够且失败不阻断业务。

## 参考

- 提交 `c800e477`、`de9690e1`
- `backend/plugento-web/src/main/java/io/github/xiaou61/plugento/web/AuditLogInterceptor.java`、`WebAuditSupport.java`
