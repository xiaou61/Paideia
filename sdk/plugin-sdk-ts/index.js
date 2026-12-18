import readline from 'node:readline';

/**
 * Plugento TypeScript/JavaScript 插件 SDK。
 * 统一处理 MCP stdio 的 initialize / tools/list / tools/call 协议。
 */
export class Plugin {
  constructor({ name, version = '0.1.0' }) {
    this.name = name;
    this.version = version;
    this.tools = new Map();
  }

  /**
   * 注册一个工具。handler(arguments) 返回 string 或 { content, structuredContent, isError }。
   */
  tool(name, description, inputSchema, handler, options = {}) {
    const { readOnly = true, destructive = false } = options;
    this.tools.set(name, {
      definition: {
        name,
        description,
        inputSchema: inputSchema ?? { type: 'object', properties: {} },
        annotations: { readOnlyHint: Boolean(readOnly), destructiveHint: Boolean(destructive) },
      },
      handler,
    });
    return this;
  }

  async handle(request) {
    const method = request?.method;
    const params = request?.params ?? {};
    const id = request?.id;
    if (method === 'initialize') {
      return {
        jsonrpc: '2.0',
        id,
        result: {
          protocolVersion: params.protocolVersion ?? '2024-11-05',
          capabilities: { tools: {} },
          serverInfo: { name: this.name, version: this.version },
        },
      };
    }
    if (method === 'notifications/initialized') return null;
    if (method === 'ping') return { jsonrpc: '2.0', id, result: {} };
    if (method === 'tools/list') {
      return { jsonrpc: '2.0', id, result: { tools: [...this.tools.values()].map((t) => t.definition) } };
    }
    if (method === 'tools/call') {
      const name = params.name;
      const entry = this.tools.get(name);
      if (!entry) {
        return {
          jsonrpc: '2.0',
          id,
          result: { content: [{ type: 'text', text: `未知工具：${name}` }], isError: true },
        };
      }
      try {
        const out = await entry.handler(params.arguments ?? {});
        let result;
        if (out && typeof out === 'object' && !Array.isArray(out) && ('content' in out || 'isError' in out)) {
          result = { ...out };
        } else {
          result = { content: [{ type: 'text', text: String(out ?? '') }], isError: false };
        }
        return { jsonrpc: '2.0', id, result };
      } catch (error) {
        process.stderr.write(`[${this.name}] tool error: ${error?.stack ?? error}\n`);
        return {
          jsonrpc: '2.0',
          id,
          result: { content: [{ type: 'text', text: `工具执行失败：${error?.message ?? error}` }], isError: true },
        };
      }
    }
    if (id === undefined || id === null) return null;
    return { jsonrpc: '2.0', id, error: { code: -32601, message: `Method not found: ${method}` } };
  }

  async serve(input = process.stdin, output = process.stdout) {
    const rl = readline.createInterface({ input, crlfDelay: Infinity });
    for await (const rawLine of rl) {
      const line = rawLine.trim();
      if (!line) continue;
      let request;
      try {
        request = JSON.parse(line);
      } catch {
        process.stderr.write(`[${this.name}] invalid json: ${line.slice(0, 200)}\n`);
        continue;
      }
      const response = await this.handle(request);
      if (response) output.write(`${JSON.stringify(response)}\n`);
    }
  }
}
