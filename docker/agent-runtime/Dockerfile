# Plugento 外部运行底座镜像：包含 Claude Code（OpenClaude + claude-code-acp）、Codex（codex-acp）、Pi（pi-acp）及 CA 证书。
ARG NODE_IMAGE=node:22-bookworm-slim
FROM ${NODE_IMAGE}
ARG NPM_REGISTRY=https://registry.npmjs.org
RUN npm config set registry ${NPM_REGISTRY} \
 && npm install -g --no-audit --no-fund \
    @zed-industries/claude-code-acp \
    @agentclientprotocol/codex-acp \
    @twigpine/openclaude \
    @earendil-works/pi-coding-agent \
    pi-acp \
 && npm cache clean --force
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates \
 && rm -rf /var/lib/apt/lists/*
COPY plugento-claude-acp.sh plugento-codex-acp.sh plugento-pi-acp.sh /usr/local/bin/
RUN chmod +x /usr/local/bin/plugento-claude-acp.sh /usr/local/bin/plugento-codex-acp.sh /usr/local/bin/plugento-pi-acp.sh
WORKDIR /workspace
