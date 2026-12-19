# ADR-0013 · 管理端模型列表弹窗选择 + 内置外部底座统一镜像

- 状态：Accepted
- 日期：2026-12-19
- 相关：[frontend/ux.md](../frontend/ux.md)、[api/api.md](../api/api.md)、[agents/agents-and-skills.md](../agents/agents-and-skills.md)、[operations/security-and-config.md](../operations/security-and-config.md)、[ADR-0012](ADR-0012-agent-runtime-base-docker-sandbox.md)

## 背景

1. 管理端新增/编辑模型时，`model` 只能手填，容易写错；用户希望在模型字段旁加一个「可以弹模型的按钮」，从模型服务拉取可选列表点选。
2. 内置运行底座（`claude-code` / `codex` / `pi`）在服务器上实测时，原 `npx -y ...` 命令既慢又依赖容器内临时联网安装；且多家 ACP 适配器需要固定版本/兼容补丁（OpenClaude + 旧 `claude-code-acp`、Codex `config.toml`、Pi `@earendil-works/pi-coding-agent` 1.10）。需要一个可复现的统一镜像与包装脚本，默认权限档也需适配无人值守的自动批准。

## 决策

1. **模型列表接口**：新增 `POST /api/v1/llm-profiles/models`（`LlmProfileApi.fetchModels(workspaceId, ModelListRequest{baseUrl, apiKey})`），服务端向 `{baseUrl}/models` 发送 `GET` + `Authorization: Bearer <apiKey>`（20s 超时），解析 `data[].id`（兼容 `models[]`）去重后按字典序返回 `string[]`；缺参/非法 URL/非 2xx/解析失败返回 400 并带可读错误；审计动作 `llm.models.fetch`，`apiKey` 由 `WebAuditSupport` 自动脱敏。
2. **管理端选择弹窗**：`LlmModelPickerField` 用 `ProFormDependency` 读取当前 `baseUrl`/`apiKey`，字段右侧「获取模型」按钮调用上述接口，弹出带搜索框的 `List`，点选后回填 `model`；未填 Base URL 时按钮禁用并提示先填地址，已保存的模型（apiKey 不回显）可手动输入模型名。
3. **统一运行底座镜像**：新增 `docker/agent-runtime/`（`Dockerfile` + `plugento-claude-acp.sh` / `plugento-codex-acp.sh` / `plugento-pi-acp.sh` + `README.md`），基于 `node:22-bookworm-slim` 预装 `@zed-industries/claude-code-acp`、`@twigpine/openclaude`、`@agentclientprotocol/codex-acp`、`@earendil-works/pi-coding-agent`、`pi-acp`，内置 CA 证书与包装脚本：
   - Claude：`CLAUDE_CODE_EXECUTABLE=/usr/local/bin/openclaude` + `CLAUDE_CODE_USE_OPENAI=1`，走 OpenAI 兼容 `chat/completions`；
   - Codex：生成 `~/.codex/config.toml`（custom provider、`wire_api="responses"`、`env_key=OPENAI_API_KEY`）；
   - Pi：生成 `~/.pi/agent/models.json` 与 `settings.json`（`api="openai-completions"`，关闭不兼容的能力标记）。
   三个底座统一读取 `OPENAI_BASE_URL`、`OPENAI_MODEL`（`env`）与 `OPENAI_API_KEY`（`secretEnv`）。
4. **默认配置调整**：`PLUGENTO_EXTERNAL_DEFAULT_DOCKER_IMAGE` 默认改为 `plugento-agent-runtime:latest`；内置底座自动补齐/模板命令改为 `plugento-claude-acp.sh` / `plugento-codex-acp.sh` / `plugento-pi-acp.sh`，内置默认权限档改为 `FULL_AUTO`（沙箱内无人值守自动批准工具调用；仍受容器 `--cap-drop ALL`、只挂载工作区等隔离约束）。

## 后果

- 正面：新增模型可直接从服务商 `/models` 拉取选择，减少手填错误；三个内置外部底座在 Docker 中可复现、无需每次 `npx` 安装，实测 Claude Code / Codex / Pi 均能完成一次真实对话。
- 代价：`plugento-agent-runtime:latest` 镜像需在服务器预先构建（`docker build -t plugento-agent-runtime:latest docker/agent-runtime`）；镜像内包含多个 npm 包，体积较大；默认镜像名变化后旧工作区已有内置底座需管理员更新镜像/命令（或新建工作区自动补齐）。
- 约束：`fetchModels` 需要管理员在表单中提供 Base URL 与 API Key；已保存模型编辑时密钥不回显，需重新填写 API Key 才能拉取列表（或手动改模型名）。

## 备选方案与否决原因

- 前端直连模型服务 `/models`：浏览器跨域且会把 API Key 暴露给前端网络请求，否决；统一走后端。
- 继续用 `npx -y` 每次冷启动安装：实测慢且受容器网络/镜像源影响、版本漂移（Pi 旧版本不兼容 `pi-acp`），否决。
- 给 Claude 走 `/v1/messages`：部分 OpenAI 兼容网关不提供 Anthropic Messages 端点（返回 403），改为 OpenClaude 走 OpenAI 兼容接口。

## 参考

- `docker/agent-runtime/README.md`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/LlmProfileService.java`
- `frontend/apps/admin/src/App.tsx`（`LlmModelPickerField`）
