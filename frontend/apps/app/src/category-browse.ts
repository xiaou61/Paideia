/**
 * 知识库浏览页的**纯派生逻辑**（2026-11-30 从 `CategoryEntriesPage.tsx` 切出）。
 *
 * <p>为什么单独一个文件：这一页 30 天改了 17 次，854 行里取数、聚合、两个组件的 JSX 混在一起，
 * 每次调左栏分组规则都要在几百行 JSX 之间来回翻。切完之后这里只有入参与返回值——
 * 不 import React、不碰 query，改分组规则时不必进组件。
 *
 * <p>顺带修掉一处重复：原来「每个分类直属条目数」在文件里被算了三遍（总数、已读数、
 * 左栏判纯容器），每次都把全库 645 条重新走一遍。现在统一成 `directCounts()` 一次。
 */
import { plainText, type CategoryNode, type EntrySummary } from '@paideia/knowledge'

import { OTHER_GROUP, TRACK_GROUPS, groupKeyOf } from './learn-track-groups'

export interface FlatCategory {
  node: CategoryNode
  depth: number
}

/** 左栏某一段里的小分组（学习轨道按主题分、精读按书/源码分）。 */
export interface RailGroup {
  key: string
  label: string
  items: CategoryNode[]
}

/** 左栏的三段：学习轨道 / 求职面经 / 精读·书籍·其他。 */
export interface RailSection {
  key: string
  label: string
  hint: string
  items: CategoryNode[]
  groups: RailGroup[]
  defaultOpen: boolean
}

/**
 * 卡片/列表摘要（2026-11-11）。
 *
 * <p>后端给的 `excerpt` 是正文前 200 字原文，而很多条目正文第一句就是标题本身（面经类尤其明显：
 * 标题是问题，正文又把这句问题抄一遍）。直接显示会出现"摘要第一行和标题一模一样"，白占一行。
 * 这里把开头的重复标题削掉，并把紧跟的标点一并去掉。
 *
 * <p>只削**完全同前缀**的情况：措辞略有不同时不动它，免得把正常句子削掉半句。
 */
export function cardExcerpt(excerpt: string | null, title: string): string {
  const text = plainText(excerpt ?? '').trim()
  if (text === '') return ''
  const head = title.trim()
  if (head !== '' && text.startsWith(head)) {
    return text.slice(head.length).replace(/^[\s，。：:；;、,.!?！？—–-]+/, '')
  }
  return text
}

/** 每个分类**直属**（不递归）的条目数。 */
export function directCounts(
  entries: readonly Pick<EntrySummary, 'categoryId'>[],
): Map<number, number> {
  const counts = new Map<number, number>()
  for (const entry of entries) {
    if (entry.categoryId === null) continue
    counts.set(entry.categoryId, (counts.get(entry.categoryId) ?? 0) + 1)
  }
  return counts
}

/** 直属数沿分类树向上累加（父分类的数是「含子分类」的）。 */
export function rollUpCounts(
  nodes: readonly CategoryNode[],
  direct: ReadonlyMap<number, number>,
): Map<number, number> {
  const counts = new Map<number, number>()
  const walk = (node: CategoryNode): number => {
    const own = direct.get(node.id) ?? 0
    const nested = node.children.reduce((sum, child) => sum + walk(child), 0)
    const total = own + nested
    counts.set(node.id, total)
    return total
  }
  for (const node of nodes) walk(node)
  return counts
}

/** 分类树按前序拍平，带层级（窄屏横向标签用）。 */
export function flattenCategories(nodes: readonly CategoryNode[]): FlatCategory[] {
  const out: FlatCategory[] = []
  const walk = (level: readonly CategoryNode[], depth: number) => {
    for (const node of level) {
      out.push({ node, depth })
      walk(node.children, depth + 1)
    }
  }
  walk(nodes, 0)
  return out
}

/**
 * 左栏的三段式结构（2026-11-17）：学习轨道 / 求职面经 / 精读·书籍·其他。
 *
 * <p>原来左栏把 53 个分类按树一口气平铺，轨道、面经、书籍、源码、遗留重复全混在一起，
 * 用户看不出"哪些是能按关卡学的、哪些只是长文"。这里只做**呈现层**的重新归类，不动任何数据：
 *
 * <ul>
 *   <li><b>学习轨道</b>：真轨道（40 条）按主题分组，默认折叠——它是「从零开始」的镜像入口，不是主浏览目标；</li>
 *   <li><b>求职面经</b>：名里带面经 / 面试 / 八股 的分类；</li>
 *   <li><b>精读·书籍·其他</b>：书籍详解、核心源码解析，以及剩下独立成篇的分类。</li>
 * </ul>
 *
 * <p>纯容器（有子分类、自身没有独立条目）不再占一行——它们的子项已经各自出现在对应段里。
 *
 * @param trackSlugs `/learn/tracks` 里的真实 slug：分类表的 `line_kind` 有历史漏标
 *   （操作系统 / 算法 / 人工智能 / 开源项目简讲 4 条明明是轨道却是 null），以它为准；
 *   传空集合时退回 `lineKind`，只是短暂过渡，不会把行弄丢。
 * @param direct 「每个分类直属条目数」，判纯容器要用它，不能用 `children.length`——
 *   挂了直属条目的父分类一旦被当成纯容器，那些条目在侧栏里就彻底消失。
 */
