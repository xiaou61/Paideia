# 术语表

| 术语 | 英文 / 标识 | 含义 |
| --- | --- | --- |
| 微内核 | Kernel | 只定义稳定契约、槽位注册、Run 状态机、ToolGateway、ModelGateway、审计/追踪编排，不依赖任何 builtin 实现 |
| 槽位 | Slot / SlotType | 14 个可替换能力接口：HARNESS、MCP_HOST、TOOL_PROVIDER、MODEL_PROVIDER、CONTEXT、CHANNEL、TRIGGER、EXECUTOR、FILE_STORAGE、POLICY、IDENTITY、EXTENSION_SOURCE、TELEMETRY、UI |
| 槽位绑定 | capability_bindings | 工作区级别把某个槽位指向某个已登记实现（`SlotRegistry` 当前实现 + DB 记录） |
| 扩展 | Extension | 内置扩展或本地/zip 插件；工具有 `plugin.json` 清单，插件进程实现 MCP stdio 或 HTTP |
| 插件 | Plugin | 通常指 `plugins/<id>/` 的第三方工具插件，kind=`tool-plugin`，通过 MCP 暴露工具 |
| 工具 | Tool | 插件/扩展暴露给模型的函数，名称统一为 `{extensionId}__{toolName}` |
| Agent | Agent Profile | 可配置的智能体：图标、名称、分类、系统提示词、模型 Profile、技能组合、默认/启停 |
| Agent 市场 | Agent Market | 管理端页签：工作区 Agent 卡片 + 内置 Agent 模板市场（可一键安装） |
| 技能 | Skill | Agent 可组合的提示词能力：插件内置技能（`skills/*.md`）或 DB 自定义技能；支持技能模板市场 |
| 技能组合 | skill_keys_json | Agent Profile 上绑定的技能 key 列表，运行时与本次临时选择的技能合并去重后注入系统提示词 |
| 会话 | Session | 用户与所选 Agent 的对话，按 workspace/user 隔离，支持统一分页 |
| 运行 | Run | 一次用户消息触发的 Agent 执行，状态 PENDING/RUNNING/WAITING_CONFIRMATION/COMPLETED/FAILED/CANCELLED |
| 步骤 / Span | RunStep / TraceSpan | Run 内的 LLM_CALL、TOOL_CALL、OTLP_SPAN 等过程单元，含耗时、状态、摘要 |
| 确认策略 | PolicyProvider | 判断工具调用是否需要人工确认；默认 trusted（builtin/verified 只读自动执行），另有严格策略 |
| 产出文件 | Artifact | 工具写入 `PLUGENTO_ARTIFACT_DIR` 并在结果中声明的文件，登记到 `files(kind=ARTIFACT)` |
| 运行底座 | Runtime Base / runtime_kind | AgentProfile 的执行底座选择：`NATIVE` 为 Plugento 内置 Harness；其他值为 `agent_runtimes.runtime_key`（如 `claude-code` / `codex` / `pi`），由外部 Agent 模块在 Docker 沙箱中执行 |
| 外部 Agent | External Agent | 运行底座非 `NATIVE` 的 Agent（如 Claude Code / Codex / Pi），经 `plugento-external-agent` 可选模块以 ACP + Docker 云端沙箱接入，不使用 14 槽位 |
| 连接器 / 底座配置 | agent_runtimes | 一条运行底座定义：`runtime_key`、ACP 启动命令、Docker 镜像、权限档、env/secretEnv、启停；模块开启时自动补齐 `claude-code`/`codex`/`pi` |
| 沙箱 | Sandbox（LOCAL / DOCKER） | 外部 Agent 执行环境：LOCAL 为受信任本机进程（最小环境变量 + 独立工作区），DOCKER 为隔离容器（只挂工作区、资源与权限限制） |
| ACP | Agent Client Protocol | 外部 Agent 与客户端之间的 JSON-RPC 2.0 stdio 协议（initialize / session/new / session/prompt / session/update / session/request_permission / session/cancel） |
| 操作审计 | Audit Log | `audit_logs` 记录登录/刷新/退出与所有带 `@AuditAction` 的管理写操作，含脱敏请求参数与 before/after 变更 |
| 运行追踪 | Run Tracing | `trace_runs/trace_spans/trace_events`，热路径异步入队、Redis Streams 消费、MySQL 追踪库批量写，支持采样、OTLP、7/30/90 保留 |
| OTLP | OpenTelemetry Protocol | 对外追踪接入协议：HTTP JSON、HTTP Protobuf（`POST /v1/traces`）与 gRPC（4317） |
| Trace ID / Span ID | trace_id / span_id | 一次 Run 的确定性 32 位 hex trace_id（runId 16 进制补零），16 位随机 span_id |
| 元仓库 | Meta-Repo / Spec Warehouse | `spec/` 目录，作为长期维护的设计/契约/决策/实现过程真源 |
| ADR | Architecture Decision Record | `spec/adr/` 下的一次架构决策记录 |
