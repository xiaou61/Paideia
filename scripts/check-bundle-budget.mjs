#!/usr/bin/env node
/**
 * 学习者端产物体积预算（CI 的 frontend-budget job 跑它，也可以本机手动跑）。
 *
 * 为什么需要：`frontend/apps/app/dist` 一度长到 17.5MB / 422 个 js chunk，而仓库里既没有
 * 体积预算也没有 LCP 采集——涨 1MB 和涨 10KB 在评审里看起来完全一样，等到有人抱怨"首页
 * 打开慢"时已经找不到是哪次提交涨的。这条脚本把"现在多大"变成一组有上限的数字。
 *
 * 判据刻意选**原始字节**而不是 gzip：gzip 结果随 Node 的 zlib 版本浮动，同一份产物在不同
 * 环境会算出不同数字，那样预算就成了随机数。gzip 只作为上下文打印（看传输量），不参与判定。
 *
 * 用法：
 *   node scripts/check-bundle-budget.mjs                       # 默认读 frontend/apps/app/dist
 *   node scripts/check-bundle-budget.mjs --dist <目录>
 *   node scripts/check-bundle-budget.mjs --json                # 额外写 output/bundle-budget.json
 *   node scripts/check-bundle-budget.mjs --list 10             # 打印前 10 大的 chunk
 *
 * 退出码：0 全部在上限内；1 有指标超限；2 产物缺失或预算文件读不到（先构建再检查）。
 */

import { gzipSync } from 'node:zlib'
import fs from 'node:fs'
import path from 'node:path'
import process from 'node:process'

const ROOT = path.resolve(import.meta.dirname, '..')

function parseArgs(argv) {
  const opts = {
    dist: path.join(ROOT, 'frontend/apps/app/dist'),
    budgets: path.join(ROOT, 'frontend/budgets.json'),
    json: false,
    list: 5,
  }
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i]
    if (arg === '--dist') opts.dist = path.resolve(argv[++i])
    else if (arg === '--budgets') opts.budgets = path.resolve(argv[++i])
    else if (arg === '--json') opts.json = true
    else if (arg === '--list') opts.list = Number(argv[++i])
    else if (arg === '--help' || arg === '-h') {
      console.log('用法：node scripts/check-bundle-budget.mjs [--dist <目录>] [--budgets <文件>] [--json] [--list N]')
      process.exit(0)
    } else {
      console.error(`未知参数：${arg}`)
      process.exit(2)
    }
  }
  return opts
}

function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) walk(full, out)
    else out.push(full)
  }
  return out
}

const kb = (bytes) => Math.round(bytes / 1024)
const mb = (bytes) => Number((bytes / 1024 / 1024).toFixed(2))

function measure(distDir) {
  if (!fs.existsSync(distDir)) {
    console.error(`[bundle-budget] 找不到产物目录：${distDir}`)
    console.error('[bundle-budget] 先构建：pnpm --filter @paideia/app build（在 frontend/ 下）')
    process.exit(2)
  }

  const files = walk(distDir).map((file) => ({
    file,
    rel: path.relative(distDir, file).split(path.sep).join('/'),
    size: fs.statSync(file).size,
  }))

  const js = files.filter((f) => f.rel.endsWith('.js'))
  const css = files.filter((f) => f.rel.endsWith('.css'))
  const total = files.reduce((sum, f) => sum + f.size, 0)
  const jsTotal = js.reduce((sum, f) => sum + f.size, 0)

  // 入口 chunk 以 index.html 真正引用的那个为准；取不到时退回 assets/index-*.js 里最大的一个。
  let entry = null
  const htmlPath = path.join(distDir, 'index.html')
  if (fs.existsSync(htmlPath)) {
    const html = fs.readFileSync(htmlPath, 'utf8')
    const refs = [...html.matchAll(/(?:src|href)="\.?\/?([^"]+\.js)"/g)].map((m) => m[1])
    const candidates = refs
      .map((ref) => js.find((f) => f.rel === ref))
      .filter(Boolean)
      .sort((a, b) => b.size - a.size)
    if (candidates.length > 0) entry = candidates[0]
  }
  if (!entry) {
    entry = js
      .filter((f) => /^assets\/index-.*\.js$/.test(f.rel))
      .sort((a, b) => b.size - a.size)[0] ?? null
  }

  const largest = [...js].sort((a, b) => b.size - a.size)
  const gzipOf = (f) => (f ? gzipSync(fs.readFileSync(f.file)).length : 0)

  return {
    files,
    js,
    css,
    total,
    jsTotal,
    entry,
    largest,
    metrics: {
      totalMB: mb(total),
      jsTotalMB: mb(jsTotal),
      entryKB: entry ? kb(entry.size) : 0,
      largestChunkKB: largest[0] ? kb(largest[0].size) : 0,
      cssKB: kb(css.reduce((sum, f) => sum + f.size, 0)),
      chunkCount: js.length,
    },
    gzipKB: {
      entry: entry ? kb(gzipOf(entry)) : 0,
      largest: largest[0] ? kb(gzipOf(largest[0])) : 0,
    },
  }
}

