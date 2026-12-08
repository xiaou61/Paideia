import { expect, test } from '@playwright/test'

import { clickNav, signIn } from './session'

/**
 * 导航覆盖（AGENTS.md「加了页面就必须加入口」）。
 *
 * <p><b>这条测试的由来</b>：2026-10-22 用户说"线上内容怎么少了这么多"。查下来内容一条不少
 * （从零开始 54 篇、知识图谱、SQL 自由练习都在库里），但它们的页面**只出现在首页那排快捷卡**里——
 * 而首页要往下滚才看得到，导航栏一个都没有，于是"能直达 URL"等于"用户找不到"。
 *
 * <p>现在钉死：这几个主干功能必须出现在**导航栏**（窄屏是抽屉，同一份 NAV）。
 * 新增功能时在这里加一条——这比事后发现"上线了但没人能找到"便宜得多。
 *
 * <p>2026-10-26 起页头是四个分组下拉（学习 / 知识 / 练习 / 求职），所以这里改成按组枚举：
 * **每一组都要能展开，组里一项不缺**。
 */
const NAV_GROUPS = [
  {
    testId: 'learner-nav-group-learn',
    label: '学习',
    items: [
      // 生成式界面助手（2026-12-08）：OpenUI + @paideia/ui 的真实界面生成入口。
      { testId: 'learner-nav-assistant', label: '智能助手' },
      { testId: 'learner-nav-learn', label: '从零开始' },
      { testId: 'learner-nav-digest', label: '每日速递' },
      // 复习（WORK-034）。清单要跟着 NAV 走，加了页面就得加一条，
      // 否则"入口存在"这件事没有测试盯着。
      { testId: 'learner-nav-review', label: '复习' },
      { testId: 'learner-nav-camp', label: '训练营' },
    ],
  },
  {
    testId: 'learner-nav-group-knowledge',
    label: '知识',
    items: [
      { testId: 'learner-nav-knowledge', label: '知识库' },
      { testId: 'learner-nav-graph', label: '知识图谱' },
      { testId: 'learner-nav-notes', label: '我的笔记' },
    ],
  },
  {
    testId: 'learner-nav-group-practice',
    label: '练习',
    items: [
      { testId: 'learner-nav-sql-practice', label: 'SQL 练习' },
      { testId: 'learner-nav-my-assessments', label: '我的自评' },
      // 试卷与智能组卷（WORK-083）、错题本：页面早就上线，导航清单里一直没跟上，
      // 「入口存在」这件事因此没有测试盯着。
      { testId: 'learner-nav-practice', label: '刷题' },
      { testId: 'learner-nav-papers', label: '试卷' },
      { testId: 'learner-nav-wrong-book', label: '错题本' },
    ],
  },
  {
    testId: 'learner-nav-group-job',
    label: '求职',
    items: [
      // 岗位画像（2026-11-30）：真实招聘 JD 的需求断面，只读看板。
      { testId: 'learner-nav-job-market', label: '岗位画像' },
      // 面经题库（2026-11-10）。原来面经只有首页横幅一个入口，页头找不到它。
      { testId: 'learner-nav-essay', label: '面经题库' },
      { testId: 'learner-nav-interview', label: '模拟面试' },
      { testId: 'learner-nav-resume', label: '我的简历' },
    ],
  },
]

