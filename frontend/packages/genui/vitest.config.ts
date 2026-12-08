import { defineConfig } from 'vitest/config'

export default defineConfig({
  // 本仓有 pnpm 多 store 的历史（部分包 node_modules/react 指到仓库根旧 store），
  // 不 dedupe 时 vitest 会加载两份 React，渲染真实组件时报 "Invalid hook call"。
  resolve: {
    dedupe: ['react', 'react-dom'],
  },
  test: {
    // happy-dom：本包含 .tsx（Renderer 与组件映射），需要 DOM 才能测
    environment: 'happy-dom',
  },
})
