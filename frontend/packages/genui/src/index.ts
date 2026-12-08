// OpenUI 生成式 UI 的公共出口。
//
//   components.ts —— 组件规格（纯 zod，无 React），提示词与渲染器共用同一份
//   library.tsx   —— 把规格映射到真实 @paideia/ui 组件
//   renderer.tsx  —— 收口 @openuidev/react-lang 的 Renderer（流式 / 错误 / 动作）
//   openui.ts     —— 增量合并、OpenUI 文本识别
export { buildPaideiaLibrary, PROMPT_OPTIONS, type RendererMap } from './components'
export { paideiaLibrary } from './library'
export { GenUiRenderer, type GenUiRendererProps } from './renderer'
export { looksLikeOpenUi, mergeOpenUi } from './openui'
