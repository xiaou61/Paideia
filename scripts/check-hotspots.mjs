#!/usr/bin/env node
/**
 * 热点文件清单：把"该拆哪些文件"变成一条有依据的判断，而不是照体积排行榜动手。
 *
 * 为什么需要：仓库里最大的几个文件（InterviewPage 49.9KB、HomePage 46.8KB、CampService
 * 44.7KB、OpsEvidenceCollector 37.3KB）看着都想拆，但体积本身不是拆的理由——**改得频繁**
 * 才是。一个 60KB 但三个月没动过的文件，拆它只会把一次没必要的重构风险摊到当期；而一个
 * 25KB 每两周改一次的文件，才是每次改动都在付"上下文太散"的税。
 *
 * 判据（沿用 .agent 里定下的那条）：30 天内改 ≥3 次 **且** >25KB 才算热点；单文件 >60KB
 * 无论改多勤都该切一刀。切法见输出末尾的三刀。
 *
 * 用法：
 *   node scripts/check-hotspots.mjs                  # 30 天窗口，≥3 次，>25KB
 *   node scripts/check-hotspots.mjs --since 90 --min-changes 2 --size 20
 *   node scripts/check-hotspots.mjs --fail            # 超过单文件上限就以 1 退出（CI 用）
 *   node scripts/check-hotspots.mjs --json            # 写 output/hotspots.json
 */

import { execFileSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import process from 'node:process'

const ROOT = path.resolve(import.meta.dirname, '..')
const CODE_EXT = new Set(['.java', '.ts', '.tsx', '.js'])
const SKIP_DIRS = new Set([
  'node_modules',
  'dist',
  'target',
  'coverage',
  '.git',
  '.worktrees',
  '.codegraph',
  'test-results',
  'playwright-report',
])

function parseArgs(argv) {
  const options = { since: 30, minChanges: 3, size: 25, cap: 60, fail: false, json: false, top: 20 }
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i]
    if (arg === '--since') options.since = Number(argv[++i])
    else if (arg === '--min-changes') options.minChanges = Number(argv[++i])
    else if (arg === '--size') options.size = Number(argv[++i])
    else if (arg === '--cap') options.cap = Number(argv[++i])
    else if (arg === '--top') options.top = Number(argv[++i])
    else if (arg === '--fail') options.fail = true
    else if (arg === '--json') options.json = true
    else if (arg === '--help' || arg === '-h') {
      console.log(
        '用法：node scripts/check-hotspots.mjs [--since 30] [--min-changes 3] [--size 25] [--cap 60] [--fail] [--json]',
      )
      process.exit(0)
    } else {
      console.error(`未知参数：${arg}`)
      process.exit(2)
    }
  }
  return options
}

/** 一次 git log 拿到窗口内所有改动过的文件与次数。逐文件查 git log 在这个量级上要几十分钟。 */
function changeCounts(sinceDays) {
  const since = `${sinceDays} days ago`
  let out = ''
  try {
    out = execFileSync('git', ['log', `--since=${since}`, '--name-only', '--pretty=format:'], {
      cwd: ROOT,
      encoding: 'utf8',
      maxBuffer: 64 * 1024 * 1024,
    })
  } catch (error) {
    console.error('[hotspots] 读 git 历史失败（浅克隆？）：', error.message)
    process.exit(2)
  }
  const counts = new Map()
  for (const line of out.split('\n')) {
    const file = line.trim()
    if (!file) continue
    counts.set(file, (counts.get(file) ?? 0) + 1)
  }
  return counts
}

function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (SKIP_DIRS.has(entry.name)) continue
      // frontend/apps/app/public/source/ 是源码解读页托管给浏览器看的第三方源码样本
      // （mybatis 之类的整份工程），不是我们写的代码，既不拆也不该占用体积预算的注意力。
      if (entry.name === 'source' && path.basename(dir) === 'public') continue
      walk(path.join(dir, entry.name), out)
    } else if (CODE_EXT.has(path.extname(entry.name))) {
      out.push(path.join(dir, entry.name))
    }
  }
  return out
}

const kb = (bytes) => Number((bytes / 1024).toFixed(1))
const pad = (text, width) => String(text) + ' '.repeat(Math.max(0, width - String(text).length))

