# 需求变更同步检查清单（Feature Change Checklist）

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 每次提交前逐项核对。任何“是”的触发项都必须在同一提交里更新对应 `spec/` 文件；无法确认时以代码为准补齐 spec。规则来源见 [CONSTITUTION.md](../CONSTITUTION.md) 与 [spec/README.md](../README.md)。

## 1. 规格文档触发映射

- [ ] 新增/调整后端模块、依赖规则、槽位契约、装配方式、部署拓扑 → 更新 [01-architecture.md](../01-architecture.md)
- [ ] 新增/修改表、列、索引、Flyway 迁移、状态机、保留/清理策略 → 更新 [02-domain-data-model.md](../02-domain-data-model.md)
- [ ] 新增/修改 REST/SSE/OTLP 端点、请求/响应字段、分页、鉴权规则、错误码 → 更新 [03-api-spec.md](../03-api-spec.md)
- [ ] 新增/修改前端页面、导航、组件库导出、主题 token、交互流程 → 更新 [04-frontend-ux.md](../04-frontend-ux.md)
- [ ] 涉及 Agent 模板、技能模板、技能合并逻辑、会话绑定、市场页面 → 更新 [05-agents-skills-marketplace.md](../05-agents-skills-marketplace.md)
- [ ] 涉及插件 manifest、信任等级、运行时/环境变量注入、zip 安装/回滚、槽位绑定、SDK → 更新 [06-extensions-slots-sdk.md](../06-extensions-slots-sdk.md)
- [ ] 涉及 `@AuditAction`、审计字段/脱敏、Trace span/event、采样、保留、OTLP、Trace UI → 更新 [07-audit-and-tracing.md](../07-audit-and-tracing.md)
- [ ] 涉及认证/授权、密钥/加密、上传/解压校验、环境变量增删改 → 更新 [08-security-and-config.md](../08-security-and-config.md)（并保持 `.env.example` 只含占位）
- [ ] 涉及测试、CI、构建/部署/发布流程、版本策略 → 更新 [09-testing-and-delivery.md](../09-testing-and-delivery.md)
- [ ] 涉及质量目标、非功能需求、质量场景、约束、风险或技术债 → 更新 [10-quality-attributes.md](../10-quality-attributes.md)
- [ ] 新增能力或改变需求状态/验证方式 → 分配/更新 `REQ-<域>-<NN>` 并更新 [11-requirements-traceability.md](../11-requirements-traceability.md)
- [ ] 版本范围、候选需求、毕业标准变化 → 更新 [ROADMAP.md](../ROADMAP.md)
- [ ] 新增/修改术语 → 更新 [glossary.md](../glossary.md)
- [ ] 产品范围/角色/里程碑/系统上下文变化 → 更新 [00-product-overview.md](../00-product-overview.md)
- [ ] 工程原则变化 → 必须通过新 ADR 修订 [CONSTITUTION.md](../CONSTITUTION.md)（不得静默改）
- [ ] 对外可见的新增/变更/修复/安全事项 → 更新根 [CHANGELOG.md](../../CHANGELOG.md)（Keep a Changelog 分组与日期）
- [ ] 新增业界实践/参考资料/先例 → 更新 [REFERENCES.md](../REFERENCES.md)

## 2. 决策与过程

- [ ] 有架构/数据/协议/选型/UI 方向/策略取舍 → 按 [adr/_template.md](../adr/_template.md) 新增 `adr/ADR-XXXX-*.md` 并登记到 [adr/README.md](../adr/README.md) 与 [11-requirements-traceability.md](../11-requirements-traceability.md) 的 ADR 反查；推翻旧决策时新 ADR 写明 Supersedes
- [ ] 实现过程已追加到 [implementation-log.md](implementation-log.md)（日期、需求摘要、关键改动、验证、提交/决策链接）
- [ ] 架构/数据流/追踪流程变化 → 更新 `diagrams/*.svg` 并在 `MANIFEST.yaml` 登记
- [ ] 新增/删除文档、ADR、图或流程模板 → 更新 [MANIFEST.yaml](../MANIFEST.yaml) 与 [spec/README.md](../README.md) 导航
- [ ] 版本号变化时同步 `MANIFEST.yaml`、`spec/README.md` 文档头、各规格文档头与根 `README.md`

## 3. 代码配套（触类旁通）

- [ ] 新列表接口返回 `PageResult`，前端使用 `PagedTable` / 统一分页器
- [ ] 新写接口加 `@AuditAction` 中文描述，必要时调用 `AuditChanges` 与设置 `plugento.audit.targetId`
- [ ] 新敏感字段加入 `WebAuditSupport` 脱敏并对接口/日志隐藏；需要存储的密钥走 `SecretBox`
- [ ] 新迁移文件名 `V<14位时间戳>__desc.sql`，`MigrationVersionFormatTest` 通过
- [ ] 跨模块只 import `.api.` 包，`ModularityTest` 通过
- [ ] 新前端组件从 `@plugento/ui` 导出，颜色/圆角走 theme token，不直接依赖 antd
- [ ] 插件/扩展相关改动：manifest 校验、路径防逃逸、信任等级与确认策略保持有效
- [ ] 新环境变量同步 `application.yml`、[08-security-and-config.md](../08-security-and-config.md) 与根 `.env.example`

## 4. 验证

- [ ] 后端：`./scripts/test-db.sh mvn -B -pl plugento-app -am test`（或至少受影响的集成测试 + `ModularityTest` + `MigrationVersionFormatTest`）
- [ ] 前端改动：`cd frontend && pnpm -r build`
- [ ] SDK/插件脚本改动：TS 测试、Python `py_compile`、Java `javac` 检查
- [ ] 文档/规格改动：`python scripts/spec-check.py` 通过
- [ ] 部署相关：`mvn -B -DskipTests package` 成功、部署后健康检查与关键页面自测

## 5. 敏感信息与仓库卫生（公开仓库红线）

- [ ] 没有把真实服务器地址/端口、账号、密码、Token、API Key、私钥、数据库/Redis 连接串写入任何被 Git 跟踪的文件（含 `spec/`、`.agent/`、`CHANGELOG.md`、提交信息、PR 正文、截图）
- [ ] 没有提交 `.env*`（`.env.example` 除外）、`application-local.yml`、`.secrets/`、`backend/config/test-db.local.env`、`.openidea/`、`.openviking/`、`.codegraph/`、`.tmp-*`
- [ ] 对 `git diff --cached` 做敏感词/IP/连接串抽查；`spec-check.py` 敏感扫描通过
- [ ] 文档中的密钥只写环境变量名或占位符

## 6. 收尾

- [ ] 提交信息符合仓库风格（`feat:` / `fix:` / `docs:` / `style:` / `refactor:` / `chore:`）
- [ ] 按用户授权范围决定是否推送；不自行发版/打 tag/force push
- [ ] 推送后确认 GitHub Actions 三个 job（`backend`、`frontend`、`docs`）为绿色（或等待 CI 结果；可用时处理失败）
- [ ] 在 `implementation-log.md` 回填实际提交号与验证结果
