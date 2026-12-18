# Plugento UI SDK（plugin-ui/v1）

插件 UI 由管理端 / 工作台以 iframe 承载，通过 `window.postMessage` 与宿主通信。
前端宿主实现在 `frontend/packages/plugin-ui`（`@plugento/plugin-ui`），后端声明槽位实现为 `builtin-ui-host`（`UiHost`）。

## 消息类型

插件 → 宿主：

| type | 载荷 | 说明 |
| --- | --- | --- |
| `ready` | `{ protocol: "plugin-ui/v1", pluginId }` | iframe 加载完成，声明协议版本 |
| `resize` | `{ height: number }` | 请求宿主调整 iframe 高度（120–2000px） |
| `notify` | `{ level: "info" \| "success" \| "warning" \| "error", message }` | 弹出通知 |
| `navigate` | `{ path: string }` | 请求宿主跳转站内路径 |
| `invoke` | `{ requestId, method, params }` | 请求宿主执行受控能力（需宿主允许） |

宿主 → 插件：

| type | 载荷 | 说明 |
| --- | --- | --- |
| `init` | `{ protocol: "plugin-ui/v1", pluginId, user? }` | iframe `load` 后下发上下文 |
| `result` | `{ requestId, ok, data?, error? }` | 对 `invoke` 的应答 |
| `theme` | `{ mode: "light", tokens }` | 白蓝主题变量（可选） |

## 安全要求

- 插件页面必须校验 `event.source === window.parent`，只接受同协议消息。
- 宿主必须校验 `event.source === iframe.contentWindow`，并优先配置 `allowOrigins` 白名单。
- iframe 默认使用 `sandbox="allow-scripts allow-forms"`；跨源 URL 才放宽 `allow-same-origin`。
- 不向 iframe 暴露后台凭据；需要数据时通过宿主 `invoke` 代调用接口。

## 示例

```tsx
import { PluginFrame } from '@plugento/plugin-ui';

<PluginFrame
  pluginId="my-plugin"
  src="https://plugin.example.com/index.html"
  allowOrigins={['https://plugin.example.com']}
  onNotify={(level, message) => console.log(level, message)}
/>
```
