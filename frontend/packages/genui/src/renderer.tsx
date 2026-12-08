import { Renderer, type RendererProps } from '@openuidev/react-lang'

import { paideiaLibrary } from './library'

type LibraryRendererProps = RendererProps<typeof paideiaLibrary>

export interface GenUiRendererProps {
  /** OpenUI Lang 源码（可为流式未完成状态）。 */
  response: string | null
  /** 是否仍在流式接收；流式期间表单等交互会被禁用。 */
  isStreaming?: boolean
  onAction?: LibraryRendererProps['onAction']
  onError?: LibraryRendererProps['onError']
  onParseResult?: LibraryRendererProps['onParseResult']
  onStateUpdate?: LibraryRendererProps['onStateUpdate']
  initialState?: Record<string, unknown>
  /** 外层容器 class，默认纵向 flex。 */
  className?: string
}

/**
 * 把 @openuidev/react-lang 的 Renderer 收口成一个稳定组件：
 * 固定使用 @paideia/ui 组件库，外部只需要给「文本 + 是否流式」。换库或换渲染器都只改这里。
 */
export function GenUiRenderer({
  response,
  isStreaming,
  onAction,
  onError,
  onParseResult,
  onStateUpdate,
  initialState,
  className,
}: GenUiRendererProps) {
  return (
    <div className={className ?? 'flex flex-col gap-3'}>
      <Renderer
        response={response}
        library={paideiaLibrary}
        isStreaming={isStreaming}
        onAction={onAction}
        onError={onError}
        onParseResult={onParseResult}
        onStateUpdate={onStateUpdate}
        initialState={initialState}
      />
    </div>
  )
}
