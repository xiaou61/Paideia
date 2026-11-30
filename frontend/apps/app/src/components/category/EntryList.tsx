/**
 * 右侧条目列表（2026-11-30 从 `CategoryEntriesPage.tsx` 切出）。
 *
 * <p>只负责"一行怎么排"，取数、翻页、搜索都在外面。`testid` 与类名保持原样——
 * `entry-list` / `entry-link-*` / `entry-title` / `entry-read-mark` 被 knowledge 与 perf 两组 e2e 依赖。
 */
import type { EntrySummary } from '@paideia/knowledge'
import { Check, ChevronRight } from 'lucide-react'
import { Link } from 'react-router'

import { cardExcerpt } from '../../category-browse'

export function EntryList({
  items,
  viewedIds,
  showCategory,
}: {
  items: EntrySummary[]
  viewedIds: ReadonlySet<number>
  /** 只在「全部条目」时显示分类名；进了某个分类它就是废话。 */
  showCategory: boolean
}) {
  return (
    <ul
      className="border-border divide-border divide-y overflow-hidden rounded-xl border"
      data-testid="entry-list"
    >
      {items.map((item) => {
        const excerpt = cardExcerpt(item.excerpt, item.title)
        const read = viewedIds.has(item.id)
        return (
          <li key={item.id}>
            <Link
              to={`/knowledge/entries/${item.id}`}
              data-testid={`entry-link-${item.id}`}
              className="group hover:bg-accent/40 focus-ring flex items-start gap-4 px-5 py-4 transition-colors"
            >
              <span className="min-w-0 flex-1">
                {/*
                  已读的标题降到次文本色（面试鸭就是"做过的变灰"）。**但 hover 必须回到正文色**，
                  否则一行灰标题读起来像"已被禁用"，而不是"看过了但还能再看"。
                */}
                <span
                  data-testid="entry-title"
                  className={
                    'block leading-6 font-medium transition-colors group-hover:text-foreground ' +
                    (read ? 'text-muted-foreground' : 'text-foreground')
                  }
                >
                  {item.title}
                </span>
                {/* 一句摘要：读者靠它判断"这条讲什么"，所以它必须紧贴标题、一行就够 */}
                {excerpt === '' ? null : (
                  /* 不要加 `block`：`line-clamp-*` 自带 `display:-webkit-box`，被 block 覆盖后就不截断了 */
                  <span className="text-muted-foreground mt-1 line-clamp-1 text-sm leading-6">
                    {excerpt}
                  </span>
                )}
                <span className="text-muted-foreground mt-2 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs">
                  {showCategory && item.categoryName !== null ? <span>{item.categoryName}</span> : null}
                  <span className="tabular-nums">
                    {new Date(item.updatedAt).toLocaleDateString('zh-CN')}
                  </span>
                </span>
              </span>
              {read ? (
                <span
                  data-testid="entry-read-mark"
                  title="你看过这条"
                  className="text-muted-foreground mt-0.5 flex shrink-0 items-center gap-1 text-xs"
                >
                  <Check className="size-3.5" />
                  已读
                </span>
              ) : null}
              <ChevronRight className="text-muted-foreground group-hover:text-foreground mt-1 size-4 shrink-0 transition-colors" />
            </Link>
          </li>
        )
      })}
    </ul>
  )
}
