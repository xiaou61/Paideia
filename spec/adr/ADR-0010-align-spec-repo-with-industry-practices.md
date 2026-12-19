# ADR-0010 · 对齐业界实践优化 spec 元仓库

- 状态：Accepted
- 日期：2026-12-19
- 决策者：项目维护者与协作 Agent
- 相关：[spec/README.md](../README.md)、[CONSTITUTION.md](../CONSTITUTION.md)、[10-quality-attributes.md](../10-quality-attributes.md)、[11-requirements-traceability.md](../11-requirements-traceability.md)、[ROADMAP.md](../ROADMAP.md)、[REFERENCES.md](../REFERENCES.md)

## 背景与问题

第一版 `spec/` 已经包含产品总览、架构、数据模型、API、前端、扩展、审计追踪、安全配置、测试交付、ADR、实现日志与清单，但用户提出“这是传统意义上的源仓库吗？联网搜搜，看看到底都有哪些东西，再修改优化”。

调研了 GitHub Spec Kit（Spec-Driven Development）、MADR / ADR 社区、Kubernetes KEP、Rust RFC、arc42、Keep a Changelog、Diátaxis 与 docs-as-code CI 指南（来源与借鉴对照见 [REFERENCES.md](../REFERENCES.md)）。对比发现第一版缺少或偏弱的部分：

1. 没有独立的“项目宪章/不可妥协原则”文件（Spec Kit `constitution`）。
2. 没有非功能需求、质量场景、约束、风险与技术债台账（arc42 §10/§11、KEP PRR）。
3. 没有需求编号与“需求 → 规格 → 实现 → 测试 → ADR”的可追溯矩阵（Spec Kit/KEP 强调 traceability）。
4. 没有 Roadmap/毕业标准、根 `CHANGELOG.md`、参考资料/先例（Prior art）。
5. ADR 没有独立模板文件，缺少决策者/备选方案表/确认方式等 MADR 要素。
6. 文档只能靠人工检查链接、锚点与敏感信息，没有 docs-as-code 自动化门禁。

## 备选方案

| 方案 | 优点 | 缺点 / 代价 | 是否采用 |
| --- | --- | --- | --- |
| A：引入完整 Spec Kit / Vale / markdownlint / 文档站点工具链 | 贴近大型开源项目 | 额外 Node/Python/CLI 依赖与维护成本；与当前个人/小团队规模不匹配 | ❌ |
| B：保持第一版，仅补文字 | 零成本 | 仍缺可追溯、质量属性、自动化校验；每次靠人工记忆 | ❌ |
| C：吸收业界要素，用零依赖 Python 脚本校验并接入 CI | 结构完整、离线可查、Windows/Linux 一致、成本可控 | 需维护 `spec-check.py` 与需求矩阵更新纪律 | ✅ |

## 决策

采用方案 C，具体落地：

1. 新增 [CONSTITUTION.md](../CONSTITUTION.md)（12 条工程原则与修订程序）。
2. 新增 [10-quality-attributes.md](../10-quality-attributes.md)：质量目标、质量场景、NFR、约束、风险与技术债台账、复核节奏。
3. 新增 [11-requirements-traceability.md](../11-requirements-traceability.md)：`REQ-<域>-<NN>` 需求编号、rc.1 追溯矩阵、计划/延后需求、ADR 反查与测试覆盖。
4. 新增 [ROADMAP.md](../ROADMAP.md) 与根 [CHANGELOG.md](../../CHANGELOG.md)（Keep a Changelog 风格，`0.0.1-rc.1` + Unreleased）。
5. 新增 [REFERENCES.md](../REFERENCES.md) 记录调研来源、借鉴落点、业界要素对照与刻意不照搬项。
6. 新增 [adr/_template.md](_template.md)（MADR-lite：状态/日期/决策者、背景与问题、备选方案、决策、后果、确认方式、参考）；更新 ADR 索引与模板说明。
7. 新增 `scripts/spec-check.py`（Python 标准库）：校验 MANIFEST 清单存在性、文档头部版本头、ADR 编号/索引/状态与章节、全量本地链接与标题锚点、标题层级递增、版本口径一致、敏感信息扫描（IP/私钥/云 AccessKey/真实 JDBC/Redis 主机）、CI 是否接入检查；接入 `.github/workflows/ci.yml` 的 `docs` job。
8. 升级 [process/feature-spec-template.md](../process/feature-spec-template.md)（元数据/状态/需求编号/用户故事/风险/推行回滚/毕业标准/未决问题/先例/完成定义）与 [process/feature-change-checklist.md](../process/feature-change-checklist.md)（增加 spec-check、CHANGELOG、宪章与需求编号检查）。
9. 更新 `README.md`、`AGENTS.md`、`spec/README.md`、`spec/MANIFEST.yaml` 与相关规格（00/09 等），把新要素写入导航与强制流程。

## 后果

- **正面**：元仓库具备业界常见要素（宪章、规格、ADR、需求追溯、质量属性与技术债、Roadmap、Changelog、参考、自动化校验）；需求与测试/实现/决策可双向追溯；文档错误在 CI 即被拦截；未来新增需求有明确落点与状态生命周期。
- **代价**：每次变更需维护需求矩阵/Changelog/质量台账；`spec-check.py` 需要随规则演进维护；CI 增加一个轻量 job。
- **约束**：不引入第三方文档工具链依赖；`spec/` 不得出现敏感信息；ADR 新记录优先生成自 `_template.md`；修改宪章须经新 ADR。

## 确认方式

- 本地与 CI 执行 `python scripts/spec-check.py` 通过。
- 本次提交包含新增文档、模板、Changelog、检查脚本、CI `docs` job 与导航更新。
- 人工走查：任意一个 rc.1 能力都能在 `11-requirements-traceability.md` 找到规格、实现锚点与验证方式。

## 参考

- [REFERENCES.md](../REFERENCES.md) 列出的 Spec Kit、MADR、KEP、Rust RFC、arc42、Keep a Changelog、Diátaxis、docs-as-code CI 来源。
- 前序决策：[ADR-0009](ADR-0009-spec-meta-repo.md)。
