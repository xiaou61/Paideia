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
    // 分不出职责/要求的方向只能给提及率。这条断言防的是「为了整齐把必备率算出来」——
    // 算得出来的那天，这个卡片就会重新出现「必备」两个字，测试会先红。
    await expect(page.getByTestId('job-market-direction-product')).toContainText('提及')
    await expect(page.getByTestId('job-market-direction-backend')).toContainText('必备')
    // 没抓全这件事必须显式写在页面上：一排卡片看起来"齐全"，局限不写就会被当成全集。
    await expect(page.getByTestId('job-market-pending')).toContainText('还没抓到')
  })
})
