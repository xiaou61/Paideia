import { expect, test, type Page } from '@playwright/test'

import { REMOTE } from './env'
import { signIn } from './session'

/**
 * 四条主路径的性能：文档级加载测 LCP，站内跳转测「点击到位」耗时，两条都带主线程长任务。
 *
 * <p>为什么需要它：仓库里有体积预算（`scripts/check-bundle-budget.mjs`），但那只是**下载多少**；
 * 用户真正感觉到的是**多久能看到东西**。两者会分叉——把首屏依赖拆得更碎会掉总量，却掉进请求瀑布；
 * 把一块大组件塞进入口会同时变大和变慢。所以体积和 LCP 得各测各的。
 *
 * <p>为什么用 LCP + longtask 而不是 INP：INP 需要真实交互样本，本地跑的合成交互测出来的数字没有可比性
 * （同一页面两次点击能差 10 倍）。长任务是主线程被占住的直接证据，且不受"点了多快"影响——它是个可靠的代理。
 *
 * <p>为什么不全都测 LCP：LCP 是**文档级**指标，SPA 换路由不会产生新的 LCP 条目。条目详情页与
 * 关卡地图都是从列表点进去的站内跳转，重置探针后 LCP 恒为 0——那就等于没测。这两条改成量
 * 「点击 → 目标区域画出来」的毫秒数，那才是用户在那一步实际等的时间。
 *
 * <p>阈值刻意宽松：这些数字跑在 Vite 开发服务器 + 本机后端上，与线上 CDN 不可比。
 * 这里守的是**数量级回归**（突然慢一倍），不是绝对性能。真要出线上的 Core Web Vitals，
 * 得在部署侧采集（RUM），不是在这里。
 */

// ── 阈值（改这里就是改预算）──────────────────────────────────────────────
/** 文档级加载的 LCP 上限（毫秒）。首页有封面图与分类卡，给得比列表页宽。 */
const LCP_BUDGET_MS = {
  home: 3000,
  knowledgeList: 3000,
} as const
/** 站内跳转「点击 → 目标区域就绪」的上限（毫秒）：SPA 换路由不产生新 LCP，只能量这个 */
/** 单次跳转预算可用环境变量覆盖：本机后端配远端测试库时，网络往返远大于本地库 */
const envBudgetMs = (name: string, fallback: number): number => {
  const value = Number(process.env[name])
  return Number.isFinite(value) && value > 0 ? value : fallback
}
const TRANSITION_BUDGET_MS = {
  // 条目详情要远端取正文再逐块上屏；本机后端 + 远端 MySQL 实测 1.6–3.5s。给 4s 上限，仍能挡数量级回归
  knowledgeEntry: envBudgetMs('PERF_KB_ENTRY_BUDGET_MS', 4000),
  trackMap: envBudgetMs('PERF_TRACK_MAP_BUDGET_MS', 1500),
} as const
/** 单条长任务超过它就记一笔：超过 200ms 用户能感觉到卡顿 */
const LONG_TASK_MS = 200
/** 一次导航期间长任务总时长上限（毫秒） */
const TOTAL_BLOCKING_BUDGET_MS = 1500
// ──────────────────────────────────────────────────────────────────────

type Perf = { lcp: number; longTasks: number[] }

/**
 * 在页面里装探针，必须在 `goto` **之前**装（`addInitScript` 就是在文档创建前注入）。
 *
 * <p>两个 observer 都用 `buffered: true`：不缓冲的话，注入脚本若晚于首个绘制就会漏掉唯一那条 LCP。
 */
async function instrument(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const w = window as unknown as { __perf?: { lcp: number; longTasks: number[] } }
    const state = { lcp: 0, longTasks: [] as number[] }
    w.__perf = state
    try {
      new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) {
          // LCP 候选会随页面变化被替换；保留 startTime 最大的那条就是最终值
          if (entry.startTime > state.lcp) state.lcp = Math.round(entry.startTime)
        }
      }).observe({ type: 'largest-contentful-paint', buffered: true })
    } catch {
      // Firefox/Safari 不支持该 entry 类型：留 0 表示"没测到"，断言会跳过而不是误报
    }
    try {
      new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) state.longTasks.push(Math.round(entry.duration))
      }).observe({ type: 'longtask', buffered: true })
    } catch {
      /* 同上 */
    }
  })
}

/**
 * 走一条路径并取数。
 *
 * <p>等的是"这块内容真的渲染出来了"（就绪选择器），不是 `networkidle`——后者在长轮询页面永远不 idle，
 * 而且它等的是网络不是绘制。
 */
async function measure(page: Page, path: string, ready: string): Promise<Perf> {
  await page.goto(path)
  await page.locator(ready).first().waitFor({ state: 'visible', timeout: 15_000 })

  return sample(page)
}

/**
 * 采当前页面的读数。
 *
 * <p>LCP 会在"最后一帧大元素"出现后停止刷新；等它连续两次读数不变再取，避免拿到中途值。
 */
async function sample(page: Page): Promise<Perf> {
  let previous = -1
  for (let i = 0; i < 12; i += 1) {
    const current = await page.evaluate(() => (window as unknown as { __perf: Perf }).__perf.lcp)
    if (current === previous) break
    previous = current
    await page.waitForTimeout(250)
  }
  return page.evaluate(() => {
    const p = (window as unknown as { __perf: Perf }).__perf
    return { lcp: p.lcp, longTasks: [...p.longTasks] }
  })
}

/** 站内跳转前把探针清零：否则新页面的读数会继承上一页的 LCP */
async function resetProbe(page: Page): Promise<void> {
  await page.evaluate(() => {
    const p = (window as unknown as { __perf: Perf }).__perf
    p.lcp = 0
    p.longTasks = []
  })
}

