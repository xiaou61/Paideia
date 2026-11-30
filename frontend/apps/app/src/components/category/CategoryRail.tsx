/**
 * 左侧分类目录：**真链接**（每一项指向 `/knowledge/categories/:id`），不是前端切换。
 *
 * <p>做成链接而不是按钮，是为了保住深链接与后退：`/knowledge/categories/12` 可以发给别人，
 * 刷新、后退都落到同一页。前端切换看着快，但地址栏不动，用户"回到上一个分类"只能靠记忆。
 *
 * <p>2026-11-17 起左栏分三段（学习轨道 / 求职面经 / 精读·书籍·其他），不再把 53 个分类
 * 一口气平铺。段标题是可折叠按钮（非链接），所以 `category-grid` 里的第一个 `<a>` 仍是真实分类，
 * 保住既有 e2e「点第一个分类」的语义。
 *
 * <p>窄屏不渲染（父组件用 `hidden md:block` 藏掉），换成顶部横向标签——240px 的侧栏在手机上
 * 会把正文挤没。
 *
 * <p>2026-11-30 从 `CategoryEntriesPage.tsx` 搬到这里，逻辑与类名未改，只把入参类型从页面导到
 * `category-browse.ts`——这个组件本来就不需要知道数据是怎么取的。
 */
import { Input } from '@paideia/ui'
import type { CategoryNode } from '@paideia/knowledge'
import { ChevronRight, Layers, Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link } from 'react-router'

import type { RailSection } from '../../category-browse'

export function CategoryRail({
  sections,
  counts,
  readCounts,
  totalRead,
  countsReady,
  scopedId,
  totalAll,
  loading,
  className,
}: {
  sections: RailSection[]
  counts: ReadonlyMap<number, number>
  readCounts: ReadonlyMap<number, number>
  totalRead: number
  countsReady: boolean
  scopedId: number | null
  totalAll: number
  loading: boolean
  className?: string
}) {
  const [filter, setFilter] = useState('')
  const [closed, setClosed] = useState<Record<string, boolean>>({})
  const isOpen = (section: RailSection) =>
    closed[section.key] === undefined ? section.defaultOpen : !closed[section.key]
  const toggle = (section: RailSection) =>
    setClosed((prev) => ({ ...prev, [section.key]: isOpen(section) }))

  const keyword = filter.trim()
  const flatAll = useMemo(() => sections.flatMap((section) => section.items), [sections])
  const matched = useMemo(
    () => (keyword === '' ? [] : flatAll.filter((node) => node.name.includes(keyword))),
    [flatAll, keyword],
  )

  const renderRow = (node: CategoryNode) => {
    const active = node.id === scopedId
    const total = counts.get(node.id) ?? 0
    const read = readCounts.get(node.id) ?? 0
    return (
      <li key={node.id}>
        <Link
          to={`/knowledge/categories/${node.id}`}
          data-testid={`category-card-${node.id}`}
          title={node.name}
          className={
            'flex items-center justify-between gap-2 rounded-lg py-2 pr-3 pl-3 text-sm transition-colors ' +
            (active ? 'bg-primary/10 text-primary font-medium' : 'text-foreground hover:bg-accent/50')
          }
        >
          <span className="min-w-0 truncate">{node.name}</span>
          <span
            className="text-muted-foreground shrink-0 text-xs tabular-nums"
            title={countsReady ? `已读 ${read} / 共 ${total}` : undefined}
          >
            {/* 只显示「已读/总数」；空分类写一个 0 —— 「0/0」是噪音 */}
            {countsReady ? (total === 0 ? '0' : `${read}/${total}`) : ''}
          </span>
        </Link>
      </li>
    )
  }

  return (
    <aside className={className}>
      {/* 目录比一屏还长时不再把整页撑高：高度封顶、目录自己滚，页面整体长度交给右栏分页决定 */}
      <div className="md:sticky md:top-20 md:max-h-[calc(100vh-6rem)] md:overflow-y-auto md:pb-6 md:pr-1">
        <div className="relative mb-2">
          <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-3.5 -translate-y-1/2" />
          <Input
            value={filter}
            onChange={(event) => setFilter(event.target.value)}
            placeholder="筛选分类"
            aria-label="筛选分类"
            className="h-8 rounded-full pl-8 text-xs"
          />
        </div>
        {loading ? (
          <p className="text-muted-foreground px-2 py-3 text-xs" data-testid="category-state">
            加载分类…
          </p>
        ) : (
          <>
            {/*
              「全部条目」刻意放在 `category-grid` **外面**：它是"不挑分类"这个动作，不是分类。
              顺带保住既有 e2e 的语义——`category-grid` 里的第一个链接必须是一个真实分类
              （否则"点第一个分类"会点到"全部条目"上）。
            */}
            <Link
              to="/knowledge/entries"
              data-testid="all-entries-card"
              className={
                'mb-1 flex items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm transition-colors ' +
                (scopedId === null
                  ? 'bg-primary/10 text-primary font-medium'
                  : 'text-foreground hover:bg-accent/50')
              }
            >
              <span className="flex min-w-0 items-center gap-1.5">
                <Layers className="size-3.5 shrink-0" />
                <span className="truncate">全部条目</span>
              </span>
              <span
                className="text-muted-foreground shrink-0 text-xs tabular-nums"
                title={countsReady || totalAll > 0 ? `已读 ${totalRead} / 共 ${totalAll}` : undefined}
              >
                {countsReady || totalAll > 0 ? `${totalRead}/${totalAll}` : ''}
              </span>
            </Link>
            <ul className="space-y-0.5" data-testid="category-grid">
              {keyword !== '' ? (
                <>
                  {matched.map(renderRow)}
                  {matched.length === 0 ? (
                    <li className="text-muted-foreground px-3 py-2 text-xs">没有匹配的分类</li>
                  ) : null}
                </>
              ) : (
                sections.map((section) => {
                  const open = isOpen(section)
                  return (
                    <li key={section.key} className={section.key === 'track' ? '' : 'mt-2'}>
                      <button
                        type="button"
                        onClick={() => toggle(section)}
                        aria-expanded={open}
                        title={section.hint}
                        data-testid={`rail-section-${section.key}`}
                        className="text-muted-foreground hover:text-foreground focus-ring flex w-full items-center gap-1.5 rounded-lg px-2 py-1.5 text-xs font-medium"
                      >
                        <ChevronRight
                          className={
                            'size-3.5 shrink-0 transition-transform ' + (open ? 'rotate-90' : '')
                          }
                        />
                        <span className="truncate">{section.label}</span>
                        <span className="ml-auto tabular-nums opacity-70">{section.items.length}</span>
                      </button>
                      {open
                        ? section.groups.map((group) => (
                            <div key={group.key} className="mt-0.5">
                              {group.label === '' ? null : (
                                <p className="text-muted-foreground/80 px-3 pt-1 pb-0.5 text-[11px]">
                                  {group.label}
                                </p>
                              )}
                              <ul className="space-y-0.5">{group.items.map(renderRow)}</ul>
                            </div>
                          ))
                        : null}
                    </li>
                  )
                })
              )}
            </ul>
          </>
        )}
      </div>
    </aside>
  )
}
