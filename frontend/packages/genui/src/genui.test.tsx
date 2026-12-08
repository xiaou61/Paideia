import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import { buildPaideiaLibrary } from './components'
import { GenUiRenderer } from './renderer'
import { looksLikeOpenUi, mergeOpenUi } from './openui'

describe('looksLikeOpenUi', () => {
  it('识别 OpenUI Lang 程序', () => {
    expect(looksLikeOpenUi('root = Stack("标题", [t])\nt = Text("你好")')).toBe(true)
  })

  it('普通中文回答不算界面', () => {
    expect(looksLikeOpenUi('你好，这是一段普通回答。')).toBe(false)
  })
})

describe('mergeOpenUi', () => {
  it('没有旧程序时直接返回补丁', () => {
    const patch = 'root = Stack("A")'
    expect(mergeOpenUi('', patch)).toBe(patch)
  })

  it('同名语句被补丁覆盖', () => {
    // root 必须引用 t：mergeStatements 会回收从 root 不可达的语句
    const previous = 'root = Stack("旧标题", [t])\nt = Text("旧内容")'
    const merged = mergeOpenUi(previous, 't = Text("新内容")')
    expect(merged).toContain('新内容')
    expect(merged).not.toContain('旧内容')
  })
})

describe('组件库规格与提示词', () => {
  it('生成提示词包含根容器与关键组件签名', () => {
    const prompt = buildPaideiaLibrary().prompt({ preamble: '测试' })
    expect(prompt).toContain('Stack(')
    expect(prompt).toContain('Metric(')
    expect(prompt).toContain('root')
  })
})

describe('GenUiRenderer', () => {
  it('把 OpenUI Lang 渲染成真实组件文本', async () => {
    render(
      <GenUiRenderer
        response={'root = Stack("本周概览", [t])\nt = Text("你好，界面")'}
      />,
    )
    expect(await screen.findByText(/你好，界面/)).toBeTruthy()
  })
})
