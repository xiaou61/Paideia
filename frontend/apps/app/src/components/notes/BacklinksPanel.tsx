import type { NoteLinks } from '../../notes-api'

interface BacklinksPanelProps {
  links: NoteLinks | undefined
  onOpen: (noteId: number) => void
}

/** 双链面板：出链（这篇指向谁）与反链（谁指向这篇）。 */
export function BacklinksPanel({ links, onOpen }: BacklinksPanelProps) {
  const outbound = links?.outbound ?? []
  const inbound = links?.inbound ?? []
  /**
   * `noteId` 为 null 表示悬空：出链是「写的标题还没建成文档」，入链是「来源文档已被删」。
   * 两种都只有标题可显示，硬跳转会去请求 `/notes/null`。
   */
  const row = (ref: (typeof outbound)[number], index: number, suffix = '') =>
    ref.noteId === null ? (
      <li key={`hang-${index}`}>
        <span className="text-muted-foreground">
          {ref.title}
          {suffix}
        </span>
      </li>
    ) : (
      <li key={ref.noteId}>
        <button
          type="button"
          className="max-w-full truncate text-left text-primary hover:underline"
          onClick={() => onOpen(ref.noteId as number)}
        >
          {ref.title}
        </button>
      </li>
    )
  return (
    <div className="space-y-4 text-sm">
      <div>
        <p className="mb-2 text-xs font-medium uppercase tracking-wide text-muted-foreground">
          反向链接（{inbound.length}）
        </p>
        {inbound.length === 0 ? (
          <p className="text-muted-foreground">还没有别的文档链接到这里。</p>
        ) : (
          <ul className="space-y-1">
            {inbound.map((ref, index) => row(ref, index, '（来源已删除）'))}
          </ul>
        )}
      </div>
      <div>
        <p className="mb-2 text-xs font-medium uppercase tracking-wide text-muted-foreground">
          出链（{outbound.length}）
        </p>
        {outbound.length === 0 ? (
          <p className="text-muted-foreground">这篇还没有指向别的文档。</p>
        ) : (
          <ul className="space-y-1">{outbound.map((ref, index) => row(ref, index, '（未找到）'))}</ul>
        )}
      </div>
    </div>
  )
}
