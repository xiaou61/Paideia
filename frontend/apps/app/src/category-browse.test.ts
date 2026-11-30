/**
 * `category-browse.ts` 的单测（2026-11-30，随拆分一起补）。
 *
 * <p>这四个函数原来埋在 854 行的页面组件里，只能靠 e2e 间接验证——「点第一个分类能进去」这种
 * 断言覆盖不到「纯容器不该占一行」「父分类的数是含子分类的」这类口径。切出来之后它们没有 DOM、
 * 没有 query，就顺手钉住这几条口径：改左栏分组规则时先看这里有几条会红。
 */
import type { CategoryNode } from '@paideia/knowledge'
import { describe, expect, it } from 'vitest'

import {
  buildRailSections,
  cardExcerpt,
  directCounts,
  flattenCategories,
  pageNumbersAround,
  rollUpCounts,
  type RailSection,
} from './category-browse'

function node(
  id: number,
  name: string,
  extra: { slug?: string; lineKind?: string | null; children?: CategoryNode[] } = {},
): CategoryNode {
  return {
    id,
    name,
    slug: extra.slug ?? `slug-${id}`,
    lineKind: extra.lineKind ?? null,
    children: extra.children ?? [],
  }
}

describe('cardExcerpt', () => {
  it('削掉与标题完全重复的开头（含紧跟的中文标点）', () => {
    expect(cardExcerpt('什么是索引？索引是把键映射到行的结构', '什么是索引？')).toBe(
      '索引是把键映射到行的结构',
    )
    expect(cardExcerpt('什么是索引。索引是结构', '什么是索引')).toBe('索引是结构')
  })

  it('措辞略有不同时不动它，只削完全同前缀', () => {
    expect(cardExcerpt('索引是结构', '什么是索引？')).toBe('索引是结构')
  })

  it('空摘要返回空串', () => {
    expect(cardExcerpt(null, '标题')).toBe('')
    expect(cardExcerpt('   ', '标题')).toBe('')
  })
})

describe('directCounts', () => {
  it('只算直属，跳过未分类', () => {
    const counts = directCounts([{ categoryId: 1 }, { categoryId: 1 }, { categoryId: null }])
    expect(counts.get(1)).toBe(2)
    expect(counts.size).toBe(1)
  })
})

describe('rollUpCounts', () => {
  const tree = [node(1, '根', { children: [node(2, '子', { children: [node(3, '孙')] })] })]

  it('父分类的数是含子分类的总数', () => {
    const counts = rollUpCounts(tree, new Map([[3, 5]]))
    expect(counts.get(3)).toBe(5)
    expect(counts.get(2)).toBe(5)
    expect(counts.get(1)).toBe(5)
  })

  it('同一层多个子分类相加', () => {
    const wide = [node(1, '根', { children: [node(2, 'A'), node(3, 'B')] })]
    const counts = rollUpCounts(wide, new Map([
      [2, 2],
      [3, 3],
    ]))
    expect(counts.get(1)).toBe(5)
  })

  it('没有直属条目的分类也出现在结果里（写 0）', () => {
    const counts = rollUpCounts([node(9, '空')], new Map())
    expect(counts.get(9)).toBe(0)
  })
})

describe('flattenCategories', () => {
  it('按前序拍平并带上层级', () => {
    const flat = flattenCategories([
      node(1, '根', { children: [node(2, '子'), node(3, '子2', { children: [node(4, '孙')] })] }),
    ])
    expect(flat.map((row) => [row.node.id, row.depth])).toEqual([
      [1, 0],
      [2, 1],
      [3, 1],
      [4, 2],
    ])
  })
})

