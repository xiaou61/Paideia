import type { JobMarketSkill } from './job-market-data'

/**
 * 把简历正文和岗位画像里的技能对上号。
 *
 * <p><b>为什么匹配规则要单独放一个文件</b>：统计那一侧（`jd-corpus/skills2.mjs`）用的是
 * 「一组别名 + 词边界」，这里必须同源。两边不一致就会冒出「榜单说有 78% 的岗位要 Java，
 * 我简历里明明写了 Java 却被判缺失」——这种自相矛盾比没有这个功能更伤信任。
 *
 * <p>别名表来自 `job-market-data.ts` 的 `skillAliases`，是生成数据时从词典复制的，
 * 不是在这里手写的。
 */

/** 纯 ASCII 的别名按词边界匹配，其余（中文、带斜杠的组合词）按子串匹配。 */
const LATIN_ALIAS = /^[a-z0-9+#.]+$/i

const escapeRegex = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

/**
 * 一段文本里有没有出现这个词。
 *
 * <p>`go` 必须靠词边界，否则 `google`、`django` 全都会命中；中文没有词边界，
 * 只能子串——所以「数据库」会命中「关系型数据库」，这是想要的行为。
 */
export function matchesAny(text: string, aliases: readonly string[]): boolean {
  for (const alias of aliases) {
    const trimmed = alias.trim()
    if (trimmed === '') {
      continue
    }
    if (LATIN_ALIAS.test(trimmed)) {
      if (new RegExp(`(?<![a-z0-9])${escapeRegex(trimmed)}(?![a-z0-9])`, 'i').test(text)) {
        return true
      }
    } else if (text.toLowerCase().includes(trimmed.toLowerCase())) {
      return true
    }
  }
  return false
}

export interface ResumeMatch {
  /** 简历里能找到的。 */
  matched: JobMarketSkill[]
  /** 简历里找不到的。 */
  missing: JobMarketSkill[]
}

/**
 * 逐个技能判断简历里有没有。
 *
 * <p>只判「有没有写」，不判「写得够不够深」——后者要模型，而模型判「他会不会」
 * 是这类产品最容易自欺的地方。页面上说的也是「简历里提到了几个」，不是「你掌握了几个」。
 */
export function matchSkills(
  text: string,
  skills: readonly JobMarketSkill[],
  aliases: Record<string, readonly string[]>,
): ResumeMatch {
  const matched: JobMarketSkill[] = []
  const missing: JobMarketSkill[] = []
  for (const skill of skills) {
    const candidates = aliases[skill.key] ?? [skill.name]
    if (matchesAny(text, candidates)) {
      matched.push(skill)
    } else {
      missing.push(skill)
    }
  }
  return { matched, missing }
}

/**
 * 把简历结构摊平成一段文本。
 *
 * <p>只看**值**不看键：`ResumeData` 的键是英文（`skillGroups`、`selfEvaluation`），
 * 拿来匹配会凭空命中；值才是用户写下的内容。结构以后加字段也不用改这里。
 */
export function collectResumeText(value: unknown): string {
  const parts: string[] = []
  const walk = (node: unknown) => {
    if (typeof node === 'string') {
      parts.push(node)
      return
    }
    if (Array.isArray(node)) {
      for (const item of node) {
        walk(item)
      }
      return
    }
    if (node !== null && typeof node === 'object') {
      for (const item of Object.values(node)) {
        walk(item)
      }
    }
  }
  walk(value)
  return parts.join('\n')
}
