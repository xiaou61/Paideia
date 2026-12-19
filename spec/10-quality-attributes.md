# 10 · 质量属性、约束与风险

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 对应 arc42 第 1/2/10/11 节：质量目标、外部约束、质量需求与风险/技术债。架构结构见 [01-architecture.md](01-architecture.md)，测试交付见 [09-testing-and-delivery.md](09-testing-and-delivery.md)。

## 1. 质量目标（Top 5）

| 优先级 | 质量属性 | 目标 | 验证方式 | 当前状态（rc.1） |
| --- | --- | --- | --- | --- |
| 1 | 可插拔性 / 可修改性 | 14 个槽位可替换；新增工具插件不改内核；跨模块依赖受控 | `ModularityTest`、槽位绑定与 `SlotRegistry`、插件集成测试 | 已实现；插件为 MCP stdio/HTTP，非内置槽位扩展需走 SDK |
| 2 | 安全性 | 公开仓库零敏感信息；凭据加密存储与脱敏；第三方插件默认需确认 | `spec-check` 敏感扫描、`AdminApiIntegrationTest`、`CommunityPluginTrustTest` | 已实现；子进程继承宿主环境为已知待改进项 |
| 3 | 可审计 / 可观测 | 所有写操作与认证事件可追溯；Run 轨迹异步记录不阻塞主流程 | 审计集成测试、`TraceIntegrationTest`、`TraceGrpcIntegrationTest`、生产 smoke | 已实现；压测/SLO 与指标系统未建立 |
| 4 | 易用性 / 可理解性 | 白蓝简约企业 UI；管理端分组清晰、列表统一分页；中文提示 | 前端构建 + 部署后浏览器自测 | 已实现；缺前端自动化 E2E |
| 5 | 可交付性 / 可测试性 | 每个能力有可重复验证；CI 自动检查代码、文档与 SDK | GitHub Actions 3 个 job（backend / frontend / docs） | 后端/前端/SDK 已配置；docs job 随本次建立 |

## 2. 质量场景（刺激 → 响应 → 度量）

| # | 场景 | 期望响应 | 度量 / 验证 |
| --- | --- | --- | --- |
| QS-01 | 50/200/500 个 Run 并发执行，模型与工具耗时不一 | 主流程不被追踪写入阻塞；Run 状态仍强一致 | 待压测：Run 启动/完成延迟、丢弃计数、DB 写入耗时（`REQ-OPS-02`） |
| QS-02 | Redis 不可用或消费滞后 | Trace 入队失败只计数丢弃，不抛错到业务；健康/详情仍可读取已有数据 | 代码审查 + 内存队列回退测试；Redis 故障演练待补 |
| QS-03 | 大量健康成功 span 产生 | 仅按采样率写入；Run 摘要、确认/错误事件、失败 span 必留 | `TraceIntegrationTest` 采样用例 |
| QS-04 | 历史 Trace 数据超过保留期 | 7 天清事件/摘要列，30 天删 span，90 天删 run 摘要 | `TraceIntegrationTest` 清理用例 |
| QS-05 | 攻击者提交含 `../` 的 zip 或伪造图片扩展名 | 拒绝安装/上传，返回 400；不写出目标目录 | `AdminApiIntegrationTest`、`CommunityPluginTrustTest`（覆盖范围内）+ 代码约束 |
| QS-06 | 已撤销 refresh token 被重放 | 吊销整个 token family 并返回 401 | 认证集成测试 + `LocalAccountService` |
| QS-07 | 管理员查询操作日志并追到某次 Run | 审计分页可筛选；详情可见脱敏请求/变更；可跳转运行追踪并返回 | 后端集成测试 + 浏览器自测 |
| QS-08 | 新增一个变更面广的需求 | 同一提交内规格、ADR、实现日志、清单、检查全部更新；`spec-check` 通过 | `python scripts/spec-check.py` + 评审清单 |
| QS-09 | 第三方 `community` 插件声称只读工具 | 仍弹确认卡，确认前 Run 等待 | `CommunityPluginTrustTest` |
| QS-10 | 部署新版本后配置/密钥错误 | 启动失败或健康检查异常可定位；不把真实值写入仓库 | 部署 runbook + `spec-check` |

