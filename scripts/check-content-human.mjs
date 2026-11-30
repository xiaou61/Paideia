#!/usr/bin/env node
/**
 * 内容「人味门禁」：把"读得懂但作者不在场"变成一条能拦住新文章的线。
 *
 * 为什么需要：全库 480 篇里 79% 带「常见误区」、212 篇带「小结」，表面套话几乎为零但骨架高度
 * 统一。既往只靠 `audit-ai-flavor.mjs` 出工作清单——清单很好看，但没有任何东西阻止下一篇
 * 再按同一套骨架写出来。门禁解决的是"别继续变差"，不是"一次改好 480 篇"。
 *
 * 判定规则（存量按基线记账，只拦退步；没有基线记录的一律按新文章审）：
 *   1. 存量文章：分数比基线**更高**就算退步（改写了、分数降了，不需要更新基线）。
 *   2. 新文章：分数必须 ≤ 阈值（默认 4），且至少出现 1 次人味信号（我踩过/实测…）
 *      或 1 次硬证据（`SomeFile.java:123`、真实报错原文）。
 *      编造不出来的东西才拦得住模板；形容词再多也不算。
 *
 * 用法：
 *   node scripts/check-content-human.mjs                  # 门禁（CI 的 content-gates job 跑这个）
 *   node scripts/check-content-human.mjs --list 20        # 额外列出最该改的 20 篇
 *   node scripts/check-content-human.mjs --json           # 写 output/content-human.json
 *   node scripts/check-content-human.mjs --update         # 重写基线（改写完成后跑一次并提交）
 *
 * 退出码：0 通过；1 有退步或新文章不合格；2 用法/IO 错误。
 */

import { readdir, readFile, writeFile, mkdir } from 'node:fs/promises'
import path from 'node:path'
import process from 'node:process'

import { scoreText, skeletonOf } from './lib/ai-flavor-score.mjs'

const ROOT = process.cwd()
const BASELINE = '.agent/content-human-baseline.json'
const DEFAULT_THRESHOLD = 4

function parseArgs(argv) {
  const options = { list: 10, json: false, update: false, dir: 'content', threshold: null }
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i]
    if (arg === '--list') options.list = Number(argv[++i])
    else if (arg === '--json') options.json = true
    else if (arg === '--update') options.update = true
    else if (arg === '--dir') options.dir = argv[++i]
    else if (arg === '--threshold') options.threshold = Number(argv[++i])
    else if (arg === '--help' || arg === '-h') {
      console.log('用法：node scripts/check-content-human.mjs [--list N] [--json] [--update] [--dir 目录] [--threshold N]')
      process.exit(0)
    } else {
      console.error(`未知参数：${arg}`)
      process.exit(2)
    }
  }
  return options
}

async function* walk(dir) {
  for (const entry of await readdir(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) yield* walk(full)
    // README 是目录说明，不是文章：它的写法本来就跟正文不同，一起打分只会制造噪声。
    else if (entry.name.endsWith('.md') && entry.name !== 'README.md') yield full
  }
}

async function loadBaseline() {
  try {
    const raw = await readFile(path.join(ROOT, BASELINE), 'utf8')
    const parsed = JSON.parse(raw)
    return parsed
  } catch {
    return null
  }
}

function pad(text, width) {
  // 中文按两格宽计算，否则表格会歪。
  const wide = [...String(text)].reduce((sum, ch) => sum + (/[\u4e00-\u9fff\uff00-\uffef]/.test(ch) ? 2 : 1), 0)
  return String(text) + ' '.repeat(Math.max(0, width - wide))
}

