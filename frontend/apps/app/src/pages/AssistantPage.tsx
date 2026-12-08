import { createAssistantApi, type AssistantApi } from '@paideia/assistant'
import { errorMessage } from '@paideia/core'
import { GenUiRenderer, mergeOpenUi } from '@paideia/genui'
import {
  Alert,
  AlertDescription,
  AlertTitle,
  AppShell,
  Button,
  Card,
  PageHeader,
  Spinner,
  Markdown,
} from '@paideia/ui'
import { Bot, Send, Sparkles, User } from 'lucide-react'
import { useCallback, useRef, useState } from 'react'

import { api } from '../api'
import { LearnerHeader } from '../components/LearnerHeader'

const assistant: AssistantApi = createAssistantApi(api)

type Mode = 'chat' | 'openui'

interface Message {
  role: 'user' | 'assistant'
  content: string
  /** 界面模式下的"上一版程序"：本轮只输出补丁，渲染时与它合并。 */
  base?: string
}

/** 去掉模型偶尔包上的 ``` 围栏（流式未闭合时也能去掉起始行）。 */
function stripFences(text: string): string {
  return text
    .replace(/^\s*```[a-zA-Z]*\s*\n?/, '')
    .replace(/\n?\s*```\s*$/, '')
    .replace(/^\s*```[a-zA-Z]*\s*$/gm, '')
}

const OPENUI_SUGGESTIONS = [
  '做一个本周学习概览看板',
  '把这周的错题整理成一张表格',
  '给我一份 SQL 连接查询的速查卡',
]

/**
 * 智能助手（OpenUI 生成式界面）。
 *
 * <p><b>两种模式</b>：
 * <ul>
 *   <li>`chat`：普通对话，助手用 Markdown 回答（harness=assistant）。</li>
 *   <li>`openui`：把需求翻译成 OpenUI Lang，由 {@link GenUiRenderer} 用 @paideia/ui 渲染成真实组件
 *       （harness=genui）。同一段会话里继续提问时只输出变化的部分，前端用 {@link mergeOpenUi}
 *       与上一版程序合并 —— 这就是"增量编辑"。</li>
 * </ul>
 *
 * <p>切换模式会新建一段会话：行为是记在会话上的，不能中途换。
 */
export function AssistantPage() {
  const [mode, setMode] = useState<Mode>('openui')
  const [conversationId, setConversationId] = useState<number | null>(null)
  const [messages, setMessages] = useState<Message[]>([])
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const abortRef = useRef<AbortController | null>(null)
  /** 界面模式下最近一次完整程序，作为下一轮增量补丁的基底。 */
  const programRef = useRef<string>('')
  const bodyRef = useRef<HTMLDivElement | null>(null)

  const scrollToBottom = useCallback(() => {
    const el = bodyRef.current
    if (el !== null) el.scrollTop = el.scrollHeight
  }, [])

  const switchMode = useCallback(
    (next: Mode) => {
      if (next === mode) return
      abortRef.current?.abort()
      setMode(next)
      setConversationId(null)
      setMessages([])
      setError(null)
      setInput('')
      programRef.current = ''
    },
    [mode],
  )

  const send = useCallback(
    async (raw: string) => {
      const text = raw.trim()
      if (text === '' || busy) return
      setError(null)
      setInput('')

      let convId = conversationId
      if (convId === null) {
        try {
          const conv = await assistant.createConversation(null, mode === 'openui' ? 'genui' : 'assistant')
          convId = conv.id
          setConversationId(conv.id)
        } catch (cause) {
          setError(errorMessage(cause))
          return
        }
      }

      const base = mode === 'openui' ? programRef.current : undefined
      const assistantIndex = messages.length + 1
      setMessages((prev) => [
        ...prev,
        { role: 'user', content: text },
        { role: 'assistant', content: '', base },
      ])
      setBusy(true)
      const controller = new AbortController()
      abortRef.current = controller

      const patchAssistant = (update: (message: Message) => Message) => {
        setMessages((prev) => {
          const next = [...prev]
          const current = next[assistantIndex]
          if (current !== undefined && current.role === 'assistant') {
            next[assistantIndex] = update(current)
          }
          return next
        })
      }

      try {
        await assistant.sendMessage(
          convId,
          text,
          (event) => {
            if (event.type === 'content' && event.delta !== undefined) {
              patchAssistant((message) => ({ ...message, content: message.content + event.delta }))
              scrollToBottom()
            } else if (event.type === 'error') {
              setError(event.message ?? '助手暂时不可用，请稍后再试。')
            } else if (event.type === 'done') {
              if (event.empty === true) {
                setError('助手这次没有给出内容，换个说法再试。')
              }
            }
          },
          controller.signal,
        )
        if (mode === 'openui') {
          // 本轮结束：把「补丁」合并进上一版，作为下一轮的基底。
          setMessages((prev) => {
            const next = [...prev]
            const current = next[assistantIndex]
            if (current !== undefined && current.role === 'assistant') {
              const merged = mergeOpenUi(current.base ?? '', stripFences(current.content))
              programRef.current = merged
              next[assistantIndex] = { ...current, content: merged, base: undefined }
            }
            return next
          })
        }
      } catch (cause) {
        setError(errorMessage(cause))
      } finally {
        setBusy(false)
        abortRef.current = null
        scrollToBottom()
      }
    },
    [busy, conversationId, messages.length, mode, scrollToBottom],
  )

  const onAction = useCallback(
    (raw: unknown) => {
      const event = raw as { userMessage?: unknown; action?: unknown }
      const fromEvent = event.userMessage
      const fromAction =
        typeof event.action === 'object' && event.action !== null && 'context' in event.action
          ? (event.action as { context?: unknown }).context
          : undefined
      const candidate = typeof fromEvent === 'string' ? fromEvent : fromAction
      if (typeof candidate === 'string' && candidate.trim() !== '') {
        void send(candidate)
      }
    },
    [send],
  )

  const lastIndex = messages.length - 1

  return (
    <AppShell title="Paideia" actions={<LearnerHeader />} wide>
      <PageHeader
        title="智能助手"
        description={
          <>
            用一句话描述你想要的界面，助手会直接生成可交互的界面（OpenUI + 组件库映射到 @paideia/ui）。
            同一段对话里继续提要求，只改变化的部分。
          </>
        }
        actions={
          <div className="flex items-center gap-1 rounded-xl border border-border bg-card p-1">
            <Button
              size="sm"
              variant={mode === 'chat' ? 'default' : 'ghost'}
              data-testid="assistant-mode-chat"
              onClick={() => { switchMode('chat') }}
            >
              对话模式
            </Button>
            <Button
              size="sm"
              variant={mode === 'openui' ? 'default' : 'ghost'}
              data-testid="assistant-mode-openui"
              onClick={() => { switchMode('openui') }}
              className="gap-1.5"
            >
              <Sparkles className="size-3.5" />
              界面模式
            </Button>
          </div>
        }
      />

      <Card className="mt-6 overflow-hidden">
        <div
          ref={bodyRef}
          data-testid="assistant-transcript"
          className="flex-1 space-y-5 overflow-y-auto px-4 py-6 sm:px-5"
          style={{ minHeight: '24rem', maxHeight: 'min(62vh, 42rem)' }}
        >
          {messages.length === 0 ? (
            <EmptyState mode={mode} onPick={(text) => { void send(text) }} />
          ) : (
            messages.map((message, index) => (
              <MessageBubble
                key={index}
                message={message}
                mode={mode}
                streaming={busy && index === lastIndex && message.role === 'assistant'}
                onAction={onAction}
              />
            ))
          )}
        </div>

        <div className="border-t border-border bg-card p-3">
          <div className="flex items-end gap-2">
            <textarea
              data-testid="assistant-input"
              rows={1}
              placeholder={mode === 'openui' ? '描述你想要的界面，例如「做一个本周学习看板」…' : '问点什么…'}
              value={input}
              disabled={busy}
              onChange={(event) => { setInput(event.target.value) }}
              onKeyDown={(event) => {
                if (event.key === 'Enter' && !event.shiftKey) {
                  event.preventDefault()
                  void send(input)
                }
              }}
              className="border-border bg-background text-foreground placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-ring/30 max-h-40 min-h-11 flex-1 resize-none rounded-xl border px-3.5 py-2.5 text-sm leading-6 outline-none focus-visible:ring-2 disabled:opacity-60"
            />
            <Button
              data-testid="assistant-send"
              disabled={busy || input.trim() === ''}
              onClick={() => { void send(input) }}
              className="h-11 shrink-0 gap-1.5"
            >
              <Send className="size-4" />
              发送
            </Button>
          </div>
          <p className="text-muted-foreground mt-1.5 px-1 text-xs">
            Enter 发送 · Shift+Enter 换行 · 切换模式会开始一段新对话
          </p>
        </div>
      </Card>

      {error === null ? null : (
        <Alert variant="destructive" className="mt-4">
          <AlertTitle>没成功</AlertTitle>
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
    </AppShell>
  )
}

function EmptyState({ mode, onPick }: { mode: Mode; onPick: (text: string) => void }) {
  if (mode === 'chat') {
    return (
      <div className="flex flex-col items-start gap-2 py-8">
        <p className="text-muted-foreground text-sm">直接提问即可，助手会用文字回答。</p>
      </div>
    )
  }
  return (
    <div className="flex flex-col items-start gap-3 py-6">
      <div className="text-foreground flex items-center gap-2 text-sm font-medium">
        <Sparkles className="text-primary size-4" />
        试着让它生成一个界面：
      </div>
      <div className="flex flex-wrap gap-2">
        {OPENUI_SUGGESTIONS.map((text) => (
          <Button key={text} variant="outline" size="sm" onClick={() => { onPick(text) }}>
            {text}
          </Button>
        ))}
      </div>
    </div>
  )
}

function MessageBubble({
  message,
  mode,
  streaming,
  onAction,
}: {
  message: Message
  mode: Mode
  streaming: boolean
  onAction: (event: unknown) => void
}) {
  if (message.role === 'user') {
    return (
      <article className="flex items-start justify-end gap-3">
        <div className="bg-primary text-primary-foreground max-w-[85%] min-w-0 rounded-2xl rounded-tr-md px-4 py-2.5 text-sm leading-relaxed whitespace-pre-wrap">
          {message.content}
        </div>
        <span className="bg-muted text-muted-foreground flex size-8 shrink-0 items-center justify-center rounded-full">
          <User className="size-4" />
        </span>
      </article>
    )
  }

  const showOpenUi = mode === 'openui'
  // 界面模式下若是"增量补丁"，实时渲染「上一版 + 本轮补丁」的合并结果，
  // 这样流式过程中用户看到的是连贯的完整界面，而不是孤立的几行补丁。
  const program = showOpenUi
    ? message.base !== undefined && message.base !== ''
      ? mergeOpenUi(message.base, stripFences(message.content))
      : stripFences(message.content)
    : ''
  return (
    <article className="flex items-start gap-3">
      <span className="from-primary to-primary/75 text-primary-foreground flex size-8 shrink-0 items-center justify-center rounded-full bg-gradient-to-br">
        <Bot className="size-4" />
      </span>
      <div className="min-w-0 max-w-[90%] flex-1">
        <p className="text-muted-foreground mb-1 text-xs">助手</p>
        {showOpenUi ? (
          <div
            data-testid="assistant-line-openui"
            className="border-border bg-card rounded-2xl rounded-tl-md border px-4 py-3"
          >
            {message.content.trim() === '' && streaming ? (
              <Spinner className="text-muted-foreground size-4" />
            ) : (
              <GenUiRenderer
                response={program}
                isStreaming={streaming}
                onAction={onAction}
                onError={() => { /* 解析错误由组件内部兜底渲染，不打断对话 */ }}
              />
            )}
          </div>
        ) : (
          <div className="bg-muted rounded-2xl rounded-tl-md px-4 py-2.5 text-sm leading-relaxed">
            {message.content.trim() === '' && streaming ? (
              <Spinner className="text-muted-foreground size-4" />
            ) : (
              <Markdown markdown={message.content} streaming={streaming} />
            )}
          </div>
        )}
      </div>
    </article>
  )
}