describe('buildRailSections', () => {
  const sectionKeys = (sections: RailSection[]) => sections.map((s) => s.key)
  /** 按 key 取一段（noUncheckedIndexedAccess 下下标访问都要断言，这里一次收口）。 */
  const section = (sections: RailSection[], key: string): RailSection => {
    const found = sections.find((candidate) => candidate.key === key)
    if (found === undefined) throw new Error(`缺少 ${key} 段`)
    return found
  }

  it('永远是三段，顺序固定', () => {
    expect(sectionKeys(buildRailSections({ categories: [], trackSlugs: new Set(), direct: new Map() })))
      .toEqual(['track', 'interview', 'reading'])
  })

  it('轨道以 /learn/tracks 的 slug 为准，lineKind 漏标也认得出来', () => {
    const categories = [node(1, 'Python 从零', { slug: 'python-from-zero', lineKind: null })]
    const sections = buildRailSections({
      categories,
      trackSlugs: new Set(['python-from-zero']),
      direct: new Map(),
    })
    expect(section(sections, 'track').items.map((item) => item.id)).toEqual([1])
    expect(section(sections, 'reading').items).toEqual([])
  })

  it('拿不到轨道集合时退回 lineKind', () => {
    const categories = [node(1, '老轨道', { slug: 'python-from-zero', lineKind: 'course' })]
    const sections = buildRailSections({ categories, trackSlugs: new Set(), direct: new Map() })
    expect(section(sections, 'track').items.map((item) => item.id)).toEqual([1])
  })

  it('纯容器不占一行：子项上浮到父分类那个分组里', () => {
    const categories = [
      node(10, '书籍详解', { children: [node(11, '一本书'), node(12, '另一本')] }),
    ]
    const sections = buildRailSections({ categories, trackSlugs: new Set(), direct: new Map() })
    const reading = section(sections, 'reading')
    expect(reading.items.map((item) => item.id)).toEqual([11, 12])
    const bookGroup = reading.groups.find((group) => group.label === '书籍详解')
    expect(bookGroup?.items.map((item) => item.id)).toEqual([11, 12])
  })

  it('挂了直属条目的父分类自己也占一行，子分类继续展开', () => {
    const categories = [
      node(10, '书籍详解', { children: [node(11, '一本书')] }),
    ]
    const sections = buildRailSections({
      categories,
      trackSlugs: new Set(),
      direct: new Map([[10, 3]]),
    })
    expect(section(sections, 'reading').items.map((item) => item.id)).toEqual([10, 11])
  })

  it('名里带面经/面试/八股的进「求职面经」', () => {
    const categories = [node(20, 'Java 面经'), node(21, '前端面试真题'), node(22, '后端八股')]
    const sections = buildRailSections({ categories, trackSlugs: new Set(), direct: new Map() })
    expect(section(sections, 'interview').items.map((item) => item.id)).toEqual([20, 21, 22])
    expect(section(sections, 'reading').items).toEqual([])
  })

  it('按父分类 slug 分组，其余并进「其他」', () => {
    const categories = [
      node(30, '核心源码解析', { children: [node(31, '源码一篇')] }),
      node(32, '计算机基础', { children: [node(33, '网络一篇')] }),
    ]
    const sections = buildRailSections({ categories, trackSlugs: new Set(), direct: new Map() })
    const labels = section(sections, 'reading').groups.map((group) => group.label)
    expect(labels).toEqual(['核心源码解析', '其他'])
  })
})

describe('pageNumbersAround', () => {
  it('七页以内全列', () => {
    expect(pageNumbersAround(1, 5)).toEqual([1, 2, 3, 4, 5])
    expect(pageNumbersAround(3, 7)).toEqual([1, 2, 3, 4, 5, 6, 7])
  })

  it('页数多时只留「1 … 当前±1 … 末页」', () => {
    expect(pageNumbersAround(5, 20)).toEqual([1, '…', 4, 5, 6, '…', 20])
  })

  it('首页与末页不出现重复的省略号', () => {
    expect(pageNumbersAround(1, 20)).toEqual([1, 2, '…', 20])
    expect(pageNumbersAround(20, 20)).toEqual([1, '…', 19, 20])
  })
})
