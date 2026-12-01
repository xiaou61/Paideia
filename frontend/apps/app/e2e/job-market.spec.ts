import { expect, test } from '@playwright/test'

import { clickNav, signIn } from './session'

/**
 * 岗位画像（2026-11-30）。
 *
 * <p>这一页没有接口、没有输入，数字全部来自打包进前端的快照（`src/job-market-data.ts`）。
 * 所以这里断的**不是数据对不对**（口径归生成脚本管），而是三件只有真跑起来才知道的事：
 * 入口通不通、两个方向的技能榜有没有真渲染出来、口径与局限说明还在不在。
 *
 * <p>最后一项最容易在后续重构里被当成"没用的文案"删掉，而删了之后页面照样渲染、
 * 照样好看——只是数字开始被误读。所以它值得一条断言。
 */
test.describe('岗位画像', () => {
  test.beforeEach(async ({ page }) => {
    await signIn(page)
  })

  test('从「求职」组进得去，每个方向的技能榜都画出来了', async ({ page }) => {
    await page.goto('/#/')
    await clickNav(page, 'learner-nav-job-market')

    await expect(page.getByRole('heading', { name: '岗位画像', level: 1 })).toBeVisible()
    await expect(page.getByTestId('job-market-overview')).toBeVisible()

    // 加方向就改这一行——技能榜空着不报错，只会安静地少一屏内容，
    // 这正是需要断言「条数」而不是「卡片存在」的原因。
    const directions = [
      'backend',
      'frontend',
      'client',
      'algorithm',
      'test',
      'ops',
      'data',
      'security',
      'product',
      'design',
      'embedded',
      'fullstack',
    ]
    for (const key of directions) {
      await expect(page.getByTestId(`job-market-direction-${key}`)).toBeVisible()
      const skills = page.getByTestId(`job-market-skills-${key}`).locator('li')
      expect(await skills.count()).toBeGreaterThanOrEqual(5)
    }
  })

  test('口径说明与「还没抓的方向」都在页面上', async ({ page }) => {
    await page.goto('/#/jobs')

    await expect(page.getByTestId('job-market-method')).toContainText('必备')
    // 语料来自两个字段口径不同的站，来源必须写在页面上，不能混成一行「N 条 JD」。
    await expect(page.getByTestId('job-market-sources')).toContainText('51job')
    await expect(page.getByTestId('job-market-direction-backend')).toContainText('必备')
    // 没抓全这件事必须显式写在页面上：一排卡片看起来"齐全"，局限不写就会被当成全集。
    // 这一段必须一直在：它要么点名还没抓的方向，要么声明「全抓完了」。
    // 让它随抓取进度消失，等于局限被悄悄删掉——测试就盯这一句。
    await expect(page.getByTestId('job-market-pending')).toContainText('个方向')
  })

  /**
   * 城市切换。
   *
   * <p>要断的是「切过去数字真的变了」，以及「没有数据的城市不会假装有」——
   * 后者是这类筛选最容易出的错：查不到就回落到全国值，页面上看着有数，实际是别处的。
   */
  test('切到深圳后后端卡片换成深圳的数，没有样本的城市明说样本不足', async ({ page }) => {
    await page.goto('/#/jobs')

    await expect(page.getByTestId('job-market-direction-backend')).toContainText('条 JD')

    await page.getByTestId('job-market-city-深圳').click()
    await expect(page.getByTestId('job-market-direction-backend')).toContainText('296 条 JD · 深圳')

    // 成都有 466 条，但后端只有 9 条——低于阈值就该整块不给数。
    await page.getByTestId('job-market-city-成都').click()
    await expect(page.getByTestId('job-market-direction-backend')).toContainText('样本不足')
    await expect(page.getByTestId('job-market-direction-frontend')).toContainText('60 条 JD · 成都')

    // 切回全国，数字必须回来。
    await page.getByTestId('job-market-city-all').click()
    await expect(page.getByTestId('job-market-direction-backend')).toContainText('626 条 JD')
  })

  test('简历对照的开关在，默认不请求', async ({ page }) => {
    await page.goto('/#/jobs')
    await expect(page.getByRole('button', { name: '对照我的简历' })).toBeVisible()
    // 默认没开，卡片上就不该有对照块——页面首屏仍然是纯静态数据。
    await expect(page.getByTestId('job-market-match-backend')).toHaveCount(0)
  })
})
