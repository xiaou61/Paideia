import { errorMessage } from '@paideia/core'
import { NoteAutosaver, shouldApplyServerDocument } from '@paideia/knowledge'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, FilePlus, FolderPlus } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'

import {
  Alert,
  AlertDescription,
  AppShell,
  Button,
  Card,
  CardContent,
  CardHeader,
  CardTitle,
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  Empty,
  EmptyDescription,
  EmptyHeader,
  EmptyTitle,
  Input,
  PageHeader,
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
  Spinner,
} from '@paideia/ui'

import { BacklinksPanel } from '../components/notes/BacklinksPanel'
import { CategoryCombobox, DocEditor, LevelSelect } from '../components/notes/DocEditor'
import { DocTree } from '../components/notes/DocTree'
import { uploadNoteImage } from '../components/notes/image-upload'
import { OutlinePanel } from '../components/notes/OutlinePanel'
import { SearchPanel } from '../components/notes/SearchPanel'
import { LearnerHeader } from '../components/LearnerHeader'
import { notes } from '../notes-api'

/** 单个知识库的工作区：左侧目录树、中间编辑器、右侧大纲与双链。 */
export function NoteWorkspacePage() {
  const params = useParams()
  const bookId = Number(params.bookId)
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()

  const [selected, setSelected] = useState<number | null>(null)
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [docCategory, setDocCategory] = useState('')
  const [docLevel, setDocLevel] = useState('')
  const [dirty, setDirty] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [createKind, setCreateKind] = useState<'doc' | 'folder' | null>(null)
  const [newTitle, setNewTitle] = useState('')
  const [newDocType, setNewDocType] = useState<'none' | 'tutorial' | 'gap_fill'>('none')
  const [newPairKey, setNewPairKey] = useState('')
  const [newCategory, setNewCategory] = useState('')
  const [newLevel, setNewLevel] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('')
  const [deleteTarget, setDeleteTarget] = useState<number | null>(null)
  const [shareOpen, setShareOpen] = useState(false)
  const [copiedShare, setCopiedShare] = useState<string | null>(null)
  const [renameTarget, setRenameTarget] = useState<{ id: number; title: string } | null>(null)
  const [renameTitle, setRenameTitle] = useState('')
  const [zen, setZen] = useState(false)
  /** 已载入编辑器的文档 id：只有切换到别的文档时才用服务端内容刷新本地，避免覆盖未保存草稿。 */
  const loadedDocIdRef = useRef<number | null>(null)
  /**
   * 自动保存状态机（防抖 + 保存期间补存）。语义与单测见 @paideia/knowledge 的 note-autosave。
   * save 回调自包含：用 draft 自身字段落库并失效相关查询，不依赖渲染闭包里的 selected。
   */
  const autosaverRef = useRef<NoteAutosaver | null>(null)
  if (autosaverRef.current === null) {
    autosaverRef.current = new NoteAutosaver(
      { selected: null, entryId: null, title: '', body: '', category: '', level: '' },
      {
        debounceMs: 700,
        save: async (draft) => {
          if (draft.selected === null) {
            return
          }
          await notes.updateDoc(draft.selected, {
            entryId: draft.entryId,
            title: draft.title,
            body: draft.body,
            category: draft.category.trim() === '' ? null : draft.category.trim(),
            level: draft.level === '' ? null : draft.level,
          })
          void queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
          void queryClient.invalidateQueries({ queryKey: ['note-doc', draft.selected] })
          void queryClient.invalidateQueries({ queryKey: ['note-links', draft.selected] })
        },
        onError: (reason) => setError(errorMessage(reason)),
        onSavingChange: (value) => setSaving(value),
        onDirtyChange: (value) => setDirty(value),
      },
    )
  }
  const autosaver = autosaverRef.current

  const booksQuery = useQuery({ queryKey: ['note-books'], queryFn: () => notes.listBooks() })
  const book = booksQuery.data?.find((item) => item.id === bookId)

  const treeQuery = useQuery({
    queryKey: ['note-tree', bookId],
    queryFn: () => notes.tree(bookId),
    enabled: Number.isFinite(bookId),
  })

  const docQuery = useQuery({
    queryKey: ['note-doc', selected],
    queryFn: () => (selected === null ? Promise.resolve(null) : notes.read(selected)),
    enabled: selected !== null,
  })

  // 草稿同步必须放在 effect 里：渲染期直接写 autosaver 的字段，等于在渲染过程中产生副作用，
  // 并发渲染下被丢弃的那一帧也会覆盖 latest，而 flush() 读的正是 latest ——
  // 结果是落库内容可能来自一帧从未上屏的草稿。
  useEffect(() => {
    autosaver.setDraft({
      selected,
      entryId: docQuery.data?.entryId ?? null,
      title,
      body,
      category: docCategory,
      level: docLevel,
    })
  }, [autosaver, selected, docQuery.data, title, body, docCategory, docLevel])

  const linksQuery = useQuery({
    queryKey: ['note-links', selected],
    queryFn: () => (selected === null ? Promise.resolve(null) : notes.links(selected)),
    enabled: selected !== null,
  })

  const sharesQuery = useQuery({
    queryKey: ['note-book-shares', bookId],
    queryFn: () => notes.activeBookShares(bookId),
    enabled: shareOpen && Number.isFinite(bookId),
  })

  // 从检索结果 / 双链跳进来时带 selected（跨库会换路由，这里接住）。
  useEffect(() => {
    const state = location.state as { selected?: number } | null
    if (state !== null && typeof state.selected === 'number') {
      setSelected(state.selected)
    }
  }, [location.state])

  useEffect(() => {
    const doc = docQuery.data
    if (doc === undefined || doc === null) {
      return
    }
    // 只在“切换到另一篇文档”时用服务端内容刷新编辑器；同一篇文档的后台刷新
    // （保存后的 invalidate、窗口聚焦重取等）不覆盖本地，避免把正在编辑的草稿冲掉。
    if (!shouldApplyServerDocument(loadedDocIdRef.current, doc.id)) {
      return
    }
    setTitle(doc.title)
    setBody(doc.body)
    setDocCategory(doc.category ?? '')
    setDocLevel(doc.level ?? '')
    loadedDocIdRef.current = doc.id
    autosaver.markClean()
  }, [docQuery.data])

  // 切换文档（含清空、新建后选中）时丢弃上一篇排队的自动保存，避免把旧内容写到新文档。
  useEffect(() => {
    autosaver.markClean()
  }, [selected])

  // 卸载时清掉未触发的防抖计时，避免定时器泄漏。
  useEffect(() => () => autosaverRef.current?.dispose(), [])

  const selectedNode = (treeQuery.data ?? []).find((node) => node.id === selected)
  const pairNode =
    selectedNode !== undefined && selectedNode.kind === 'doc' && selectedNode.pairKey !== null
      ? (treeQuery.data ?? []).find(
          (node) =>
            node.id !== selectedNode.id && node.kind === 'doc' && node.pairKey === selectedNode.pairKey,
        )
      : undefined
  const categoryOptions = Array.from(
    new Set(
      (treeQuery.data ?? [])
        .filter((node) => node.kind === 'doc' && node.category !== null && node.category !== '')
        .map((node) => node.category as string),
    ),
  ).sort((a, b) => a.localeCompare(b, 'zh-Hans-CN'))

  async function openDoc(id: number): Promise<void> {
    const doc = await notes.read(id)
    if (typeof doc.bookId === 'number' && doc.bookId !== bookId) {
      navigate(`/notes/${doc.bookId}`, { state: { selected: id } })
      return
    }
    setSelected(id)
  }

  function chooseDoc(id: number): void {
    if (dirty && !window.confirm('有未保存的改动，确定切换吗？')) {
      return
    }
    setSelected(id)
  }

  /** 把 dragId 挂到 parentId 下第 index 位；同级按新顺序重新编号落库。 */
  async function applyMove(dragId: number, parentId: number | null, index: number): Promise<void> {
    setError(null)
    const nodes = treeQuery.data ?? []
    const parentOf = new Map<number, number | null>()
    for (const node of nodes) {
      parentOf.set(node.id, node.parentId)
    }
    let cursor = parentId
    while (cursor !== null && cursor !== undefined) {
      if (cursor === dragId) {
        setError('不能把节点移动到自己的子孙目录下')
        return
      }
      cursor = parentOf.get(cursor) ?? null
    }
    const siblings = nodes
      .filter((node) => node.parentId === parentId && node.id !== dragId)
      .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
    const order: number[] = siblings.map((node) => node.id)
    const at = Math.max(0, Math.min(index, order.length))
    order.splice(at, 0, dragId)
    try {
      for (let i = 0; i < order.length; i++) {
        const id = order[i]
        if (id === undefined) {
          continue
        }
        const original = nodes.find((node) => node.id === id)
        if (id === dragId || original === undefined || original.sortOrder !== i || original.parentId !== parentId) {
          await notes.moveNode(id, parentId, i)
        }
      }
      await queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
    } catch (reason) {
      setError(errorMessage(reason))
    }
  }

  const renameNode = useMutation({
    // 只发标题：原来先 read 再整篇 updateDoc，读到的正文是服务端旧值，
    // 会把编辑器里尚未落库的草稿覆盖掉（自动保存 700ms 防抖正好可能还没落）。
    mutationFn: (input: { id: number; title: string }) => notes.renameNode(input.id, input.title),
    onSuccess: (updated) => {
      setRenameTarget(null)
      void queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
      if (updated.id === selected) {
        setTitle(updated.title)
        void queryClient.invalidateQueries({ queryKey: ['note-doc', selected] })
      }
    },
    onError: (reason) => setError(errorMessage(reason)),
  })

  const createNode = useMutation({
    mutationFn: (input: {
      kind: 'doc' | 'folder'
      title: string
      docType?: 'tutorial' | 'gap_fill' | null
      pairKey?: string | null
      category?: string | null
      level?: string | null
    }) =>
      notes.createNode({
        bookId,
        parentId: selectedNode?.kind === 'folder' ? selectedNode.id : null,
        kind: input.kind,
        title: input.title,
        body: '',
        docType: input.docType ?? null,
        pairKey: input.pairKey ?? null,
        category: input.category ?? null,
        level: input.level ?? null,
      }),
    onSuccess: (created, input) => {
      setCreateKind(null)
      setNewTitle('')
      setNewDocType('none')
      setNewPairKey('')
      setNewCategory('')
      setNewLevel('')
      void queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
      if (input.kind === 'doc') {
        setSelected(created.id)
      }
    },
    onError: (reason) => setError(errorMessage(reason)),
  })

  /** 教程缺「查漏补缺」时，一键在同目录建配对文档。 */
  const addGapFill = useMutation({
    mutationFn: (input: { pairKey: string; parentId: number | null }) =>
      notes.createNode({
        bookId,
        parentId: input.parentId,
        kind: 'doc',
        title: '查漏补缺',
        body: '',
        docType: 'gap_fill',
        pairKey: input.pairKey,
      }),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
      setSelected(created.id)
    },
    onError: (reason) => setError(errorMessage(reason)),
  })

  const removeNode = useMutation({
    mutationFn: (id: number) => notes.removeNode(id),
    onSuccess: (_result, id) => {
      setDeleteTarget(null)
      if (selected === id) {
        setSelected(null)
      }
      void queryClient.invalidateQueries({ queryKey: ['note-tree', bookId] })
    },
    onError: (reason) => setError(errorMessage(reason)),
  })

  const createShare = useMutation({
    mutationFn: () => notes.shareBook(bookId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['note-book-shares', bookId] })
    },
    onError: (reason) => setError(errorMessage(reason)),
  })

  function jumpTo(heading: string): void {
    const headings = Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,h6'))
    const match = headings.find((element) => element.textContent?.trim() === heading)
    match?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  const bookMissing = booksQuery.isSuccess && book === undefined

  if (!Number.isFinite(bookId) || bookMissing) {
    return (
      <AppShell title="Paideia" actions={<LearnerHeader />}>
        <PageHeader title="知识库" description="这个知识库不存在，或者你没有访问权限。" />
        <Alert variant="destructive">
          <AlertDescription className="flex flex-wrap items-center gap-3">
            <span>找不到这个知识库，可能已被删除，或者分享链接已失效。</span>
            <Button variant="outline" size="sm" render={<Link to="/notes" />}>
              返回知识库列表
            </Button>
          </AlertDescription>
        </Alert>
      </AppShell>
    )
  }

  return (
    <AppShell title="Paideia" actions={<LearnerHeader />} full>
      {zen ? null : (
        <PageHeader
          title={book?.name ?? '知识库'}
          description={book?.description ?? '整理你的文档与目录，正文用 Markdown 保存。'}
          actions={
            <div className="flex items-center gap-2">
              <Button variant="outline" size="sm" onClick={() => setShareOpen(true)}>
                分享
              </Button>
              <Button variant="ghost" size="sm" render={<Link to="/notes" />}>
                返回知识库列表
              </Button>
            </div>
          }
        />
      )}

      {error !== null ? (
        <Alert variant="destructive" className="mb-4">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      ) : null}

      {treeQuery.isError ? (
        <Alert className="mb-4">
          <AlertDescription className="flex flex-wrap items-center gap-3">
            <span>目录加载失败，请检查网络后重试。</span>
            <Button variant="outline" size="sm" onClick={() => void treeQuery.refetch()}>
              重新加载
            </Button>
          </AlertDescription>
        </Alert>
      ) : null}

      <div className={zen ? 'grid gap-4' : 'grid gap-4 lg:grid-cols-[280px_minmax(0,1fr)_248px]'}>
        <aside className={zen ? 'hidden' : 'space-y-4 lg:sticky lg:top-20 lg:max-h-[calc(100dvh-7rem)] lg:overflow-auto'}>
          <Card>
            <CardHeader className="flex-row items-center justify-between space-y-0 py-3">
              <CardTitle className="text-sm">目录</CardTitle>
              <div className="flex gap-1">
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label="新建文档"
                  title="新建文档"
                  onClick={() => {
                    setNewTitle('')
                    setNewDocType('none')
                    setNewPairKey('')
                    setNewCategory('')
                    setNewLevel('')
                    setCreateKind('doc')
                  }}
                >
                  <FilePlus className="h-4 w-4" />
                </Button>
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label="新建目录"
                  title="新建目录"
                  onClick={() => {
                    setNewTitle('')
                    setCreateKind('folder')
                  }}
                >
                  <FolderPlus className="h-4 w-4" />
                </Button>
              </div>
            </CardHeader>
            {categoryOptions.length === 0 ? null : (
              <div className="px-3 pb-2">
                <Select
                  items={[
                    { value: '', label: '全部分类' },
                    ...categoryOptions.map((option) => ({ value: option, label: option })),
                  ]}
                  value={categoryFilter}
                  onValueChange={(value) => setCategoryFilter(value as string)}
                >
                  <SelectTrigger aria-label="按分类筛选" className="h-8 w-full text-xs">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="">全部分类</SelectItem>
                    {categoryOptions.map((option) => (
                      <SelectItem key={option} value={option}>
                        {option}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            )}
            <CardContent className="max-h-[50vh] overflow-auto py-2">
              {treeQuery.isLoading ? (
                <div className="flex justify-center py-6">
                  <Spinner />
                </div>
              ) : (
                <DocTree
                  nodes={treeQuery.data ?? []}
                  selectedId={selected}
                  onSelect={chooseDoc}
                  onDelete={(id) => setDeleteTarget(id)}
                  onRename={(id, currentTitle) => {
                    setRenameTitle(currentTitle)
                    setRenameTarget({ id, title: currentTitle })
                  }}
                  onMove={(dragId, parentId, index) => void applyMove(dragId, parentId, index)}
                  onAddGapFill={(pairKey, parentId) => addGapFill.mutate({ pairKey, parentId })}
                  categoryFilter={categoryFilter}
                />
              )}
            </CardContent>
          </Card>
        </aside>

        <section
          className={`overflow-hidden rounded-xl border border-border bg-card shadow-sm ${
            zen ? 'min-h-[calc(100dvh-6rem)]' : 'min-h-[70vh] lg:h-[calc(100dvh-9rem)]'
          }`}
        >
          {selected === null ? (
            <Empty className="h-full">
              <EmptyHeader>
                <EmptyTitle>选择左侧的一篇文档</EmptyTitle>
                <EmptyDescription>或点右上角的新建按钮，开始写第一篇。</EmptyDescription>
              </EmptyHeader>
            </Empty>
          ) : docQuery.isLoading ? (
            <div className="flex h-full items-center justify-center py-20">
              <Spinner />
            </div>
          ) : docQuery.isError ? (
            <div className="flex h-full flex-col items-center justify-center gap-3 py-20">
              <p className="text-sm font-medium">这篇文档加载失败，可能已被删除或无权访问。</p>
              <div className="flex gap-2">
                <Button variant="outline" onClick={() => void docQuery.refetch()}>
                  重试
                </Button>
                <Button variant="ghost" onClick={() => setSelected(null)}>
                  返回空白
                </Button>
              </div>
            </div>
          ) : (
            <DocEditor
              title={title}
              body={body}
              dirty={dirty}
              saving={saving}
              onTitle={(value) => {
                setTitle(value)
                autosaver.markDirty()
              }}
              onBody={(value) => {
                setBody(value)
                autosaver.markDirty()
              }}
              onSave={() => {
                void autosaver.flush()
              }}
              onUpload={uploadNoteImage}
              zen={zen}
              onToggleZen={() => setZen((current) => !current)}
              pairedTitle={pairNode?.title}
              onOpenPair={pairNode === undefined ? undefined : () => void openDoc(pairNode.id)}
              category={docCategory}
              onCategory={(value) => {
                setDocCategory(value)
                autosaver.markDirty()
              }}
              level={docLevel}
              onLevel={(value) => {
                setDocLevel(value)
                autosaver.markDirty()
              }}
              categoryOptions={categoryOptions}
            />
          )}
        </section>

        <aside className={zen ? 'hidden' : 'space-y-4 lg:sticky lg:top-20 lg:max-h-[calc(100dvh-7rem)] lg:overflow-auto'}>
          <Card>
            <CardHeader className="py-3">
              <CardTitle className="text-sm">检索</CardTitle>
            </CardHeader>
            <CardContent className="py-2">
              <SearchPanel onOpen={(id) => void openDoc(id)} />
            </CardContent>
          </Card>
          <Card>
            <CardHeader className="py-3">
              <CardTitle className="text-sm">大纲</CardTitle>
            </CardHeader>
            <CardContent className="py-2">
              <OutlinePanel body={body} onJump={jumpTo} />
            </CardContent>
          </Card>
          <Card>
            <CardHeader className="py-3">
              <CardTitle className="text-sm">双链</CardTitle>
            </CardHeader>
            <CardContent className="py-2">
              <BacklinksPanel links={linksQuery.data ?? undefined} onOpen={(id) => void openDoc(id)} />
            </CardContent>
          </Card>
        </aside>
      </div>

      <Dialog open={createKind !== null} onOpenChange={(open) => !open && setCreateKind(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{createKind === 'folder' ? '新建目录' : '新建文档'}</DialogTitle>
            <DialogDescription>
              {selectedNode?.kind === 'folder'
                ? `将放在目录「${selectedNode.title}」下面。`
                : '将放在知识库根目录。'}
            </DialogDescription>
          </DialogHeader>
          <Input
            aria-label={createKind === 'folder' ? '目录名称' : '文档标题'}
            placeholder={createKind === 'folder' ? '目录名称' : '文档标题'}
            value={newTitle}
            onChange={(event) => setNewTitle(event.target.value)}
          />
          {createKind === 'doc' ? (
            <div className="space-y-2">
              <label className="text-sm font-medium" htmlFor="new-doc-type">
                文档类型
              </label>
              <select
                id="new-doc-type"
                aria-label="文档类型"
                className="border-input bg-background h-9 w-full rounded-md border px-3 text-sm"
                value={newDocType}
                onChange={(event) =>
                  setNewDocType(event.target.value as 'none' | 'tutorial' | 'gap_fill')
                }
              >
                <option value="none">普通文档</option>
                <option value="tutorial">教程</option>
                <option value="gap_fill">查漏补缺</option>
              </select>
              {newDocType === 'none' ? null : (
                <Input
                  aria-label="单元标识"
                  placeholder="单元标识，如 A1（同标识的教程与查漏补缺成对）"
                  value={newPairKey}
                  onChange={(event) => setNewPairKey(event.target.value)}
                />
              )}
              <div className="flex items-center gap-2">
                <CategoryCombobox
                  value={newCategory}
                  onChange={setNewCategory}
                  options={categoryOptions}
                  className="flex-1"
                />
                <LevelSelect value={newLevel} onChange={setNewLevel} className="w-28" />
              </div>
            </div>
          ) : null}
          <DialogFooter>
            <Button variant="ghost" onClick={() => setCreateKind(null)}>
              取消
            </Button>
            <Button
              disabled={createNode.isPending || newTitle.trim() === ''}
              onClick={() => {
                if (createKind !== null && newTitle.trim() !== '') {
                  createNode.mutate({
                    kind: createKind,
                    title: newTitle.trim(),
                    docType: createKind === 'doc' && newDocType !== 'none' ? newDocType : null,
                    pairKey:
                      createKind === 'doc' && newDocType !== 'none' && newPairKey.trim() !== ''
                        ? newPairKey.trim()
                        : null,
                    category: createKind === 'doc' && newCategory.trim() !== '' ? newCategory.trim() : null,
                    level: createKind === 'doc' && newLevel !== '' ? newLevel : null,
                  })
                }
              }}
            >
              创建
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={deleteTarget !== null} onOpenChange={(open) => !open && setDeleteTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>删除这个节点？</DialogTitle>
            <DialogDescription>目录连带其中的子文档会一起删除，且无法恢复。</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="ghost" onClick={() => setDeleteTarget(null)}>
              取消
            </Button>
            <Button
              variant="destructive"
              disabled={removeNode.isPending}
              onClick={() => {
                if (deleteTarget !== null) removeNode.mutate(deleteTarget)
              }}
            >
              确认删除
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={shareOpen} onOpenChange={(open) => !open && setShareOpen(false)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>分享知识库「{book?.name ?? ''}」</DialogTitle>
            <DialogDescription>获得链接的人可免登录只读浏览整库，仅包含你自己的文档。链接 30 天有效。</DialogDescription>
          </DialogHeader>
          <div className="space-y-2">
            <Button size="sm" disabled={createShare.isPending} onClick={() => createShare.mutate()}>
              生成新的分享链接
            </Button>
            {sharesQuery.isLoading ? (
              <Spinner className="h-4 w-4" />
            ) : (
              <ul className="space-y-1 text-sm">
                {(sharesQuery.data ?? []).map((shareId) => (
                  <li key={shareId} className="flex items-center gap-2">
                    <code className="truncate text-xs">{notes.shareLink(shareId)}</code>
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label="复制链接"
                      onClick={() => {
                        void navigator.clipboard.writeText(notes.shareLink(shareId)).then(() => {
                          setCopiedShare(shareId)
                        })
                      }}
                    >
                      <Copy className="h-3.5 w-3.5" />
                    </Button>
                    {copiedShare === shareId ? <span className="text-xs text-muted-foreground">已复制</span> : null}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <DialogFooter>
            <Button variant="ghost" onClick={() => setShareOpen(false)}>
              关闭
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={renameTarget !== null} onOpenChange={(open) => !open && setRenameTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>重命名</DialogTitle>
            <DialogDescription>修改这个节点的标题。</DialogDescription>
          </DialogHeader>
          <Input
            aria-label="节点标题"
            value={renameTitle}
            onChange={(event) => setRenameTitle(event.target.value)}
          />
          <DialogFooter>
            <Button variant="ghost" onClick={() => setRenameTarget(null)}>
              取消
            </Button>
            <Button
              disabled={renameNode.isPending || renameTitle.trim() === ''}
              onClick={() => {
                if (renameTarget !== null && renameTitle.trim() !== '') {
                  renameNode.mutate({ id: renameTarget.id, title: renameTitle.trim() })
                }
              }}
            >
              保存
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </AppShell>
  )
}
