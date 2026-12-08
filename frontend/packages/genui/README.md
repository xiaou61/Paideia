# @paideia/genui

把 **OpenUI**（生成式 UI）接进 Paideia 的助手：模型不再「用 Markdown 描述界面」，而是输出一段 **OpenUI Lang** 程序，前端用 `@openuidev/react-lang` 的 `Renderer` 实时渲染成真实的 `@paideia/ui` 组件。

## 它解决什么

| 对比项 | 纯 Markdown 回答 | OpenUI Lang |
| --- | --- | --- |
| 模型输出 | 大段文字 + 表格/代码围栏 | 每行 `id = Stack(...)` 的结构化程序 |
| 首屏 | 等整段生成完 | 逐条语句到达就渲染（先出骨架，再填数据） |
| 继续修改 | 重新生成整篇 | 只输出有变化的语句，前端 `mergeStatements` 合并（增量编辑） |
| Token | 约 3–4 倍（OpenUI 官方 benchmark：同任务 JSON 方案的 1/3 左右） | 基线 |

## 目录

- `src/components.ts` —— **组件规格层**：只用 zod 描述组件名、说明、props（无 React / 无 @paideia/ui）。提示词与渲染器共用这一份，避免漂移。
- `src/library.tsx` —— 把规格映射到真实的 `@paideia/ui` 组件（`Stack/Card/Row/Text/Metric/Badge/Table/List/Alert/Divider/Button`）。
- `src/renderer.tsx` —— `GenUiRenderer`：收口 `Renderer`，外部只传「文本 + 是否流式 + 动作回调」。
- `src/openui.ts` —— `looksLikeOpenUi`（判断该按界面还是 Markdown 渲染）、`mergeOpenUi`（增量合并）。
- `scripts/gen-prompt.ts` —— 生成后端的系统提示词资源。

## 和后端怎么配合

后端 `paideia-ai` 新增了一个 harness：`genui`（`Harness.GENUI`）。它的系统提示词**不是手写**，而是本包生成的：

```
pnpm --filter @paideia/genui prompt
```

会把 `buildPaideiaLibrary().prompt(PROMPT_OPTIONS)` 写到
`backend/paideia-ai/src/main/resources/prompts/openui-system.md`，后端 `GenUiPrompt` 启动时从 classpath 读取。

> 改了组件库（增删组件、改参数名/顺序）必须重跑上面这条命令并提交生成的 md，否则模型按旧签名生成、渲染报 `missing-required` / 类型不匹配。

## 前端怎么用

```tsx
import { GenUiRenderer, mergeOpenUi } from '@paideia/genui'

<GenUiRenderer
  response={program}        // OpenUI Lang 文本；流式时传当前累积内容
  isStreaming={busy}
  onAction={(event) => { /* event.userMessage 发回对话 */ }}
/>
```

增量编辑：本轮若是补丁，渲染前先 `mergeOpenUi(上一版程序, 本补丁)`，得到完整程序再交给 `GenUiRenderer`。

## 测试

```
pnpm --filter @paideia/genui test        # vitest：解析/合并/渲染 6 条
pnpm --filter @paideia/genui typecheck
```

> 本仓存在 pnpm 多 store 历史（部分包的 `node_modules/react` 指向仓库根的旧 store），`vitest.config.ts` 里用 `resolve.dedupe: ['react','react-dom']` 规避「Invalid hook call」。

## 版本

`GenUiPrompt.VERSION = "genui-openui-v1"`。改提示词语义或组件库签名时同步递增。