async function main() {
  const options = parseArgs(process.argv.slice(2))
  const baseline = await loadBaseline()
  const threshold = options.threshold ?? baseline?.threshold ?? DEFAULT_THRESHOLD

  const articles = []
  for await (const file of walk(path.join(ROOT, options.dir))) {
    const text = await readFile(file, 'utf8')
    const scored = scoreText(text)
    articles.push({
      file: path.relative(ROOT, file).split(path.sep).join('/'),
      score: scored.value,
      headings: scored.headings,
      humanHits: scored.humanHits,
      evidenceHits: scored.evidenceHits,
      templateHits: scored.templateHits,
      bytes: Buffer.byteLength(text),
      skeleton: skeletonOf(text),
      reasons: scored.reasons,
    })
  }

  if (articles.length === 0) {
    console.error(`[content-human] ${options.dir} 下没有找到文章，检查 --dir 是否正确`)
    process.exit(2)
  }

  // ---- --update：重写基线。只在"这一轮确实改好了"之后跑，别把它当成让 CI 变绿的手段 ----
  if (options.update) {
    const files = {}
    for (const a of articles) files[a.file] = a.score
    const payload = {
      $comment:
        '内容人味基线：存量文章按自己当前的分数记账，门禁只拦"退步"。数值越大越像模板，≤0 通常是好书评/源码解读。改写一批文章之后用 node scripts/check-content-human.mjs --update 重写并一起提交。',
      threshold,
      generatedAt: new Date().toISOString(),
      articleCount: articles.length,
      overThreshold: articles.filter((a) => a.score > threshold).length,
      files,
    }
    await mkdir(path.join(ROOT, path.dirname(BASELINE)), { recursive: true })
    await writeFile(path.join(ROOT, BASELINE), `${JSON.stringify(payload, null, 2)}\n`, 'utf8')

    const previous = baseline?.files ?? {}
    const improved = Object.entries(files).filter(([file, score]) => previous[file] !== undefined && score < previous[file])
    const regressed = Object.entries(files).filter(([file, score]) => previous[file] !== undefined && score > previous[file])
    const added = Object.keys(files).filter((file) => previous[file] === undefined)
    const removed = Object.keys(previous).filter((file) => files[file] === undefined)
    console.log(`[content-human] 基线已重写：${articles.length} 篇，阈值 ${threshold}，超阈值 ${payload.overThreshold} 篇。`)
    console.log(
      `[content-human] 相对上一版：好 ${improved.length} 篇、退步 ${regressed.length} 篇、新增 ${added.length} 篇、消失 ${removed.length} 篇。`,
    )
    if (regressed.length > 0) {
      console.log('[content-human] 退步的（这次改得更模板了，回头看一眼）：')
      for (const [file, score] of regressed.slice(0, 10)) console.log(`  ${previous[file]} → ${score}  ${file}`)
    }
    return
  }

  // ---- 门禁判定 ----
  const violations = []
  const fresh = []
  for (const a of articles) {
    const base = baseline?.files?.[a.file]
    if (base === undefined) {
      fresh.push(a)
      if (a.score > threshold) {
        violations.push({
          type: 'new-over-threshold',
          file: a.file,
          score: a.score,
          message: `新文章分数 ${a.score} > 阈值 ${threshold}`,
        })
      } else if (a.humanHits + a.evidenceHits === 0) {
        violations.push({
          type: 'new-no-evidence',
          file: a.file,
          score: a.score,
          message: '新文章没有任何人味信号或硬证据（既没有"我踩过/实测"这类第一人称经历，也没有可核对的报错与文件行号）',
        })
      }
    } else if (a.score > base) {
      violations.push({
        type: 'regression',
        file: a.file,
        score: a.score,
        base,
        message: `分数从基线 ${base} 涨到 ${a.score}：这次改动让它更像模板了`,
      })
    }
  }

  const overThreshold = articles.filter((a) => a.score > threshold)
  const worst = [...articles].sort((a, b) => b.score - a.score || b.bytes - a.bytes)

  // 骨架雷同：同一个小节序列反复出现，说明"每篇都长一样"——这是单篇看不出、全文库才显形的东西。
  const skeletons = new Map()
  for (const a of articles) {
    if (!a.skeleton) continue
    skeletons.set(a.skeleton, (skeletons.get(a.skeleton) ?? 0) + 1)
  }
  const topSkeletons = [...skeletons.entries()].sort((a, b) => b[1] - a[1]).slice(0, 3)

  console.log('[content-human] 内容人味门禁')
  console.log(`  文章 ${articles.length} 篇（${options.dir}/）`)
  console.log(`  阈值 ${threshold}；超阈值 ${overThreshold.length} 篇（存量按基线记账，不因存量失败）`)
  console.log(
    `  基线 ${baseline ? `${baseline.articleCount} 篇 / ${baseline.generatedAt?.slice(0, 10) ?? '未知日期'}` : '缺失（此时所有文章都按新文章审）'}`,
  )
  console.log(`  本轮新文章 ${fresh.length} 篇`)
  if (topSkeletons.length > 0) {
    console.log('  最常见的骨架（小节序列）：')
    for (const [skeleton, count] of topSkeletons) {
      console.log(`    ${String(count).padStart(4)} 篇  ${skeleton}`)
    }
  }
  if (options.list > 0 && worst.length > 0) {
    console.log(`  最该改的 ${Math.min(options.list, worst.length)} 篇：`)
    for (const a of worst.slice(0, options.list)) {
      console.log(
        `    ${String(a.score).padStart(3)}  ${pad(a.file, 46)} ${a.reasons.slice(0, 3).join(' ')}`,
      )
    }
  }

  if (options.json) {
    await mkdir(path.join(ROOT, 'output'), { recursive: true })
    await writeFile(
      path.join(ROOT, 'output/content-human.json'),
      `${JSON.stringify(
        {
          generatedAt: new Date().toISOString(),
          threshold,
          articleCount: articles.length,
          overThreshold: overThreshold.length,
          freshCount: fresh.length,
          topSkeletons: topSkeletons.map(([skeleton, count]) => ({ skeleton, count })),
          violations,
          worst: worst.slice(0, 30).map((a) => ({ file: a.file, score: a.score, reasons: a.reasons })),
        },
        null,
        2,
      )}\n`,
      'utf8',
    )
    console.log('  报告：output/content-human.json')
  }

  if (violations.length > 0) {
    console.error('')
    console.error(`[content-human] 不通过：${violations.length} 处。`)
    for (const v of violations) {
      console.error(`  ✗ ${v.file}`)
      console.error(`    ${v.message}`)
    }
    console.error('')
    console.error('[content-human] 怎么改（按性价比排）：')
    console.error('  1. 删掉能整段搬去任何一篇的栏目：「常见误区」「小结」「带走一句」这类标题本身')
    console.error('    就是模板——把里面真有用的那一条挪进正文，其余删掉。')
    console.error('  2. 加一段只有你能写的：哪次踩了坑、报错原文是什么、当时怎么排掉的。')
    console.error('     一行 `SomeFile.java:123` 或一段真实堆栈，比十个形容词都值。')
    console.error('  3. 存量文章改好了不用动基线；只有确认"这一轮整体不再退步"时才 --update。')
    process.exit(1)
  }

  console.log('[content-human] 通过：没有退步，也没有不合格的新文章。')
}

await main()
