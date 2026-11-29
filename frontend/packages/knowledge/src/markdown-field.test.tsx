import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { afterEach, describe, expect, it } from 'vitest'

import { MarkdownField } from './markdown-field'

function Harness({ onUpload }: { onUpload?: (file: File) => Promise<{ url: string; name: string }> }) {
  const [value, setValue] = useState('')
  return (
    <MarkdownField
      value={value}
      onChange={setValue}
      testIdPrefix="md-test"
      onUpload={onUpload}
    />
  )
}

afterEach(() => cleanup())

describe('MarkdownField', () => {
  it('toolbar inserts markdown at the current cursor', () => {
    render(<Harness />)

    fireEvent.click(screen.getByTestId('md-test-toolbar-heading'))

    expect((screen.getByTestId('md-test-body') as HTMLTextAreaElement).value).toBe('## ')
  })

  it('renders upload affordance only when onUpload is provided', () => {
    const { rerender } = render(<Harness />)
    expect(screen.queryByText('可粘贴/拖入图片或 PDF')).toBeNull()

    rerender(<Harness onUpload={async () => ({ url: '/x.png', name: 'x.png' })} />)
    expect(screen.getByText('可粘贴/拖入图片或 PDF')).toBeTruthy()
  })

  it('upload failure keeps the body unchanged', async () => {
    render(<Harness onUpload={async () => Promise.reject(new Error('upload failed'))} />)
    const body = screen.getByTestId('md-test-body') as HTMLTextAreaElement
    fireEvent.change(body, { target: { value: '原正文' } })
    fireEvent.drop(body, {
      dataTransfer: { files: [new File(['x'], 'x.png', { type: 'image/png' })] },
    })

    expect(await screen.findByTestId('md-test-upload-error')).toBeTruthy()
    expect(body.value).toBe('原正文')
  })

  /**
   * 受控值还没回流时选斜杠命令，不能吞掉光标处的真实字符。
   *
   * <p>用"onChange 不改 state"的受控组件精确复刻那个时序：`/` 已通过 onChange 报给父层，
   * 但父层的新值还没回流到本次渲染的 `value`，所以 `value` 里并没有那个 `/`。
   * 旧实现在这里无条件切 `at + 1`，`abc` 会变成 `# bc`。
   */
  it('slash command does not eat a real character when the controlled value lags', () => {
    const seen: string[] = []
    render(
      <MarkdownField
        value="abc"
        onChange={(next) => seen.push(next)}
        testIdPrefix="md-test"
        slashCommands
      />,
    )
    const body = screen.getByTestId('md-test-body') as HTMLTextAreaElement
    body.setSelectionRange(0, 0)

    fireEvent.keyDown(body, { key: '/' })
    expect(seen.at(-1)).toBe('/abc')

    fireEvent.click(screen.getByRole('option', { name: '一级标题' }))
    expect(seen.at(-1)).toBe('# abc')
  })
})
