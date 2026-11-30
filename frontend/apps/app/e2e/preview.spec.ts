import { expect, test } from '@playwright/test'

/**
 * 免登录试读页（`/#/preview`）。
 *
 * <p>这一页只有匿名访客会走：它是「第一屏在讲什么」的答案，所以三条断言都围绕
 * <b>不登录能不能真的读到东西</b>——能停留（不被登录门弹走）、三篇样张正文真的渲染出来、
 * 读完之后有去注册的路。
 *
 * <p>刻意断言语义而不是数字：「478 篇」这种数每个月都在变，钉死它只会让人每周改测试；
 * 真正会坏的是「正文没渲染」「被弹回登录页」「CTA 链接写错」。
 */
test.describe('免登录试读', () => {
  // 不用全局登录态：这一页的全部意义就是「没登录也能看」。
  test.use({ storageState: { cookies: [], origins: [] } })

  test('未登录能停在试读页并读到样张正文', async ({ page }) => {
    await page.goto('/#/preview')

    await expect(page.getByTestId('preview-page')).toBeVisible()
    // 关键反面断言：没有被登录门弹走（弹走时这里会出现登录表单）。
    await expect(page.getByTestId('login-identifier')).toHaveCount(0)

    // 三篇样张的标题都列在页签里。
    const tabs = page.getByTestId('preview-tabs').getByRole('button')
    await expect(tabs).toHaveCount(3)

    // 正文真的渲染了：MarkdownBody 至少产出两个标题（样例文章都有若干小节）。
    const headings = page.getByTestId('preview-body').getByRole('heading')
    expect(await headings.count()).toBeGreaterThan(1)

    // 站内规模来自 content/ 的实际篇数，至少是三位数（2019 这种离谱值说明生成脚本读错了目录）。
    const totals = await page.getByTestId('preview-totals').innerText()
    const articles = Number(/(\d+) 篇/.exec(totals)?.[1] ?? 0)
    expect(articles).toBeGreaterThan(99)
  })

  test('切换页签会换掉正文', async ({ page }) => {
    await page.goto('/#/preview')
    const body = page.getByTestId('preview-body')
    await expect(body).toBeVisible()
    const first = await body.innerText()

    await page.getByTestId('preview-tab-1').click()
    await expect(page.getByTestId('preview-tab-1')).toHaveAttribute('aria-pressed', 'true')
    await expect
      .poll(async () => (await body.innerText()).slice(0, 80), { timeout: 10_000 })
      .not.toBe(first.slice(0, 80))
  })

  test('读完之后有去注册与登录的路', async ({ page }) => {
    await page.goto('/#/preview')

    const register = page.getByTestId('preview-cta-register')
    const login = page.getByTestId('preview-cta-login')
    await expect(register).toHaveAttribute('href', '#/register')
    await expect(login).toHaveAttribute('href', '#/login')

    // 点进去真的落到注册页（hash 路由，等 URL 变化比等元素稳）。
    await register.click()
    await expect(page).toHaveURL(/#\/register/)
  })

  test('登录页有通往试读页的入口', async ({ page }) => {
    await page.goto('/#/login')
    const entry = page.getByTestId('login-preview-link')
    await expect(entry).toBeVisible()

    await entry.click()
    await expect(page).toHaveURL(/#\/preview/)
    await expect(page.getByTestId('preview-page')).toBeVisible()
  })
})
