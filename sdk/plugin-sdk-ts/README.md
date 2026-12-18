# Plugento Plugin SDK (TypeScript / JavaScript)

最小 MCP stdio 插件 SDK，与 `sdk/plugin-sdk-python` 对应，适用于 Node.js 插件。

```js
import { Plugin } from '@plugento/plugin-sdk';

const plugin = new Plugin({ name: 'hello-plugin', version: '0.1.0' });

plugin.tool(
  'hello',
  '向某人问好',
  { type: 'object', properties: { name: { type: 'string' } }, required: ['name'] },
  ({ name }) => `你好，${name ?? '世界'}`,
  { readOnly: true },
);

await plugin.serve();
```

`plugin.json` 的 `runtime.command` 配置为 `["node", "server.mjs"]` 即可被 Plugento 加载。

运行测试：`node --test test/`。