## 3. 非功能需求（NFR）

| 类别 | 要求 | 现状 / 证据 | 缺口 |
| --- | --- | --- | --- |
| 性能（热路径） | LLM/工具主流程不承担同步 Trace 写入；队列有界 | `TraceRecorderImpl` 只入队；队列容量默认 10000；批量 200 / 200ms | 无压测基线与 SLO 数值 |
| 可伸缩性 | 可通过 Redis Streams 多实例消费；Trace 可接独立库 | `RedisStreamTraceTransport`、`PLUGENTO_TRACE_DB_URL` | 槽位运行时绑定未跨重启恢复；单机部署验证 |
| 可用性 / 降级 | Redis 缺失时可退回有界内存队列；Trace 写失败不影响业务 | 内存回退、入队丢弃计数 | 无周期 pending reaper、无告警面板 |
| 一致性 | Run 状态、用量、审计走业务库强一致；Trace 最终一致 | `runs/usage_records/audit_logs` 同步；Trace 异步 | 管理端详情可能短暂延迟出现（可接受） |
| 安全 | 见 [08-security-and-config.md](08-security-and-config.md) 与宪章第六、七条 | 脱敏、加密、校验、审计 | 子进程环境继承宿主变量需最小化运行环境 |
| 可观测性 | 审计、Trace、用量可查询；OTLP 可对外接收 | 管理端三处页面 + OTLP HTTP/gRPC | 无指标导出器/仪表盘；采样率不可视化配置 |
| 兼容性 | API 前缀 `/api/v1`；迁移只增不回滚；客户端 OTLP 标准兼容 | Flyway 6 个迁移；OTLP JSON/Protobuf/gRPC | gRPC 4317 公网可达依赖防火墙放行 |
| 可维护性 | 11 模块边界、统一工具与组件库、多语言 SDK | `ModularityTest`、`plugento-common`、`@plugento/ui` | 前端无单测/E2E；部分槽位仅一个实现 |
| 可访问性 / 国际化 | 中文优先、zh_CN locale、表单/按钮有文本或 Tooltip、图片空 alt | 管理端/工作台使用 AntD 组件与中文标签 | 未做系统性无障碍审计 |
| 可部署性 | 单机可部署：反向代理 + 静态前端 + 后端 + MySQL + Redis（可选） | 交付 runbook；`/v1/traces` 反代 | 无容器化/多环境 IaC（非当前目标） |
| 数据保留 / 合规 | 审计长期保留；Trace 7/30/90；大字段摘要截断 | `TraceRetentionService`、`WebAuditSupport` | 审计归档策略未定；对象存储引用仅预留 |
| 浏览器兼容 | 现代 Chromium/Firefox/Safari 桌面端（AntD 6 / React 19 基线） | 仅在桌面现代浏览器自测 | 未做跨浏览器回归矩阵 |

## 4. 约束（外部与技术）

- **技术栈**：Java 25、Spring Boot 4.1.1、Maven 多模块、MyBatis 注解 Mapper、MySQL 8、Flyway、Lettuce Redis、Jackson 3；前端 pnpm workspace + React + Vite + Ant Design 6 / Ant Design X 2 / ProComponents 3。
- **运行依赖**：MySQL 为必需；Redis/Valkey 仅 Trace Streams 需要（可退化）；模型需 OpenAI 兼容接口；插件依赖 Python 与 `openpyxl`（Excel）。OTLP gRPC 默认端口 4317。
- **组织/环境约束**：公开仓库；本地开发以 Windows + Git Bash 为主；数据库测试用远程共享测试库，同一时刻只跑一轮；不碰本机 MySQL 服务；仅部署到运维指定的单一服务器；旧服务器不再同步。
- **开放标准与协议**：MCP（工具插件）、Agent Client Protocol（外部 Harness）、OTLP + OpenTelemetry GenAI 语义约定（追踪）、JWT/HS256、BCrypt、AES-256-GCM。依据见 [REFERENCES.md](REFERENCES.md)。
- **许可**：前端开源依赖（AntD / AntD X / ProComponents）为 MIT；第三方插件/模型由其各自许可约束（仓库 LICENSE 见根目录）。
- **流程约束**：见 [CONSTITUTION.md](CONSTITUTION.md)；版本按 `0.0.1-rc.N` 迭代；不自行发版/打 tag/force push。

