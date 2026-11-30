import { defineConfig } from 'vitest/config'

export default defineConfig({
  test: {
    // 只收 src 下的 *.test.ts：`e2e/**` 是 Playwright 的 spec（`test()` 来自 @playwright/test），
    // 默认 include 会把它们也吞进来，报「async test.describe 不支持」。
    include: ['src/**/*.test.ts', 'src/**/*.test.tsx'],
    // 本端的单测只覆盖不含 DOM 的纯逻辑（分类聚合、左栏分组、页码窗口）。
    // 涉及渲染的一律走 e2e——这里不引 happy-dom，省一条依赖。
    environment: 'node',
  },
})
