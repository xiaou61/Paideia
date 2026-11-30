/**
 * 知识库浏览页的**取数层**（2026-11-30 从 `CategoryEntriesPage.tsx` 切出）。
 *
 * <p>这一页要四份数据（分类树、全库条目、我读过的、学习轨道）加一份分页列表，
 * 原来全挤在页面组件里，导致「改一个 query 的 staleTime」和「调左栏分组」这类互不相干的改动
 * 落在同一个几百行的文件里。现在取数只在两处：目录（`useCategoryCatalog`）和列表（`useCategoryEntries`）。
 *
 * <p>缓存键与 `staleTime` 都是页面上已经实测调过的值，搬动时保持不变：
 *
 * <ul>
 *   <li>全库条目 `staleTime` 5 分钟——一次取全库来聚合（645 条约 200KB），逐分类调计数接口是 46 次往返；</li>
 *   <li>我读过的 `staleTime: 0` 是有意的：从条目页按后退回来会**重新挂载**本页，这一格必须重新拉，
 *       否则刚看完的那条不会变成「已读」——那正是这个功能唯一要表达的瞬间。</li>
 * </ul>
 */
import {
  createKnowledgeApi,
  createLearningApi,
  fetchAllEntries,
  findCategoryPath,
  type CategoryNode,
  type EntrySummary,
  type TrackSummary,
} from '@paideia/knowledge'
import { useQuery, type UseQueryResult } from '@tanstack/react-query'
import { useMemo } from 'react'

import { api } from './api'
import {
  buildRailSections,
  directCounts,
  flattenCategories,
  rollUpCounts,
  type FlatCategory,
  type RailSection,
} from './category-browse'

const knowledge = createKnowledgeApi(api)
const learning = createLearningApi(api)

/** 每页条数（2026-11-18 起是**真翻页**，不再"加载更多"把列表越拉越长）。 */
export const CATEGORY_PAGE_SIZE = 12

export interface CategoryCatalog {
  categories: UseQueryResult<CategoryNode[]>
  allEntries: UseQueryResult<EntrySummary[]>
  tracks: UseQueryResult<TrackSummary[]>
  /** 分类树 → 含子分类的条目数。 */
  counts: Map<number, number>
  /** 分类树 → 含子分类的已读数。 */
  readCounts: Map<number, number>
  viewedIds: Set<number>
  totalRead: number
  countsReady: boolean
  railSections: RailSection[]
  flat: FlatCategory[]
  /** 当前分类到根的路径（未选中分类时为空）。 */
  path: CategoryNode[]
  current: CategoryNode | undefined
  /** 全库条数（拿不到聚合结果时为 undefined，页面会退回列表接口的 total）。 */
  totalAll: number | undefined
  loading: boolean
}

/** 左栏目录要的全部数据与派生结果。`scopedId` 只用来算面包屑路径。 */
export function useCategoryCatalog(scopedId: number | null): CategoryCatalog {
  const categories = useQuery({
    queryKey: ['knowledge-categories'],
    queryFn: () => knowledge.categories(),
  })

  const allEntries = useQuery({
    queryKey: ['knowledge-entries-all-compact'],
    queryFn: () => fetchAllEntries(knowledge),
    staleTime: 5 * 60 * 1000,
  })

  const viewed = useQuery({
    queryKey: ['knowledge-entry-views'],
    queryFn: () => knowledge.viewedEntries(),
    staleTime: 0,
  })

  /**
   * 学习轨道的真实集合（2026-11-17）。
   *
   * <p>分类表里的 `line_kind` 有历史漏标（操作系统 / 算法 / 人工智能 / 开源项目简讲 4 条明明是轨道
   * 却是 null），所以「是不是轨道」以 `/learn/tracks` 的 slug 为准，不依赖 `line_kind`。
   */
  const tracks = useQuery({
    queryKey: ['learn-tracks'],
    queryFn: () => learning.tracks(),
    staleTime: 5 * 60 * 1000,
  })

  const viewedIds = useMemo(
    () => new Set((viewed.data ?? []).map((row) => row.entryId)),
    [viewed.data],
  )

  const entries = allEntries.data
  // 直属数只算一遍，三处复用（总数、已读数、左栏判纯容器）。
  const direct = useMemo(() => directCounts(entries ?? []), [entries])
  const directRead = useMemo(
    () => directCounts((entries ?? []).filter((entry) => viewedIds.has(entry.id))),
    [entries, viewedIds],
  )

  const tree = categories.data ?? []
  const counts = useMemo(() => rollUpCounts(tree, direct), [tree, direct])
  const readCounts = useMemo(() => rollUpCounts(tree, directRead), [tree, directRead])

  const trackSlugs = useMemo(() => new Set((tracks.data ?? []).map((track) => track.slug)), [tracks.data])
  const railSections = useMemo(
    () => buildRailSections({ categories: tree, trackSlugs, direct }),
    [tree, trackSlugs, direct],
  )
  const flat = useMemo(() => flattenCategories(tree), [tree])

  const path = useMemo(
    () => (scopedId === null ? [] : findCategoryPath(tree, scopedId)),
    [tree, scopedId],
  )

  return {
    categories,
    allEntries,
    tracks,
    counts,
    readCounts,
    viewedIds,
    totalRead: viewed.data?.length ?? 0,
    countsReady: allEntries.isSuccess,
    railSections,
    flat,
    path,
    current: path.length === 0 ? undefined : path[path.length - 1],
    totalAll: entries?.length,
    loading: categories.isPending,
  }
}

export interface CategoryEntriesPageData {
  query: UseQueryResult<{ items: EntrySummary[]; total: number }>
  items: EntrySummary[]
  total: number
  totalPages: number
}

/** 右侧条目列表（按分类 + 搜索词 + 页码取一页）。 */
export function useCategoryEntries(
  scopedId: number | null,
  keyword: string,
  page: number,
): CategoryEntriesPageData {
  const query = useQuery({
    queryKey: ['knowledge-entries', scopedId, keyword, page],
    queryFn: () => knowledge.entries({ categoryId: scopedId, q: keyword, page, size: CATEGORY_PAGE_SIZE }),
    // 翻页时保留上一页内容，避免闪一下骨架
    placeholderData: (previousData) => previousData,
  })

  const items = query.data?.items ?? []
  const total = query.data?.total ?? 0
  return { query, items, total, totalPages: Math.max(1, Math.ceil(total / CATEGORY_PAGE_SIZE)) }
}
