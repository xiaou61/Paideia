#!/usr/bin/env node
/**
 * 生成免登录试读页的样张模块（`frontend/apps/app/src/preview-samples.generated.ts`）。
 *
 * 为什么是「生成」而不是前端直接 import 三个 `.md?raw`：
 *   - 样张正文要进浏览器，`?raw` 会把 frontmatter 一起带过去，页面还得自己剥；
 *   - 首页数字（多少篇长文、多少个关卡）必须与 `content/` 一致，手写一行「480 篇」过两个月就是假的；
 *   - 生成产物是**确定性**的（不含时间戳），所以 `--check` 能逐字节比对，内容改了忘了重新生成会红。
 *
 * 用法：
 *   node scripts/gen-preview-samples.mjs            # 重新生成
 *   node scripts/gen-preview-samples.mjs --check    # 只比对，不写文件（CI 用）
 *
 * 样张清单在 `content/preview-samples.json`，改清单后要重新生成，否则 `--check` 会红。
 */
import { readFile, readdir, writeFile } from 'node:fs/promises'
import { join, resolve } from 'node:path'
import process from 'node:process'

const ROOT = process.cwd()
const CONTENT = join(ROOT, 'content')
const MANIFEST = join(CONTENT, 'preview-samples.json')
const OUT = join(ROOT, 'frontend', 'apps', 'app', 'src', 'preview-samples.generated.ts')

/** 与 scripts/check-content.mjs 同口径：递归收 `.md`，跳过 schema 与 README。 */
async function walk(dir) {
  const out = []
  let entries
  try {
    entries = await readdir(dir, { withFileTypes: true })
  } catch {
    return out
  }
  for (const entry of entries) {
    const full = join(dir, entry.name)
    if (entry.isDirectory()) {
      if (entry.name === 'schema' || entry.name === 'node_modules') continue
      out.push(...(await walk(full)))
    } else if (entry.name.endsWith('.md') && entry.name !== 'README.md') {
      out.push(full)
    }
  }
  return out
}

/**
 * 极简 frontmatter 解析：只要顶层的 `key: 值`，不处理嵌套与多行。
 *
 * <p>样张只需要 title / minutes / level / status / category。真正的校验在
 * `scripts/check-content.mjs`，这里重复一遍完整解析没有意义。
 */
function parseFrontmatter(text) {
  const normalized = text.replace(/^\uFEFF/, '')
  const lines = normalized.split(/\r?\n/)
  if (lines[0]?.trim() !== '---') return { meta: {}, body: normalized }
  const end = lines.findIndex((line, index) => index > 0 && line.trim() === '---')
  if (end === -1) return { meta: {}, body: normalized }
  const meta = {}
  for (const line of lines.slice(1, end)) {
    const match = /^([A-Za-z_][\w-]*):\s*(.*)$/.exec(line)
    if (match === null) continue
    meta[match[1]] = match[2].trim()
  }
  return { meta, body: lines.slice(end + 1).join('\n') }
}

function fail(message) {
  console.error(`[preview-samples] ${message}`)
  process.exit(1)
}

async function build() {
  const manifest = JSON.parse(await readFile(MANIFEST, 'utf8'))
  const slugs = manifest.samples
  if (!Array.isArray(slugs) || slugs.length === 0) {
    fail('content/preview-samples.json 里的 samples 必须是非空数组')
  }

  const samples = []
  for (const slug of slugs) {
    const text = await readFile(join(CONTENT, slug), 'utf8').catch(() => null)
    if (text === null) fail(`样张不存在：content/${slug}`)
    const { meta, body } = parseFrontmatter(text)
    if (meta.status !== 'published') fail(`样张未发布（status=${meta.status}）：content/${slug}`)
    if (typeof meta.title !== 'string' || meta.title.length === 0) {
      fail(`样张缺 title：content/${slug}`)
    }
    const trimmed = body.trim()
    if (trimmed.length === 0) fail(`样张正文是空的：content/${slug}`)
    samples.push({
      slug,
      title: meta.title,
      minutes: Number(meta.minutes ?? 0) || null,
      level: meta.level ?? null,
      category: meta.category ?? null,
      markdown: trimmed,
    })
  }

  const [courses, reading, source] = await Promise.all(
    ['courses', 'reading', 'source'].map(async (kind) => (await walk(join(CONTENT, kind))).length),
  )

  const header = `/**
 * 免登录试读页的样张与首页数字。**由 scripts/gen-preview-samples.mjs 生成，不要手改。**
 *
 * 改样张清单（content/preview-samples.json）或改了样张正文之后重新生成：
 *   node scripts/gen-preview-samples.mjs
 * CI 用同一个脚本的 --check 挡住「改了内容却忘了重新生成」。
 *
 * 生成时间不进文件——含时间戳就没法逐字节比对，--check 会永远红。
 */
`
  const body = [
    `export type PreviewSample = {`,
    `  slug: string`,
    `  title: string`,
    `  minutes: number | null`,
    `  level: string | null`,
    `  category: string | null`,
    `  markdown: string`,
    `}`,
    ``,
    `/** 内容规模：与 content/ 目录的实际篇数一致（生成时点）。 */`,
    `export const PREVIEW_TOTALS = {`,
    `  courses: ${courses},`,
    `  reading: ${reading},`,
    `  source: ${source},`,
    `  articles: ${courses + reading + source},`,
    `} as const`,
    ``,
    `export const PREVIEW_SAMPLES: readonly PreviewSample[] = [`,
    ...samples.map(
      (sample) =>
        `  {\n` +
        `    slug: ${JSON.stringify(sample.slug)},\n` +
        `    title: ${JSON.stringify(sample.title)},\n` +
        `    minutes: ${JSON.stringify(sample.minutes)},\n` +
        `    level: ${JSON.stringify(sample.level)},\n` +
        `    category: ${JSON.stringify(sample.category)},\n` +
        `    markdown: ${JSON.stringify(sample.markdown)},\n` +
        `  },`,
    ),
    `]`,
    ``,
  ].join('\n')

  return header + body
}

const wanted = await build()
const existing = await readFile(OUT, 'utf8').catch(() => null)

if (process.argv.includes('--check')) {
  if (existing === wanted) {
    console.log('[preview-samples] 样张模块与 content/ 一致')
    process.exit(0)
  }
  fail(
    '样张模块与 content/ 不一致（样张清单或正文改过却没重新生成）。\n' +
      '跑 node scripts/gen-preview-samples.mjs 后提交 frontend/apps/app/src/preview-samples.generated.ts',
  )
}

if (existing === wanted) {
  console.log('[preview-samples] 无变化')
  process.exit(0)
}
await writeFile(OUT, wanted, 'utf8')
console.log(`[preview-samples] 已写入 ${resolve(OUT)}（${wanted.length} 字节）`)