test.describe('导航覆盖', () => {
  test.beforeEach(async ({ page }) => {
    await signIn(page)
  })

  test('四个分组都在页头，且文字不被挤断', async ({ page }) => {
    await page.goto('/#/')
    for (const group of NAV_GROUPS) {
      const trigger = page.getByTestId(group.testId)
      await expect(trigger, `页头缺少「${group.label}」这一组`).toBeVisible()
      await expect(trigger).toHaveText(group.label)
    }
  })

  test('每组下拉里的入口一项不缺', async ({ page }) => {
    await page.goto('/#/')
    for (const group of NAV_GROUPS) {
      await page.getByTestId(group.testId).click()
      for (const item of group.items) {
        await expect(page.getByTestId(item.testId), `「${group.label}」里缺少「${item.label}」`).toBeVisible()
      }
      await page.keyboard.press('Escape')
    }
  })

  /**
   * 「从零开始」入口有效（不是"必须有课程数据"）。
   *
   * <p>**原来断的是 `learn-tracks` 可见**，而它只在库里有学习轨道时才渲染——
   * `paideia_test` 是共享测试库，有没有课程取决于谁在里面跑过什么。于是这条用例会
   * 因为**与产品无关的数据状态**变红，而红的人会以为入口坏了。
   *
   * <p>改成断"落到了正确的页、且页面给了确定的结论"：有轨道就显示轨道，没有就显示空状态。
   * 两者都能证明入口是通的，而两者都不依赖库里恰好有什么。
   *
   * <p>WORK-038 之后轨道分两栏，WORK-047 改成按岗位的三段；本次又改成「主题分类目录 + 搜索」。
   * 所以锚点换成本次新增的**目录工具栏**（有轨道时出现，没轨道时出现空状态），两者都不依赖具体课名。
   */
  test('「从零开始」点进去落到学习页，且有轨道或明确空状态', async ({ page }) => {
    await page.goto('/#/')
    await clickNav(page, 'learner-nav-learn')
    await expect(page).toHaveURL(/#\/learn/)

    const tracks = page.getByTestId('learn-catalog-tools')
    const empty = page.getByTestId('learn-empty')
    // 加载中（learn-state）不算结论，所以等到两者之一出现为止
    await expect(tracks.or(empty)).toBeVisible({ timeout: 15_000 })
  })

  test('「SQL 练习」从「练习」组点进去能到达自由练习页', async ({ page }) => {
    await page.goto('/#/')
    await clickNav(page, 'learner-nav-sql-practice')
    await expect(page).toHaveURL(/#\/practice\/sql/)
  })

  /**
   * 「面经题库」入口有效（2026-11-10）。
   *
   * <p>断的是**四个方向都渲染出来**，不断"有题"：新库上抓取任务没跑过，条目数是 0 是正常的，
   * 而"入口指向一个空页/错页"才是真缺陷。分类由迁移建好（essay-java 在 V24，
   * 其余三个在 V20261106153000），所以四个方向必须出现。
   */
  test('「面经题库」从「求职」组点进去，四个方向都在', async ({ page }) => {
    await page.goto('/#/')
    await clickNav(page, 'learner-nav-essay')
    await expect(page).toHaveURL(/#\/essay/)

    await expect(page.getByTestId('essay-directions')).toBeVisible({ timeout: 15_000 })
    for (const slug of ['essay-java', 'essay-frontend', 'essay-testing', 'essay-data']) {
      await expect(page.getByTestId(`essay-direction-${slug}`)).toBeVisible()
    }
  })

  test('账号菜单里能到身份与目标、MCP 接入', async ({ page }) => {
    await page.goto('/#/')
    await page.getByTestId('account-menu-trigger').click()
    await expect(page.getByTestId('account-profile')).toBeVisible()
    await expect(page.getByTestId('account-mcp')).toBeVisible()
  })

  test('宽屏 1280 下导航不溢出、不换行', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 })
    await page.goto('/#/')
    await expect(page.getByTestId('learner-nav-group-learn')).toBeVisible()

    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    )
    expect(overflow, '1280 宽下出现横向滚动：导航项太多把页头挤破了').toBeLessThanOrEqual(1)

    // 导航必须是单行：高度超过一行说明被挤换行了
    const navbox = await page.locator('nav[aria-label="主导航"]').boundingBox()
    expect(navbox?.height ?? 0, '导航被挤成多行了').toBeLessThan(48)

    // 每个标签都不许断字（换行）——这正是 10 项硬塞时的实际后果
    for (const group of NAV_GROUPS) {
      const box = await page.getByTestId(group.testId).boundingBox()
      expect(box?.height ?? 99, `「${group.label}」被挤成竖排了`).toBeLessThan(40)
    }
  })
})

/**
 * 点页头品牌回首页（2026-11-09）。
 *
 * <p>用户反馈"点了 Paideia 没反应"——它原来是一段纯文本，在深页面上只能靠浏览器后退。
 * 这条钉住"品牌可点、落到首页"，避免哪天被改回 span 没人发现。
 */
test('点页头品牌回到首页', async ({ page }) => {
  await signIn(page)
  await page.goto('/#/knowledge')

  const brand = page.getByTestId('brand-home')
  await expect(brand).toBeVisible()
  await brand.click()

  await expect(page).toHaveURL(/#\/$/)
  // 首页的标志：那条「所有入口」列表
  await expect(page.getByTestId('home-entries')).toBeVisible()
})
