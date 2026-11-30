// tokens-allow-file: 知识库封面的品牌色板是数据（选中的值作为 accentColor 存后端、以内联样式渲染），不随主题变化。
/**
 * 知识库封面的品牌色板。
 *
 * <p>这些 hex 是**数据**而不是主题令牌：新建知识库时选中的值会原样存进后端
 * （`BookView.accentColor`），列表与表单都把它当内联样式用。它不参与
 * `--primary/--success/...` 那套随深浅模式切换的令牌体系，也不该随主题变化——
 * 用户在深色模式下选「靛蓝」，卡片就该还是那个靛蓝。
 *
 * <p>令牌单一来源检查（`packages/ui/src/tokens.test.ts`）按上面那行标注豁免本文件；
 * 除此之外的界面色一律走令牌。
 */
export const NOTEBOOK_ACCENTS: { value: string; name: string }[] = [
  { value: '#6366f1', name: '靛蓝' },
  { value: '#0ea5e9', name: '天蓝' },
  { value: '#10b981', name: '翡翠' },
  { value: '#f59e0b', name: '琥珀' },
  { value: '#ef4444', name: '珊瑚' },
  { value: '#ec4899', name: '玫瑰' },
  { value: '#8b5cf6', name: '紫罗兰' },
  { value: '#14b8a6', name: '青碧' },
]

/**
 * 没挑过颜色时按 id 取一个，保证每个知识库有稳定的封面色。
 *
 * <p>**顺序不能改**：`book.id % 长度` 直接落在这份列表上，换顺序会让已有知识库集体换色。
 * 历史顺序不含「珊瑚」「青碧」，保持原样。
 */
export const NOTEBOOK_FALLBACK_ACCENTS = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6']

/** 新建表单的默认选中色，与 NOTEBOOK_ACCENTS 首项一致。 */
export const DEFAULT_NOTEBOOK_ACCENT = NOTEBOOK_ACCENTS[0]?.value ?? '#6366f1'
