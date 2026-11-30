/**
 * 右侧分页条（2026-11-30 从 `CategoryEntriesPage.tsx` 切出）。
 *
 * <p>2026-11-18 的形态：每页固定 12 条，上一页 / 下一页 + 页码 + 「第 x / y 页」。
 * 换分类或换搜索词由调用方把页码收回第 1 页，这里只管渲染与回传。
 * `entry-page-*` / `entry-pagination` / `entry-page-info` 被 e2e 依赖，类名与 testid 保持原样。
 */
import { Button } from '@paideia/ui'

export function EntryPagination({
  page,
  totalPages,
  total,
  pageNumbers,
  onPage,
}: {
  page: number
  totalPages: number
  total: number
  /** 页码窗口（含省略号），由 `pageNumbersAround()` 算，放外面是为了能单测。 */
  pageNumbers: (number | '…')[]
  onPage: (next: number) => void
}) {
  return (
    <div className="mt-6 flex flex-col items-center gap-3" data-testid="entry-pagination">
      <div className="flex flex-wrap items-center justify-center gap-1.5">
        <Button
          variant="outline"
          size="sm"
          disabled={page <= 1}
          onClick={() => onPage(page - 1)}
          data-testid="entry-page-prev"
        >
          上一页
        </Button>
        {pageNumbers.map((value, index) =>
          value === '…' ? (
            <span key={`gap-${index}`} className="text-muted-foreground px-1 text-xs">
              …
            </span>
          ) : (
            <Button
              key={value}
              variant={value === page ? 'default' : 'outline'}
              size="sm"
              aria-current={value === page ? 'page' : undefined}
              onClick={() => onPage(value)}
              data-testid={`entry-page-${value}`}
              className="min-w-9 tabular-nums"
            >
              {value}
            </Button>
          ),
        )}
        <Button
          variant="outline"
          size="sm"
          disabled={page >= totalPages}
          onClick={() => onPage(page + 1)}
          data-testid="entry-page-next"
        >
          下一页
        </Button>
      </div>
      <span className="text-muted-foreground text-xs" data-testid="entry-page-info">
        第 {page} / {totalPages} 页 · 共 {total} 条
      </span>
    </div>
  )
}
