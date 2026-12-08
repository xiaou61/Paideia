/**
 * 生成 OpenUI 系统提示词，写到后端的 classpath 资源里（后端启动时读取并拼进系统提示词）。
 *
 * <p>为什么在 Node 里生成、落成文件给后端：提示词要跟组件库保持一一对应，而组件库是 TS 定义的；
 * 后端是 Java，没法运行时调用。改完组件库跑一次 `pnpm --filter @paideia/genui prompt` 即可。
 */
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { buildPaideiaLibrary, PROMPT_OPTIONS } from '../src/components.ts'

const here = dirname(fileURLToPath(import.meta.url))
const outPath = resolve(here, '../../../../backend/paideia-ai/src/main/resources/prompts/openui-system.md')

const library = buildPaideiaLibrary()
const prompt = library.prompt(PROMPT_OPTIONS)

mkdirSync(dirname(outPath), { recursive: true })
writeFileSync(outPath, `${prompt.trim()}\n`, 'utf8')

process.stdout.write(`OpenUI 系统提示词已写入 ${outPath}（${prompt.length} 字符）\n`)
