import assert from 'node:assert/strict';
import test from 'node:test';
import { Plugin } from '../index.js';

test('plugin handles initialize, tools/list and tools/call', async () => {
  const plugin = new Plugin({ name: 'test-plugin', version: '0.2.0' });
  plugin.tool('echo', '回显文本', { type: 'object', properties: { text: { type: 'string' } } }, ({ text }) => `echo:${text}`);

  const init = await plugin.handle({ jsonrpc: '2.0', id: 1, method: 'initialize', params: {} });
  assert.equal(init.result.serverInfo.name, 'test-plugin');

  const list = await plugin.handle({ jsonrpc: '2.0', id: 2, method: 'tools/list' });
  assert.equal(list.result.tools.length, 1);
  assert.equal(list.result.tools[0].name, 'echo');
  assert.equal(list.result.tools[0].annotations.readOnlyHint, true);

  const call = await plugin.handle({
    jsonrpc: '2.0',
    id: 3,
    method: 'tools/call',
    params: { name: 'echo', arguments: { text: 'hi' } },
  });
  assert.equal(call.result.isError, false);
  assert.equal(call.result.content[0].text, 'echo:hi');

  const unknown = await plugin.handle({
    jsonrpc: '2.0',
    id: 4,
    method: 'tools/call',
    params: { name: 'missing', arguments: {} },
  });
  assert.equal(unknown.result.isError, true);
});
