// 内容「AI 味」打分：audit-ai-flavor.mjs（体检、出工作清单）与 check-content-human.mjs（门禁）
// 共用这一份规则，避免"体检说 7 分、门禁按另一套算成 3 分"这种两边不一致的尴尬。
//
// 分数只做排序与门槛，不是质量判决：高分表示"模板特征多且没有人味信号"，是否要改还得人看一遍；
// 负分通常是好书评/源码解读那类，别动。

export const TEMPLATE_SECTIONS = [
  ['常见误区', 3],
  ['小结', 2],
  ['这一课你要会', 2],
  ['这一关在解决什么', 2],
  ['先把结论摆出来', 2],
  ['讲解', 1],
  ['检查一下', 1],
  ['动手', 1],
  ['带走一句', 1],
]

// 人味信号：有这些说明作者真在正文里出现过，扣分。
export const HUMAN_SIGNALS = [
  [/我(第一次|当时|踩|试|遇到|以为|后来|自己|们线上|的项目)/g, 4],
  [/踩坑|踩过|翻车|白做/g, 3],
  [/实测|亲测|测过/g, 1],
]

// 硬证据：能被人当场核对的东西（文件行号、真实报错）。编不出来，所以含金量高于任何形容词。
export const EVIDENCE_SIGNALS = [
  [/\b[\w./-]+\.(ts|tsx|js|java|py|go|rs|sql|yml|yaml|toml|md):\d+/g, 3],
  [/(Exception|Error:|error TS\d+|panic:|exit status \d|Caused by:)/g, 2],
]

/**
 * 给一段 markdown 打分。
 *
 * @param {string} text 文章正文
 * @returns {{value:number, headings:number, templateHits:number, humanHits:number,
 *            evidenceHits:number, reasons:string[]}}
 */
export function scoreText(text) {
  const reasons = []
  let value = 0
  let templateHits = 0
  let humanHits = 0
  let evidenceHits = 0

  for (const [needle, points] of TEMPLATE_SECTIONS) {
    const hits = text.split(needle).length - 1
    if (hits > 0) {
      value += points
      templateHits += hits
      reasons.push(`+${points} ${needle}×${hits}`)
    }
  }
  for (const [re, points] of HUMAN_SIGNALS) {
    const hits = (text.match(re) ?? []).length
    if (hits > 0) {
      value -= points
      humanHits += hits
      reasons.push(`-${points} 人味命中${hits}`)
    }
  }
  for (const [re, points] of EVIDENCE_SIGNALS) {
    const hits = (text.match(re) ?? []).length
    if (hits > 0) {
      value -= points
      evidenceHits += hits
      reasons.push(`-${points} 硬证据${hits}`)
    }
  }

  const headings = (text.match(/^##\s+/gm) ?? []).length
  return { value, headings, templateHits, humanHits, evidenceHits, reasons }
}

/** 小节骨架：取正文里的一级/二级标题序列，用来发现"每篇都长一样"。 */
export function skeletonOf(text, limit = 6) {
  const headings = [...text.matchAll(/^#{2,3}\s+(.+)$/gm)].map((m) => m[1].trim())
  return headings.slice(0, limit).join(' / ')
}