function main() {
  const options = parseArgs(process.argv.slice(2))
  const counts = changeCounts(options.since)

  const files = []
  for (const base of ['backend', 'frontend']) {
    const dir = path.join(ROOT, base)
    if (!fs.existsSync(dir)) continue
    for (const file of walk(dir)) {
      const rel = path.relative(ROOT, file).split(path.sep).join('/')
      const sizeKB = kb(fs.statSync(file).size)
      files.push({ file: rel, sizeKB, changes: counts.get(rel) ?? 0 })
    }
  }

  const hotspots = files
    .filter((f) => f.changes >= options.minChanges && f.sizeKB > options.size)
    .sort((a, b) => b.changes - a.changes || b.sizeKB - a.sizeKB)
  // 测试文件单独看：集成测试本来就是"一张长表"（ApiWalkthroughTest 80KB 那张端点表），
  // 切它未必更好；所以它出现在清单里，但 --fail 只对产出代码生效。
  const isTestFile = (file) => /(^|\/)src\/test\//.test(file) || /Test\.java$/.test(file) || /(^|\/)e2e\//.test(file)
  const oversize = files.filter((f) => f.sizeKB > options.cap).sort((a, b) => b.sizeKB - a.sizeKB)
  const oversizeProd = oversize.filter((f) => !isTestFile(f.file))
  const biggestIdle = files
    .filter((f) => f.sizeKB > options.size && f.changes < options.minChanges)
    .sort((a, b) => b.sizeKB - a.sizeKB)
    .slice(0, 5)

  console.log(
    `[hotspots] 窗口 ${options.since} 天｜热点判据：改 ≥${options.minChanges} 次 且 >${options.size}KB｜单文件上限 ${options.cap}KB`,
  )
  console.log(`[hotspots] 扫描 ${files.length} 个源码文件`)

  console.log('')
  console.log(`热点文件（${hotspots.length} 个）：`)
  if (hotspots.length === 0) {
    console.log('  无。窗口内没有"又大又常改"的文件——这时拆任何文件都只是把风险换成整齐。')
  } else {
    console.log(`  ${pad('改动次数', 10)}${pad('体积', 10)}文件`)
    for (const f of hotspots.slice(0, options.top)) {
      console.log(`  ${pad(f.changes, 10)}${pad(`${f.sizeKB}KB`, 10)}${f.file}`)
    }
  }

  if (biggestIdle.length > 0) {
    console.log('')
    console.log('大但没怎么改（体积不是拆的理由，列出来只是别被体积排行榜带偏）：')
    for (const f of biggestIdle) {
      console.log(`  ${pad(`${f.sizeKB}KB`, 10)}${pad(`${f.changes} 次`, 10)}${f.file}`)
    }
  }

  if (oversize.length > 0) {
    console.log('')
    console.log(`超过单文件上限 ${options.cap}KB（${oversize.length} 个；带 test 标记的是测试文件，不参与 --fail）：`)
    for (const f of oversize) {
      const tag = isTestFile(f.file) ? '  [test]' : ''
      console.log(`  ${pad(`${f.sizeKB}KB`, 10)}${pad(`${f.changes} 次`, 10)}${f.file}${tag}`)
    }
  }

  if (options.json) {
    fs.mkdirSync(path.join(ROOT, 'output'), { recursive: true })
    fs.writeFileSync(
      path.join(ROOT, 'output/hotspots.json'),
      `${JSON.stringify(
        {
          generatedAt: new Date().toISOString(),
          sinceDays: options.since,
          rule: { minChanges: options.minChanges, sizeKB: options.size, capKB: options.cap },
          scanned: files.length,
          hotspots: hotspots.slice(0, 100),
          oversize: oversize.slice(0, 100),
          biggestIdle,
        },
        null,
        2,
      )}\n`,
    )
    console.log('')
    console.log('[hotspots] 报告：output/hotspots.json')
  }

  if (hotspots.length > 0) {
    console.log('')
    console.log('[hotspots] 拆法（按这个顺序切，别按行数均分）：')
    console.log('  1. 状态机 → 单独一个 hook/服务：所有 useState 簇、加载与错误分支、派生值。')
    console.log('     （前端是 useXxxState；后端是领域服务，把"谁在什么条件下能改"收进来）')
    console.log('  2. 取数 → 单独一层：请求、缓存、重试、分页参数。它变化最频繁，且和呈现无关。')
    console.log('  3. 呈现 → 拆子组件：纯 props 进、事件出，不碰取数也不碰状态迁移。')
    console.log('  切完看 diff：每一步都该能单独跑测试；拆完体积没降说明只是搬了位置。')
  }

  if (options.fail && oversizeProd.length > 0) {
    console.error('')
    console.error(`[hotspots] 不通过：${oversizeProd.length} 个产出代码文件超过 ${options.cap}KB。`)
    for (const f of oversizeProd) console.error(`  ${f.sizeKB}KB  ${f.file}`)
    process.exit(1)
  }
}

main()
