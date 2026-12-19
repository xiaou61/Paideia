# Plugento Model Routing Gateway

独立的 Go 模型路由网关（可选服务，不侵入 Plugento Java 内核）：对外提供 OpenAI 兼容入口，按可配置的模型路由把请求转发到上游 Provider，支持多 Key 池、失败自动回退、请求日志、Token/缓存/TTFT 统计与实时流转图。

## 目录

```
gateway/
  cmd/plugento-gateway/     入口（HTTP 服务：/v1 数据面 + /admin/api 控制面 + 管理 UI）
  internal/config/          环境变量配置
  internal/crypto/          AES-256-GCM 上游 Key 加密、虚拟 Key 哈希
  internal/store/           SQLite 存储（Provider / Key / 模型路由 / 客户端 Key / 请求日志）
  internal/gateway/         数据面代理、路由/回退/Key 健康、管理 API、SSE 事件流
  internal/contextinfo/     上下文窗口 token 估算与分块
  internal/hub/             实时事件环形缓冲与订阅
  internal/web/dist/        管理 UI 构建产物（由 frontend/apps/gateway 构建并嵌入二进制）
```

## 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `PLUGENTO_GATEWAY_ADDR` | `:9000` | 监听地址 |
| `PLUGENTO_GATEWAY_DATA_DIR` | `./data` | 数据目录（`gateway.db`） |
| `PLUGENTO_GATEWAY_SECRET_KEY` | 开发默认值（生产必须设置） | 上游 Provider Key 加密密钥 |
| `PLUGENTO_GATEWAY_ADMIN_TOKEN` | 空（管理 API 无鉴权，生产必须设置） | 管理 API / 管理 UI 登录 Token |
| `PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY` | `false` | 是否要求 `/v1/*` 携带有效的虚拟客户端 Key（`sk-plg-...`） |
| `PLUGENTO_GATEWAY_WEB_DIR` | 空（使用内嵌 UI） | 可选：外置管理 UI 静态目录 |

## 构建与运行

```bash
# 1. 构建管理 UI（输出到 gateway/internal/web/dist，由 Go embed 打包）
cd frontend && pnpm install && pnpm --filter @plugento/gateway-ui build

# 2. 运行测试
cd gateway && go test ./...

# 3. 本地运行
PLUGENTO_GATEWAY_SECRET_KEY=dev-secret \
PLUGENTO_GATEWAY_ADMIN_TOKEN=dev-admin \
PLUGENTO_GATEWAY_ADDR=127.0.0.1:9000 \
go run ./cmd/plugento-gateway

# 4. 交叉编译 Linux 单二进制
GOOS=linux GOARCH=amd64 go build -trimpath -ldflags "-s -w" -o dist/plugento-gateway-linux-amd64 ./cmd/plugento-gateway
```

## 数据面（OpenAI 兼容）

- `GET /healthz`
- `GET /v1/models`：返回已配置的模型别名列表
- `POST /v1/chat/completions`：流式 / 非流式，SSE 原样透传并提取 usage
- `POST /v1/responses`：流式 / 非流式（供 Codex 等使用 Responses API 的客户端）

路由规则：
- 请求 `model` 为「模型别名」，在「模型路由」中配置若干条路由：`Provider + 上游模型 + 优先级（数字越小越先）+ 权重 + 启用`。
- 同一 Provider 下多个 Key 按权重轮询；遇到 `401/403/404/408/429/5xx`、超时或网络错误时，在**首字节返回前**自动切换下一个 Key / 下一条路由；失败 Key 进入冷却（401/403 10 分钟，429 按 Retry-After 或 30 秒，其他 15 秒）。
- 非重试的 4xx（如请求参数错误）原样透传给客户端。
- 客户端虚拟 Key 可限制可用模型（`allowedModels` 为空表示全部）。

## 管理 API（`/admin/api`，需 `Authorization: Bearer <ADMIN_TOKEN>`）

| 接口 | 说明 |
| --- | --- |
| `GET /admin/api/overview` | 统计 + 最近请求 |
| `GET /admin/api/stream` | 实时事件 SSE（`request.started` / `route.decided` / `upstream.first_token` / `request.completed` / `request.failed`） |
| `GET/POST /admin/api/providers`、`PATCH/DELETE /admin/api/providers/{id}` | Provider 管理 |
| `POST /admin/api/providers/{id}/keys`、`PATCH/DELETE /admin/api/keys/{id}` | 上游 Key 池管理（只回显脱敏前缀） |
| `GET/POST /admin/api/models`、`PATCH/DELETE /admin/api/models/{id}` | 模型别名、上下文窗口与路由列表管理 |
| `GET/POST /admin/api/client-keys`、`PATCH/DELETE /admin/api/client-keys/{id}` | 虚拟客户端 Key 签发/管理（明文 Key 仅创建时返回一次） |
| `GET /admin/api/requests`、`GET /admin/api/requests/{id}` | 请求日志分页/筛选与详情（路由轨迹、上下文分块） |

## 与 Plugento 集成

- **管理端无感嵌入（推荐）**：Plugento 后端配置 `PLUGENTO_GATEWAY_ENABLED=true`、`PLUGENTO_GATEWAY_URL=http://127.0.0.1:9000`、`PLUGENTO_GATEWAY_ADMIN_TOKEN=<与网关一致>`；管理端「路由网关」菜单经 `/api/v1/admin/gateway/**` 代理访问网关管理 API（复用系统 HttpOnly Cookie 会话/ADMIN，浏览器不接触 Admin Token，SSE 透传）。生产 8042 反代只暴露 `/v1/*` 与 `/healthz`。
- 在 Plugento「模型配置」或外部运行底座里，把 Base URL 指向 `http://<gateway-host>:8042/v1`（内网可直连 9000），API Key 填网关签发的 `sk-plg-...` 客户端 Key，模型名填网关的模型别名即可。
- 外部运行底座（Claude Code / Codex / Pi）在 Docker 中访问网关时，请确保 `OPENAI_BASE_URL` 是容器可达的地址（同机部署时使用宿主机网桥地址或对外地址）。

## 已知边界（MVP）

- 上下文分块为字符级估算；实际 `prompt_tokens / cached_tokens` 以上游返回的 usage 为准（上游未返回时退化为估算）。
- 暂不支持 Anthropic `/v1/messages`、嵌入接口、语义缓存、多实例共享状态；数据默认保存在本地 SQLite。
- 流式请求一旦向客户端写出响应头/首字节，后续上游错误只记录日志并终止流，不会重试。