export function buildRailSections({
  categories,
  trackSlugs,
  direct,
}: {
  categories: readonly CategoryNode[]
  trackSlugs: ReadonlySet<string>
  direct: ReadonlyMap<number, number>
}): RailSection[] {
  const isTrack = (node: CategoryNode): boolean =>
    trackSlugs.size > 0 ? trackSlugs.has(node.slug) : Boolean(node.lineKind)

  const trackItems: CategoryNode[] = []
  const interviewItems: CategoryNode[] = []
  // 按父分类的 **slug** 分组，不用显示名：显示名会改（「源码精读」→「核心源码解析」），
  // 一改名分组就静默失效、所有条目掉进「其他」。slug 全库唯一且不改。
  const readingByParent = new Map<string, { label: string; items: CategoryNode[] }>()

  const walk = (nodes: readonly CategoryNode[], parent: { slug: string; label: string } | null) => {
    for (const node of nodes) {
      if (isTrack(node)) {
        trackItems.push(node)
        continue
      }
      const hasDirect = (direct.get(node.id) ?? 0) > 0
      // 纯容器：有子分类、自身没有直属条目 → 不占行，直接展开子项
      if (node.children.length > 0 && !hasDirect) {
        walk(node.children, { slug: node.slug, label: node.name })
        continue
      }
      if (/面经|面试|八股/.test(node.name)) {
        interviewItems.push(node)
      } else {
        const key = parent?.slug ?? 'other'
        const bucket = readingByParent.get(key) ?? { label: parent?.label ?? '其他', items: [] }
        bucket.items.push(node)
        readingByParent.set(key, bucket)
      }
      // 有直属条目但还有子分类：自己占一行，子分类也要继续展开
      if (node.children.length > 0) {
        walk(node.children, { slug: node.slug, label: node.name })
      }
    }
  }
  walk(categories, null)

  const trackByGroup = new Map<string, CategoryNode[]>()
  for (const node of trackItems) {
    const key = groupKeyOf(node.slug)
    const bucket = trackByGroup.get(key) ?? []
    bucket.push(node)
    trackByGroup.set(key, bucket)
  }
  const trackGroups: RailGroup[] = []
  for (const def of TRACK_GROUPS) {
    const items = trackByGroup.get(def.key)
    if (items && items.length > 0) {
      // 主题内按编辑顺序（def.slugs）排，避免服务端返回顺序带来的忽前忽后
      items.sort((a, b) => def.slugs.indexOf(a.slug) - def.slugs.indexOf(b.slug))
      trackGroups.push({ key: def.key, label: def.label, items })
    }
  }
  const otherTracks = trackByGroup.get(OTHER_GROUP.key)
  if (otherTracks && otherTracks.length > 0) {
    trackGroups.push({ key: OTHER_GROUP.key, label: OTHER_GROUP.label, items: otherTracks })
  }

  const readingItems = Array.from(readingByParent.values()).flatMap((group) => group.items)
  // 分组本身按 slug（改名不会失效）；显示顺序仍让「书籍详解 / 核心源码解析」优先，
  // 其余父分类统一并进「其他」——不把「计算机基础」这类父容器名搬过来，
  // 免得和上面「学习轨道」里的同名主题混淆（例如遗留的重复分类「计算机网络」）。
  const preferredLabels = ['书籍详解', '核心源码解析']
  const readingGroups: RailGroup[] = []
  for (const [slug, group] of readingByParent) {
    if (preferredLabels.includes(group.label)) {
      readingGroups.push({ key: `reading:${slug}`, label: group.label, items: group.items })
    }
  }
  readingGroups.sort(
    (left, right) => preferredLabels.indexOf(left.label) - preferredLabels.indexOf(right.label),
  )
  const restReading = Array.from(readingByParent.entries())
    .filter(([, group]) => !preferredLabels.includes(group.label))
    .flatMap(([, group]) => group.items)
  if (restReading.length > 0) {
    readingGroups.push({ key: 'other-reading', label: '其他', items: restReading })
  }

  return [
    {
      key: 'track',
      label: '学习轨道',
      hint: '带导读与关卡，可在「从零开始」按顺序学',
      items: trackItems,
      groups: trackGroups,
      defaultOpen: false,
    },
    {
      key: 'interview',
      label: '求职面经',
      hint: '八股与面试真题',
      items: interviewItems,
      groups:
        interviewItems.length > 0 ? [{ key: 'interview', label: '', items: interviewItems }] : [],
      defaultOpen: true,
    },
    {
      key: 'reading',
      label: '精读 · 书籍',
      hint: '书籍精读与独立长文',
      items: readingItems,
      groups: readingGroups,
      defaultOpen: true,
    },
  ]
}

/** 页码按钮窗口：页数少就全列，多则「1 … 当前±1 … 末页」。 */
export function pageNumbersAround(page: number, totalPages: number): (number | '…')[] {
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, index) => index + 1)
  }
  const out: (number | '…')[] = [1]
  const start = Math.max(2, page - 1)
  const end = Math.min(totalPages - 1, page + 1)
  if (start > 2) out.push('…')
  for (let value = start; value <= end; value += 1) out.push(value)
  if (end < totalPages - 1) out.push('…')
  out.push(totalPages)
  return out
}
