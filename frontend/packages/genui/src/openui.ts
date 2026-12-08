import { mergeStatements } from '@openuidev/lang-core'

/**
 * 增量编辑：把模型这一轮输出的「补丁语句」合并到上一版程序上，返回完整的新程序。
 * 同名语句覆盖，旧的不可达语句会被自动回收（由 lang-core 的 mergeStatements 负责）。
 */
export function mergeOpenUi(previous: string, patch: string): string {
  if (previous.trim() === '') {
    return patch
  }
  try {
    return mergeStatements(previous, patch)
  } catch {
    // 合并失败（例如补丁本身残缺）时退回补丁本身，至少能渲染这一轮的内容。
    return patch
  }
}

const STATEMENT = /^\s*[A-Za-z_$][\w$]*\s*=\s*[A-Z]/

/**
 * 粗略判断一段文本是否是 OpenUI Lang 程序（`标识符 = 组件(...)` 形态）。
 * 用于决定「按界面渲染」还是「按 Markdown 渲染」——判断错了最坏只是渲染成纯文本。
 */
export function looksLikeOpenUi(text: string): boolean {
  for (const line of text.split('\n')) {
    const trimmed = line.trim()
    if (trimmed === '') continue
    return STATEMENT.test(trimmed)
  }
  return false
}