function main() {
  const opts = parseArgs(process.argv.slice(2))

  if (!fs.existsSync(opts.budgets)) {
    console.error(`[bundle-budget] 找不到预算文件：${opts.budgets}`)
    process.exit(2)
  }
  const config = JSON.parse(fs.readFileSync(opts.budgets, 'utf8'))
  const budgets = config.budgets ?? {}

  const m = measure(opts.dist)

  // 指标字典：键 → [中文名, 当前值, 上限, 说明]
  const rows = [
    ['totalMB', '产物体积', m.metrics.totalMB, budgets.totalMB, 'MB'],
    ['jsTotalMB', 'JS 合计', m.metrics.jsTotalMB, budgets.jsTotalMB, 'MB'],
    ['entryKB', '入口 chunk', m.metrics.entryKB, budgets.entryKB, 'KB'],
    ['largestChunkKB', '最大单块', m.metrics.largestChunkKB, budgets.largestChunkKB, 'KB'],
    ['cssKB', 'CSS 合计', m.metrics.cssKB, budgets.cssKB, 'KB'],
    ['chunkCount', 'chunk 数', m.metrics.chunkCount, budgets.chunkCount, '个'],
  ]

  const over = []
  console.log(`[bundle-budget] 产物：${path.relative(ROOT, opts.dist) || opts.dist}`)
  console.log(`${'指标'.padEnd(14)}${'当前'.padStart(10)}${'上限'.padStart(10)}${'余量'.padStart(10)}  说明`)
  for (const [key, label, current, limit, unit] of rows) {
    const hasLimit = typeof limit === 'number'
    const slack = hasLimit ? limit - current : null
    const flag = hasLimit && current > limit ? ' ✗' : ''
    const currentText = `${current}${unit === '个' ? '' : unit}`
    const limitText = hasLimit ? `${limit}${unit === '个' ? '' : unit}` : '未设'
    const slackText = hasLimit ? `${slack > 0 ? '+' : ''}${Number(slack.toFixed(2))}` : '-'
    console.log(
      `${label.padEnd(14)}${currentText.padStart(10)}${limitText.padStart(10)}${slackText.padStart(10)}${flag}`,
    )
    if (hasLimit && current > limit) over.push({ key, label, current, limit, unit })
  }

  if (m.entry) {
    console.log(
      `[bundle-budget] 入口 ${m.entry.rel}：${kb(m.entry.size)}KB（gzip ${m.gzipKB.entry}KB）`,
    )
  }
  console.log(`[bundle-budget] 最大 ${Math.min(opts.list, m.largest.length)} 块（gzip 仅第一块给出）：`)
  for (const [index, f] of m.largest.slice(0, opts.list).entries()) {
    const gz = index === 0 ? `  gzip ${m.gzipKB.largest}KB` : ''
    console.log(`  ${String(kb(f.size)).padStart(6)}KB  ${f.rel}${gz}`)
  }

  if (opts.json) {
    const outDir = path.join(ROOT, 'output')
    fs.mkdirSync(outDir, { recursive: true })
    const outFile = path.join(outDir, 'bundle-budget.json')
    fs.writeFileSync(
      outFile,
      `${JSON.stringify(
        {
          generatedAt: new Date().toISOString(),
          dist: path.relative(ROOT, opts.dist).split(path.sep).join('/'),
          budgets,
          metrics: m.metrics,
          gzipKB: m.gzipKB,
          largest: m.largest.slice(0, 10).map((f) => ({ file: f.rel, size: f.size })),
          violations: over,
        },
        null,
        2,
      )}\n`,
    )
    console.log(`[bundle-budget] 报告：${path.relative(ROOT, outFile)}`)
  }

  if (over.length > 0) {
    console.error('')
    console.error('[bundle-budget] 超预算：')
    for (const item of over) {
      console.error(
        `  ${item.label} ${item.current}${item.unit} > 上限 ${item.limit}${item.unit}（超 ${Number((item.current - item.limit).toFixed(2))}）`,
      )
    }
    console.error('[bundle-budget] 处置：先看上面「最大 N 块」是哪一类涨的——')
    console.error('  · 新依赖整体进主包 → 改成动态 import（参照 GraphCanvas3D.tsx 里 import(\'3d-force-graph\')）')
    console.error('  · 语言高亮/图表之类的可选能力 → 按需加载，别进首屏')
    console.error('  · 确实是合理增长 → 在同一个提交里改 frontend/budgets.json，并写明为什么值这个大小')
    process.exit(1)
  }

  console.log('[bundle-budget] 全部在上限内。')
}

main()
