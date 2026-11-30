/**
 * 知识库浏览页：**左侧分类目录 + 右侧条目列表**（2026-11-11 定稿）。
 *
 * <p>同一个组件服务三条路由：`/knowledge`（全部）、`/knowledge/entries`（全部）、
 * `/knowledge/categories/:categoryId`（某个分类）。三条走同一套两栏布局，差别只有右侧显示谁。
 *
 * <p><b>为什么是这个形态</b>（前面两版：色块卡片网格 → 面试鸭式密排表格 → 两列文章卡，用户都不满意）：
 *
 * <ul>
 *   <li><b>表格</b>：面试鸭每行有难度/标签等四个可扫字段，我们只有"标题 + 分类"，列大半是空的；</li>
 *   <li><b>卡片网格</b>：46 个分类铺成 46 张同尺寸卡，等于一堵卡墙，且每点一次分类才看得到内容；</li>
 *   <li><b>两栏目录</b>：分类本身当索引常驻左侧（带条目数），右侧立刻给出该分类的条目与**一句摘要**。
 *       不用跳转就能看清"这个分类有什么"，要深链接时左栏每一项仍是真 URL。</li>
 * </ul>
 *
 * <p>左栏在窄屏不是隐藏，而是变成顶部一条可横向滑动的分类标签（见 `CategoryChips`）——
 * 手机上 240px 的侧栏会把正文挤没。
 *
 * <p><b>2026-11-30 切了三刀</b>（这个文件 30 天改了 17 次，854 行）：取数进 `use-category-browse.ts`、
 * 纯派生（计数聚合、左栏分组、页码窗口）进 `category-browse.ts`、呈现进 `components/category/`。
 * 这里只剩下**路由参数 + 两个 UI 状态（搜索词、页码）+ 组装**，改左栏分组不必再翻 JSX。
 */
import {
  AppShell,
  Button,
  Empty,
  EmptyContent,
  EmptyDescription,
  EmptyHeader,
  EmptyMedia,
  EmptyTitle,
  ErrorAlert,
  Input,
  PageHeader,
} from '@paideia/ui'
import { ArrowRight, BookOpenCheck, FileText, Search } from 'lucide-react'
import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'

import { pageNumbersAround } from '../category-browse'
import { CategoryChips } from '../components/category/CategoryChips'
import { CategoryRail } from '../components/category/CategoryRail'
import { EntryList } from '../components/category/EntryList'
import { EntryPagination } from '../components/category/EntryPagination'
import { LearnerHeader } from '../components/LearnerHeader'
import { PageBreadcrumb } from '../components/PageBreadcrumb'
import { EntryListSkeleton } from '../components/skeletons'
import { useCategoryCatalog, useCategoryEntries } from '../use-category-browse'

