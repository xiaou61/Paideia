#!/bin/sh
# Codex 运行底座：按 OPENAI_* 环境变量写入 Codex 自定义 provider 配置后启动 codex-acp（OpenAI Responses API）。
set -eu
: "${OPENAI_BASE_URL:?OPENAI_BASE_URL is required}"
: "${OPENAI_MODEL:?OPENAI_MODEL is required}"
mkdir -p /root/.codex
cat > /root/.codex/config.toml <<TOML
model = "${OPENAI_MODEL}"
model_provider = "custom"
[model_providers.custom]
name = "custom"
base_url = "${OPENAI_BASE_URL}"
env_key = "OPENAI_API_KEY"
wire_api = "responses"
TOML
exec codex-acp "$@"
