export interface ToolOptions {
  readOnly?: boolean;
  destructive?: boolean;
}

export interface ToolResult {
  content: { type: string; text?: string; [key: string]: unknown }[];
  structuredContent?: Record<string, unknown>;
  isError?: boolean;
}

export type ToolHandler = (args: Record<string, any>) => unknown | Promise<unknown>;

export class Plugin {
  constructor(options: { name: string; version?: string });
  readonly name: string;
  readonly version: string;
  tool(
    name: string,
    description: string,
    inputSchema: Record<string, unknown> | null,
    handler: ToolHandler,
    options?: ToolOptions,
  ): this;
  handle(request: any): Promise<any | null>;
  serve(input?: NodeJS.ReadableStream, output?: NodeJS.WritableStream): Promise<void>;
}
