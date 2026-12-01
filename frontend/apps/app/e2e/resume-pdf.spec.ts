import { readFileSync } from 'node:fs'

import { expect, test } from '@playwright/test'

import { LEARNER } from './env'
import { signIn } from './session'

/**
 * 一键导出 PDF（react-pdf）。
 *
 * <p>这条链路有三处会静默坏掉，所以值得一个 e2e：
 * <ol>
 *   <li>字体没加载到——PDF 能生成，但中文全是空白，页面不报错</li>
 *   <li>动态 import 的 chunk 路径错——点了没反应</li>
 *   <li>三套版式里某套排版抛错——只有切到那套才出问题</li>
 * </ol>
 *
 * <p>判据是**下载下来的字节里有嵌入的中文字体名**，不是"按钮点得动"。
 */
function resumeFixture() {
  return {
    basics: {
      name: '李子凡',
      phone: '13800000000',
      email: 'zifan@example.com',
      city: '北京',
      links: ['github.com/example'],
    },
    intent: { role: 'Java 后端工程师', city: '北京', availability: '一个月内' },
    education: [
      {
        school: '北京邮电大学',
        degree: '本科',
        major: '计算机科学与技术',
        start: '2018-09',
        end: '2022-06',
        highlights: [],
      },
    ],
    work: [
      {
        company: '竹云科技',
        title: '后端开发工程师',
        start: '2022-07',
        end: '至今',
        summary: '智能体身份治理平台',
        bullets: ['用 Java + Spring 实现权限服务，MySQL 存策略，Redis 做热点缓存'],
      },
    ],
    projects: [],
    skills: [{ group: '语言与框架', items: ['Java', 'Spring Boot'] }],
    awards: [],
    selfEvaluation: '做得慢一点，但不返工。',
  }
}

test.describe('简历导出 PDF', () => {
  test('下载到的是带中文字体的真 PDF，三套版式都能导出', async ({ page }) => {
    await signIn(page)

    const id = await page.evaluate(
      async (learner) => {
        const login = await fetch('/api/v1/auth/login', {
          method: 'POST',
          headers: { 'content-type': 'application/json' },
          body: JSON.stringify(learner),
        })
        const auth = (await login.json()) as { data?: { accessToken?: string } }
        const headers = { authorization: `Bearer ${auth.data?.accessToken ?? ''}` }
        const response = await fetch('/api/v1/ai/resumes', {
          method: 'POST',
          headers: { ...headers, 'content-type': 'application/json' },
          body: JSON.stringify({ title: `e2e-pdf-${Date.now()}`, data: learner.data, plainText: 'Java' }),
        })
        if (!response.ok) {
          throw new Error(`create resume ${response.status}`)
        }
        const body = (await response.json()) as { data?: { id?: number } }
        return body.data?.id ?? 0
      },
      { identifier: LEARNER.identifier, password: LEARNER.password, data: resumeFixture() },
    )
    expect(id).toBeGreaterThan(0)

    await page.goto(`/#/resume/${id}/preview`)
    await expect(page.getByTestId('resume-print')).toBeVisible()

    for (const template of ['classic', 'sidebar', 'compact']) {
      await page.getByTestId(`resume-template-${template}`).click()

      const [download] = await Promise.all([
        page.waitForEvent('download'),
        page.getByTestId('resume-export-pdf').click(),
      ])

      expect(download.suggestedFilename()).toContain('简历.pdf')
      const path = await download.path()
      expect(path).not.toBeNull()
      const bytes = readFileSync(path as string)

      // 空文档只有几百字节；带字体与正文的一定在几十 KB 以上
      expect(bytes.length).toBeGreaterThan(15_000)
      // 真字体被嵌入的标志：PDF 里出现子集化的字体名（CZZZZZ+NotoSansSC-Regular）
      expect(bytes.toString('latin1')).toContain('NotoSansSC')
    }
  })
})
