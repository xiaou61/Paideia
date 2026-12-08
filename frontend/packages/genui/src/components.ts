/**
 * OpenUI 组件库的「规格层」：只描述组件名、说明与 props（zod schema），不含任何 React / @paideia/ui 代码。
 *
 * <p>这样切分是为了两件事同时成立：
 * <ul>
 *   <li>{@code library.tsx} 用这些规格 + 真实的 @paideia/ui 渲染器拼出可渲染的库；</li>
 *   <li>{@code scripts/gen-prompt.ts} 在纯 Node 环境里用同一份规格生成系统提示词，不必加载 React、CSS 或浏览器代码。</li>
 * </ul>
 * 规格只有一份，提示词与渲染器不会漂移。
 */
import { action, createLibrary, defineComponent } from '@openuidev/lang-core'
import type { ComponentRenderer } from '@openuidev/react-lang'
import { z } from 'zod'

/** 名称 → 渲染器。缺省时先用空渲染器占位（只为生成规格/提示词）。 */
export type RendererMap = Record<string, ComponentRenderer<any>>

const NullView: ComponentRenderer<any> = () => null

/** 通用配色（Badge 支持 outline 等更细的样式）。 */
const badgeTone = z
  .enum(['default', 'secondary', 'success', 'warning', 'destructive', 'outline'])
  .optional()
  .describe('配色：default / secondary / success / warning / destructive / outline')

/** Alert 仅区分正常与危险两种语义。 */
const alertTone = z
  .enum(['default', 'success', 'warning', 'destructive'])
  .optional()
  .describe('语气：default / success / warning / destructive')

/**
 * 构建 @paideia/ui 的 OpenUI 组件库。传入 render 映射即得到可渲染库；不传则得到仅含规格的占位库（用于生成提示词）。
 */
export function buildPaideiaLibrary(render: RendererMap = {}) {
  const mk = (name: string, description: string, props: z.ZodObject<any>) =>
    defineComponent({ name, description, props, component: render[name] ?? NullView })

  const Text = mk(
    'Text',
    '一段 Markdown 文本，支持标题、列表、表格、代码块与链接。用于正文说明、解释与结论。',
    z.object({ text: z.string().describe('Markdown 源码') }),
  )

  const Badge = mk('Badge', '一个小的状态/分类标签，用于标注类别、状态或计数。', z.object({
    text: z.string().describe('标签文字'),
    tone: badgeTone,
  }))

  const Metric = mk('Metric', '单个关键指标：一个醒目的数值 + 说明标签 + 可选注释。', z.object({
    label: z.string().describe('指标名'),
    value: z.string().describe('已格式化好的指标值，如 "87%" / "12.4k" / "3.2s"'),
    hint: z.string().optional().describe('补充说明'),
  }))

  const Alert = mk('Alert', '一条提示/警告块，用于强调注意事项、结论或风险。', z.object({
    title: z.string().optional().describe('标题'),
    message: z.string().describe('正文'),
    tone: alertTone,
  }))

  const Table = mk('Table', '一个数据表格：列标题与每一行的单元格都用字符串数组表示。', z.object({
    columns: z.array(z.string()).describe('列标题'),
    rows: z.array(z.array(z.string())).describe('数据行，每行长度应与列数一致'),
    caption: z.string().optional().describe('表格标题'),
  }))

  const List = mk('List', '一个有序或无序列表。', z.object({
    items: z.array(z.string()).describe('列表项'),
    ordered: z.boolean().optional().describe('true 表示有序列表'),
  }))

  const Divider = mk('Divider', '一条水平分隔线，用于分隔区块。', z.object({}))

  const Button = mk('Button', '一个按钮，可携带一个动作（点击后把动作发回对话）。', z.object({
    label: z.string().describe('按钮文字'),
    tone: z
      .enum(['default', 'outline', 'secondary', 'ghost', 'destructive', 'link'])
      .optional()
      .describe('样式：default / outline / secondary / ghost / destructive / link'),
    action: action().optional().describe('点击后触发的动作'),
  }))

  const leaf = [Text, Badge, Metric, Alert, Table, List, Divider, Button] as const
  const leafUnion = z.union(leaf.map((component) => component.ref) as unknown as [any, ...any[]])

  const Card = mk('Card', '一个卡片区块，带可选标题与说明，内部可放若干内容块。', z.object({
    title: z.string().optional().describe('卡片标题'),
    description: z.string().optional().describe('标题下方的说明'),
    children: z.array(leafUnion).optional().describe('卡片内的内容块'),
  }))

  const Row = mk('Row', '横向排列的一组内容块，空间不够时自动换行。', z.object({
    children: z.array(leafUnion).optional().describe('行内的内容块'),
    gap: z.number().optional().describe('元素间距（像素），默认 12'),
  }))

  const Stack = mk('Stack', '根容器：纵向排列的整个页面，可带标题。所有内容都放在这里。', z.object({
    title: z.string().optional().describe('页面标题'),
    children: z
      .array(
        z.union(
          [...leaf.map((component) => component.ref), Card.ref, Row.ref] as unknown as [any, ...any[]],
        ),
      )
      .optional()
      .describe('页面内容块（文本、卡片、行、表格等）'),
  }))

  return createLibrary({
    id: 'paideia-ui',
    root: 'Stack',
    components: [...leaf, Card, Row, Stack],
    componentGroups: [
      {
        name: '布局',
        components: ['Stack', 'Card', 'Row', 'Divider'],
        notes: ['用 Stack 承载整页；Card 做分区；Row 横向并排'],
      },
      { name: '展示', components: ['Text', 'Metric', 'Badge', 'Table', 'List', 'Alert'] },
      { name: '交互', components: ['Button'], notes: ['Button 的动作写在 action 属性里'] },
    ],
  })
}

/** 生成系统提示词用的选项：中文、只输出 OpenUI Lang、支持增量修改。 */
export const PROMPT_OPTIONS = {
  preamble:
    '你是 Paideia 学习平台里的界面生成器。用户提出需求后，你要用 OpenUI Lang 直接生成一个界面（而不是用自然语言描述），由前端渲染成真实的 @paideia/ui 组件。',
  additionalRules: [
    '只输出 OpenUI Lang 语句，每行一条 `标识符 = 表达式`；不要输出 Markdown 代码围栏、解释性文字或任何其它内容。',
    '第一行必须是 `root = Stack(...)`，保证流式渲染时尽快出现骨架。',
    '只能使用本库里的组件，不要臆造组件名或参数。参数按位置传，顺序固定。',
    '所有面向用户的文字用简体中文。',
    '如果你是在修改已有界面：只需输出发生变化的语句（同名语句会覆盖旧值），未提及的语句保持不变即可。',
  ],
  examples: [
    [
      'root = Stack("本周学习概览", [header, stats, tips])',
      'header = Text("## 本周学习概览\\n你已完成 **12** 个关卡，保持了 5 天连续学习。")',
      'stats = Row([m1, m2, m3])',
      'm1 = Metric("完成关卡", "12")',
      'm2 = Metric("学习时长", "3.2h", "较上周 +18%")',
      'm3 = Metric("正确率", "87%")',
      'tips = Card("复习建议", "优先复习错题集中的 SQL 连接查询", [t1, t2])',
      't1 = List(["每天 10 分钟错题回顾", "把不会的概念标记为「还不懂」"])',
      't2 = Button("生成今日练习", "default", @ToAssistant("帮我出 5 道连接查询的练习"))',
    ].join('\n'),
  ],
} satisfies {
  preamble: string
  additionalRules: string[]
  examples: string[]
}