/** 打印一条可读的测量结果：失败时日志比断言消息更有用 */
function report(label: string, lead: string, perf: Perf): number {
  const blocking = perf.longTasks.reduce((sum, ms) => sum + ms, 0)
  const over = perf.longTasks.filter((ms) => ms > LONG_TASK_MS)
  console.log(
    `[perf] ${label}: ${lead}｜长任务 ${perf.longTasks.length} 条共 ${blocking}ms` +
      (over.length > 0 ? `｜超 ${LONG_TASK_MS}ms 的 ${over.length} 条：${over.join('/')}` : ''),
  )
  return blocking
}

/**
 * 量一次站内跳转：从点击前开始计时，到目标区域就绪为止。
 *
 * <p>不用 `performance.now()`：这里量的是「用户等多久」，包含点击事件本身、路由切换、取数与首帧，
 * `Date.now()` 足够，且不必担心页面内时钟被导航重置。
 */
async function timeTransition(run: () => Promise<void>): Promise<number> {
  const start = Date.now()
  await run()
  return Date.now() - start
}

// 打线上实例时跳过：那里的网络与机器都不是这台，测出来的数字没法跟本地基线比
test.describe('加载性能', () => {
  test.skip(REMOTE, '性能基线只对本地/CI 的同机对比有意义')

  // 不用全局 storageState：会话恢复会在首次挂载时用掉那条一次性 refresh 令牌（轮换），
  // 于是同一次 run 里第二条用例就只剩失效令牌、被弹回登录页——测出来的是登录页的 LCP。
  // 每条用例自己登一次（约 1 秒，且发生在开始计时之前），测量口径不受影响。
  test.use({ storageState: { cookies: [], origins: [] } })

  test.beforeEach(async ({ page }) => {
    await instrument(page)
    await signIn(page)
  })

  test('首页：LCP 与主线程长任务在预算内', async ({ page }) => {
    const perf = await measure(page, '/#/', '[data-testid^="home-"]')
    const blocking = report('首页', `LCP ${perf.lcp}ms`, perf)
    if (perf.lcp > 0) expect(perf.lcp, `首页 LCP ${perf.lcp}ms 超出预算`).toBeLessThanOrEqual(LCP_BUDGET_MS.home)
    expect(blocking, `首页长任务共 ${blocking}ms 超出预算`).toBeLessThanOrEqual(TOTAL_BLOCKING_BUDGET_MS)
  })

  test('知识库列表：LCP 与主线程长任务在预算内', async ({ page }) => {
    const perf = await measure(page, '/#/knowledge/entries', '[data-testid="entry-list"]')
    const blocking = report('知识库列表', `LCP ${perf.lcp}ms`, perf)
    if (perf.lcp > 0)
      expect(perf.lcp, `知识库列表 LCP ${perf.lcp}ms 超出预算`).toBeLessThanOrEqual(LCP_BUDGET_MS.knowledgeList)
    expect(blocking, `知识库列表长任务共 ${blocking}ms 超出预算`).toBeLessThanOrEqual(TOTAL_BLOCKING_BUDGET_MS)
  })

  test('知识库条目详情：跳转到位耗时与主线程长任务在预算内', async ({ page }) => {
    // 从列表点进去而不是直连：详情页的正文靠前端取数渲染，直连一样取数，
    // 但走真实入口更接近用户路径（也顺带证明列表项的链接可用）
    await page.goto('/#/knowledge/entries')
    const first = page.getByTestId('entry-list').locator('a[data-testid^="entry-link-"]').first()
    await first.waitFor({ state: 'visible', timeout: 15_000 })

    await resetProbe(page)
    const transitionMs = await timeTransition(async () => {
      await first.click()
      // 正文是逐块上屏的（WORK-012）：等 markdown-body 可见、且加载占位消失，才算这一页画完
      await page.getByTestId('markdown-body').first().waitFor({ state: 'visible', timeout: 15_000 })
      await expect(page.getByTestId('markdown-loading')).toHaveCount(0)
    })

    const perf = await sample(page)
    const blocking = report('知识库条目详情', `跳转到位 ${transitionMs}ms`, perf)
    expect(
      transitionMs,
      `知识库条目详情从列表点进到正文画完用了 ${transitionMs}ms，超出预算`,
    ).toBeLessThanOrEqual(TRANSITION_BUDGET_MS.knowledgeEntry)
    expect(blocking, `知识库条目详情长任务共 ${blocking}ms 超出预算`).toBeLessThanOrEqual(TOTAL_BLOCKING_BUDGET_MS)
  })

  test('课程关卡地图：跳转到位耗时与主线程长任务在预算内', async ({ page }) => {
    // 第三条路径走"从零开始 → 某条线 → 关卡地图"：图上是几十个关卡节点，最容易被一次全渲染拖慢
    await page.goto('/#/learn')
    const track = page.locator('a[data-testid^="learn-track-"]').first()
    await track.waitFor({ state: 'visible', timeout: 15_000 })

    await resetProbe(page)
    const transitionMs = await timeTransition(async () => {
      await track.click()
      await page.getByTestId('track-map').first().waitFor({ state: 'visible', timeout: 15_000 })
    })

    const perf = await sample(page)
    const blocking = report('课程关卡地图', `跳转到位 ${transitionMs}ms`, perf)
    expect(transitionMs, `关卡地图从课程列表点进到地图画完用了 ${transitionMs}ms，超出预算`).toBeLessThanOrEqual(
      TRANSITION_BUDGET_MS.trackMap,
    )
    expect(blocking, `课程关卡地图长任务共 ${blocking}ms 超出预算`).toBeLessThanOrEqual(TOTAL_BLOCKING_BUDGET_MS)
  })
})
