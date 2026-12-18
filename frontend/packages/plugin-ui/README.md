# @plugento/plugin-ui

插件 UI 宿主组件：在 React 应用中用 iframe 承载插件页面，并通过 `plugin-ui/v1` postMessage 协议通信。

```tsx
import { PluginFrame } from '@plugento/plugin-ui';

<PluginFrame
  pluginId="my-plugin"
  src="https://plugin.example.com/index.html"
  allowOrigins={['https://plugin.example.com']}
  onNotify={(level, message) => messageApi[level](message)}
  onInvoke={async (method, params) => {
    if (method === 'listSessions') return [];
    throw new Error('unsupported method');
  }}
/>;
```

协议定义与安全要求见 `sdk/ui-sdk/README.md`。