## 5. 风险与技术债台账

| 编号 | 风险 / 技术债 | 影响 | 当前缓解 | 下一步（Roadmap） |
| --- | --- | --- | --- | --- |
| TD-01 | 缺少压测脚本、性能基线与 SLO 数值 | 无法证明高并发下的效率与速度 | 热路径只入队、批量写、有界队列设计 | rc.2：压测 + 基线写入本文档（`REQ-OPS-02`） |
| TD-02 | 无前端自动化单测 / E2E | UI 回归依赖人工 | 类型检查 + 构建 + 部署后自测 | rc.2/rc.3：Playwright 冒烟（`REQ-UI-02`） |
| TD-03 | Redis pending 消息仅在 Worker 启动时 `XAUTOCLAIM` 一次 | 进程崩溃后的 pending 可能长期滞留 | 启动接管 + XACK | rc.2：周期 reaper + 积压指标 |
| TD-04 | Trace UI 仅步骤序列 + 瀑布图，无嵌套 span 树 | 外部 OTLP 多层调用展示有限 | `parent_span_id` 已入库 | rc.3：树形展示（`REQ-TRACE-04`） |
| TD-05 | 子进程继承宿主环境变量 | 插件理论上可读取无关宿主变量 | 最小化后端运行环境、低权限运行 | 评估白名单子进程 env 并记 ADR |
| TD-06 | 槽位绑定运行时以内存 `SlotRegistry` 为真值 | 重启后绑定可能与 DB 记录不一致 | `capability_bindings` 落库供展示/审计 | 后续启动时按 DB 恢复绑定 |
| TD-07 | 采样率仅环境变量配置、无指标导出 | 调优依赖运维改配置；无丢弃/延迟面板 | `sampledOutCount()` 计数 | rc.2/rc.3：指标 + 设置页（可选） |
| TD-08 | 审计日志无自动归档/清理 | 长期增长占空间 | 敏感字段脱敏与截断 | 定义归档策略（`REQ-AUDIT-03`） |
| TD-09 | gRPC 4317 公网可达性依赖云安全组；OTLP 网关层无限流 | 外部接入与滥用风险 | API Key 鉴权；HTTP 经反代 | 运维放行评估 + 网关限流建议 |
| TD-10 | 无远程插件市场/签名校验 | 无法从公网发现与分发插件 | 仅官方示例 + 管理端 zip（≤20MB、路径校验） | 未来探索：签名、来源、审核（`REQ-EXT-04`） |
| TD-11 | `run_steps` 旧表保留、Trace 数据最终一致 | 详情页短暂为空/回退兼容逻辑 | 回退读取旧 `run_steps` | 后续评估是否迁移清理 |
| TD-12 | 前端测试与部分槽位（CHANNEL/TRIGGER/UI 等）仅默认实现 | 第三方扩展生态尚未验证 | 契约与 SDK 已就绪 | 按场景推进（Roadmap 未来项） |

## 6. 复核节奏

- **每个需求**：按 [feature-change-checklist.md](process/feature-change-checklist.md) 检查，必要时更新本文件质量场景/风险台账与 [ROADMAP.md](ROADMAP.md)。
- **每个 rc 版本**：复核 Top 5 质量目标、技术债状态与 SLO 基线；把已关闭项移出或标记关闭日期。
- **线上事故/故障演练后**：新增质量场景或风险项，并回写对应规格与 ADR。
