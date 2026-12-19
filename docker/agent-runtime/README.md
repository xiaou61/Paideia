# Plugento 外部 Agent 运行底座镜像

该镜像供管理端「运行底座」使用：外部 Agent（Claude Code / Codex / Pi）在 Docker 沙箱中通过 ACP 执行，模型走 OpenAI 兼容接口。

## 构建

```bash
docker build -t plugento-agent-runtime:latest \
  --build-arg NODE_IMAGE=node:22-bookworm-slim \
  --build-arg NPM_REGISTRY=https://registry.npmjs.org \
  docker/agent-runtime
```

国内环境可把 `NODE_IMAGE` 换成可用镜像源（如 `docker.m.daocloud.io/library/node:22-bookworm-slim`）、`NPM_REGISTRY` 换成 `https://registry.npmmirror.com`；如构建环境访问 Debian 源较慢，可按需替换 apt 源。

## 运行底座约定（在管理端「运行底座」页配置）

| 底座 | 容器内命令 | 必填环境变量 | 说明 |
| --- | --- | --- | --- |
| Claude Code | `plugento-claude-acp.sh` | `OPENAI_BASE_URL`、`OPENAI_MODEL`、`OPENAI_API_KEY`（secretEnv） | 通过 OpenClaude 兼容层接入 OpenAI 兼容接口；适配器 `@zed-industries/claude-code-acp` |
| Codex | `plugento-codex-acp.sh` | 同上 | 写入 `~/.codex/config.toml`，走 Responses API |
| Pi | `plugento-pi-acp.sh` | 同上 | 写入 `~/.pi/agent/models.json` 与 `settings.json`（开启 `quietStartup`，避免启动横幅混入回复） |

- `OPENAI_BASE_URL` 需要指向 OpenAI 兼容的 `/v1` 地址（例如自建/线上模型网关的 `.../v1`）。
- `OPENAI_API_KEY` 放入「密钥环境变量」，加密保存且不回显。
- Docker 沙箱默认网络 `bridge`，容器需能访问 `OPENAI_BASE_URL`；若模型网关只监听宿主回环地址，可在部署环境把 `PLUGENTO_EXTERNAL_DOCKER_NETWORK` 设为 `host` 或让网关监听容器可达地址。
- Claude 适配器固定使用 `@zed-industries/claude-code-acp` + `CLAUDE_CODE_EXECUTABLE=/usr/local/bin/openclaude`（新版 `@agentclientprotocol/claude-agent-acp` 与 OpenClaude 存在兼容问题）。