export function CategoryEntriesPage() {
  const { categoryId } = useParams<{ categoryId: string }>()
  const [searchParams, setSearchParams] = useSearchParams()
  const scopedId = categoryId === undefined ? null : Number(categoryId)
  const keyword = searchParams.get('q') ?? ''
  const [draft, setDraft] = useState(keyword)

  useEffect(() => {
    setDraft(keyword)
  }, [keyword])

  const catalog = useCategoryCatalog(scopedId)

  /** 换分类或换搜索词都回到第 1 页。 */
  const [page, setPage] = useState(1)
  useEffect(() => {
    setPage(1)
  }, [scopedId, keyword])

  const entries = useCategoryEntries(scopedId, keyword, page)
  const { items, total, totalPages } = entries

  // 全库条数先取聚合结果，没到就退回列表接口的 total（两者同源，避免左栏先显示 0 再跳数）
  const totalAll = catalog.totalAll ?? total

  // 页码越界时（例如数据变少）收回到最后一页，避免停在一个空页
  useEffect(() => {
    if (page > totalPages) setPage(totalPages)
  }, [page, totalPages])

  /** 翻页：夹在 [1, totalPages] 内，翻完把列表滚回顶部，否则停在页脚看不到新一页。 */
  const goPage = (next: number) => {
    const clamped = Math.min(Math.max(1, next), totalPages)
    if (clamped === page) return
    setPage(clamped)
    if (typeof document !== 'undefined') {
      document
        .querySelector('[data-testid="entry-list"]')
        ?.scrollIntoView({ block: 'start', behavior: 'smooth' })
    }
  }

  const pageNumbers = useMemo(() => pageNumbersAround(page, totalPages), [page, totalPages])

  const applyKeyword = (next: string) => {
    const params = new URLSearchParams(searchParams)
    if (next === '') params.delete('q')
    else params.set('q', next)
    setSearchParams(params, { replace: true })
  }
  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    applyKeyword(draft.trim())
  }

  const breadcrumb = useMemo(() => {
    const base = [{ label: '知识库', to: '/knowledge', testId: 'back-to-categories' }]
    const trail = catalog.path.map((node) => ({
      label: node.name,
      to: `/knowledge/categories/${node.id}`,
    }))
    if (keyword.trim() !== '') return [...base, ...trail, { label: `搜索：${keyword.trim()}` }]
    return scopedId === null ? [...base, { label: '全部条目' }] : [...base, ...trail]
  }, [catalog.path, keyword, scopedId])

  const current = catalog.current
  const title = scopedId === null ? '全部条目' : (current?.name ?? '分类')

  return (
    <AppShell title="Paideia" actions={<LearnerHeader />} wide>
      <PageBreadcrumb items={breadcrumb} />

      <PageHeader
        title={title}
        description={
          scopedId === null ? '按更新时间排列；左边挑分类，右边就是它的内容。' : '这个分类下的条目。'
        }
      />

      {/* 学习轨道：同样的内容在「从零开始」里按关卡顺序排好了，给一条明确的另一条路 */}
      {current?.lineKind ? (
        <Link
          to={`/learn/${current.slug}`}
          data-testid="category-track-link"
          className="border-primary/30 bg-primary/[0.04] hover:border-primary/60 mb-6 flex items-center gap-3 rounded-xl border p-4 transition-colors"
        >
          <span className="bg-primary/10 text-primary flex size-9 shrink-0 items-center justify-center rounded-lg">
            <BookOpenCheck className="size-4" />
          </span>
          <span className="min-w-0 flex-1">
            <span className="block text-sm font-medium">这是一条学习轨道</span>
            <span className="text-muted-foreground mt-0.5 block text-xs">
              同样的内容在「从零开始」里按关卡顺序排好了，带进度与复习。
            </span>
          </span>
          <span className="text-primary flex shrink-0 items-center gap-1 text-sm">
            打开关卡地图
            <ArrowRight className="size-4" />
          </span>
        </Link>
      ) : null}

      <div className="grid gap-6 md:grid-cols-[15rem_minmax(0,1fr)]">
        {/* ── 左栏：分类目录（桌面常驻；窄屏换成下面的横向标签） ───────────────── */}
        <CategoryRail
          sections={catalog.railSections}
          counts={catalog.counts}
          readCounts={catalog.readCounts}
          totalRead={catalog.totalRead}
          countsReady={catalog.countsReady}
          scopedId={scopedId}
          totalAll={totalAll}
          loading={catalog.loading}
          className="hidden md:block"
        />

        {/* ── 右栏：条目 ───────────────────────────────────────────────────── */}
        <div className="min-w-0">
          <CategoryChips flat={catalog.flat} scopedId={scopedId} totalAll={totalAll} />

          <form onSubmit={onSubmit} className="mb-4 flex items-center gap-2">
            <div className="relative flex-1">
              <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2" />
              <Input
                value={draft}
                onChange={(event) => setDraft(event.target.value)}
                placeholder="搜索标题或正文"
                aria-label="搜索知识条目"
                data-testid="knowledge-search"
                className="h-9 rounded-full pl-9"
              />
            </div>
            <Button type="submit" size="sm" data-testid="knowledge-search-submit">
              搜索
            </Button>
            {keyword === '' ? null : (
              <Button
                type="button"
                size="sm"
                variant="ghost"
                data-testid="knowledge-search-clear"
                onClick={() => applyKeyword('')}
              >
                清除
              </Button>
            )}
            {entries.query.isSuccess ? (
              <span className="text-muted-foreground ml-auto shrink-0 text-xs" data-testid="entry-total">
                共 {total} 条
              </span>
            ) : null}
          </form>

          {entries.query.isPending ? <EntryListSkeleton count={6} /> : null}
          {entries.query.isError ? (
            <ErrorAlert
              title="条目加载失败"
              error={entries.query.error}
              testId="entry-state"
              onRetry={() => void entries.query.refetch()}
            />
          ) : null}

          {entries.query.isSuccess && items.length === 0 ? (
            <Empty data-testid="entry-empty">
              <EmptyHeader>
                <EmptyMedia variant="icon">
                  <FileText />
                </EmptyMedia>
                <EmptyTitle>
                  {keyword.trim() === '' ? '这里还没有条目' : `没有找到「${keyword.trim()}」`}
                </EmptyTitle>
                <EmptyDescription>
                  {keyword.trim() === ''
                    ? '换个分类看看，或者直接浏览全库。'
                    : '换一个词试试，或者去看全库内容。'}
                </EmptyDescription>
              </EmptyHeader>
              <EmptyContent>
                {keyword.trim() === '' ? (
                  <Button
                    variant="outline"
                    data-testid="entry-empty-all"
                    render={<Link to="/knowledge/entries" />}
                  >
                    看全部条目
                  </Button>
                ) : (
                  <Button
                    variant="outline"
                    data-testid="entry-empty-clear"
                    onClick={() => {
                      setDraft('')
                      applyKeyword('')
                    }}
                  >
                    清空搜索
                  </Button>
                )}
              </EmptyContent>
            </Empty>
          ) : null}

          {items.length === 0 ? null : (
            <EntryList items={items} viewedIds={catalog.viewedIds} showCategory={scopedId === null} />
          )}

          {entries.query.isSuccess && totalPages > 1 ? (
            <EntryPagination
              page={page}
              totalPages={totalPages}
              total={total}
              pageNumbers={pageNumbers}
              onPage={goPage}
            />
          ) : null}
        </div>
      </div>
    </AppShell>
  )
}
