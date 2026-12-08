import { expect, test } from '@playwright/test'

import { REMOTE } from './env'
import { signIn } from './session'

/**
 * 「懂了」提取验证（WORK-093）。
 *
 * <p>验的是**顺序与判定权**：点「懂了」先问服务端要不要出题（`POST …/self-assessment/check`），
 * 出题了就得先作答（`POST …/check/answer`）才落标记；请求里没有 `correct`——判定在服务端。
 *
 * <p>两种分支都合法（冷却期内 / 条目没有自带题时直接落标记），所以按响应分支后，
 * 只断言不变量：**出题的那条路径上，不能出现绕过验证直接 PUT 标记的请求**。
 *
 * <p>依赖 `db/devdata` 里带 quiz 的条目 id=10，线上跳过——部署实例同号条目内容不同。
 */
test.describe('「懂了」提取验证', () => {
  test.beforeEach(() => {
    test.skip(REMOTE, '依赖 devdata 里带 quiz 的种子条目 id=10')
  })

  test('点「懂了」先出题，作答后才落标记', async ({ page }) => {
    await signIn(page)
    await page.goto('/#/knowledge/entries/10')

    const understood = page.getByTestId('self-assessment-understood')
    await expect(understood).toBeVisible({ timeout: 20_000 })
    // 库是长期共用的（paideia_e2e）：上一次跑留下的标记会让这次点击变成"取消"，先清掉
    if ((await understood.getAttribute('aria-pressed')) === 'true') {
      const cleared = page.waitForResponse(
        (response) =>
          response.url().includes('/self-assessment') && response.request().method() === 'DELETE',
      )
      await understood.click()
      await cleared
      await expect(understood).toHaveAttribute('aria-pressed', 'false')
    }

    // 不变量：出题的路径上不该出现绕过验证直接落标记的 PUT
    let directMark = false
    page.on('request', (request) => {
      if (
        request.method() === 'PUT' &&
        request.url().includes('/self-assessment') &&
        !request.url().includes('/check')
      ) {
        directMark = true
      }
    })

    const checkResponse = page.waitForResponse(
      (response) =>
        response.url().includes('/self-assessment/check') &&
        !response.url().includes('/check/answer') &&
        response.request().method() === 'POST',
    )
    await understood.click()
    const check = await checkResponse
    expect(check.status()).toBe(200)
    const checkBody = await check.json()
    expect(checkBody.code).toBe(0)

    if (checkBody.data.skipped === true) {
      // 冷却期内或没有自带题：直接落标记，行为与验证上线前一致
      await expect(understood).toHaveAttribute('aria-pressed', 'true')
      return
    }

    // 题面不能带答案：判定权在服务端
    expect(checkBody.data.answer).toBeUndefined()
    expect(checkBody.data.answerIndex).toBeUndefined()

    await expect(page.getByTestId('self-assessment-check-dialog')).toBeVisible()
    await expect(page.getByTestId('self-assessment-check-question')).toBeVisible()

    const answerResponse = page.waitForResponse(
      (response) =>
        response.url().includes('/self-assessment/check/answer') &&
        response.request().method() === 'POST',
    )
    await page.getByTestId('self-assessment-check-option-0').click()
    const answer = await answerResponse
    expect(answer.status()).toBe(200)
    const answerBody = await answer.json()
    expect(answerBody.code).toBe(0)
    expect(typeof answerBody.data.correct).toBe('boolean')
    expect(answerBody.data.fingerprint).toHaveLength(64)
    // 答错也不改用户的标记：落库的一定是 understood
    expect(answerBody.data.level).toBe('understood')

    const sent = JSON.parse(answer.request().postData() ?? '{}')
    expect(sent.blockKey).toBe(checkBody.data.blockKey)
    expect(sent.questionKey).toBe(checkBody.data.questionKey)
    expect(sent.choice).toBe(0)

    await expect(page.getByTestId('self-assessment-check-result')).toBeVisible()
    await page.getByTestId('self-assessment-check-close').click()
    await expect(understood).toHaveAttribute('aria-pressed', 'true')
    expect(directMark).toBe(false)
  })
})
