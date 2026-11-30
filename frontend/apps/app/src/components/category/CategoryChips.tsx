/**
 * 窄屏分类标签（2026-11-30 从 `CategoryEntriesPage.tsx` 切出）。
 *
 * <p>手机上左栏那条 240px 的侧栏会把正文挤没，所以同一份分类数据改成顶部一条可横向滑动的标签。
 * 与左栏是**同一批 URL**，只是排法不同——不是另一套数据。
 *
 * <p>芯片高 44px（`min-h-11`）：手机上这是本页最主要的可点目标，低于 44 就是可访问性回归
 * （`layout.mobile.spec.ts` 会拦）。`category-chips` / `category-chip-*` 被 e2e 依赖。
 */
import type { FlatCategory } from '../../category-browse'
import { Link } from 'react-router'

export function CategoryChips({
  flat,
  scopedId,
  totalAll,
}: {
  flat: FlatCategory[]
  scopedId: number | null
  totalAll: number
}) {
  return (
    <div
      className="mb-4 -mx-1 flex gap-1.5 overflow-x-auto px-1 pb-1 md:hidden"
      data-testid="category-chips"
    >
      <Link
        to="/knowledge/entries"
        data-testid="category-chip-all"
        className={
          'inline-flex min-h-11 shrink-0 items-center rounded-full border px-3 text-xs ' +
          (scopedId === null
            ? 'border-primary bg-primary/10 text-primary'
            : 'border-border text-muted-foreground')
        }
      >
        全部 {totalAll}
      </Link>
      {flat.map(({ node }) => (
        <Link
          key={node.id}
          to={`/knowledge/categories/${node.id}`}
          data-testid={`category-chip-${node.id}`}
          className={
            'inline-flex min-h-11 shrink-0 items-center rounded-full border px-3 text-xs ' +
            (node.id === scopedId
              ? 'border-primary bg-primary/10 text-primary'
              : 'border-border text-muted-foreground')
          }
        >
          {node.name}
        </Link>
      ))}
    </div>
  )
}
