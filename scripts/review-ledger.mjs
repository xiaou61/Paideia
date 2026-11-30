#!/usr/bin/env node
/**
 * 代码审查台账：把 .agent/reviews/ 里一篇篇的发现，汇成"哪些根因在反复出现"的一张表。
 *
 * 为什么需要：仓库已经攒了 12 份审查报告、上千条发现，但它们是**按审查批次**归档的——
 * 只能回答"11 月 29 日那轮发现了什么"，回答不了"同一类问题出现过几次、改的到底是新问题
 * 还是老问题换了个文件"。缺这一层，每次审查都在重新发现同一件事，然后各修一遍。
 * 已知的重复样本（拆箱 NPE 至少 4 条、DATETIME(6) 破坏 DATETIME(3) 约定、Redis 陈旧窗口、
 * URI.getHost() 空串）就是靠人工翻才看见的。
 *
 * 这个脚本做三件事：
 *   1. 解析所有报告的发现（**三种历史格式都认**，见下面三个 parser）；
 *   2. 按**根因**归类，统计每类次数，并识别跨报告的"复发"（同一条发现换批次又来一次）；
 *   3. 对出现 ≥3 次的根因给"升格"建议——这类问题不该靠下一次审查再抓一遍，应该变成
 *      类型约束、ArchUnit 规则或一条写进文档的约定。
 *
 * 用法：
 *   node scripts/review-ledger.mjs                 # 解析 → 写 .agent/reviews/ledger.json + LEDGER.md
 *   node scripts/review-ledger.mjs --stats         # 额外打印每份报告的解析条数（查解析缺口）
 *   node scripts/review-ledger.mjs --unclassified 30   # 打印 N 条未归类的正文，用来补规则
 *   node scripts/review-ledger.mjs --dry-run       # 只打印，不写文件
 *   node scripts/review-ledger.mjs --top 20        # 表里列前 20 类根因
 *   node scripts/review-ledger.mjs --promote 3     # 升格门槛（默认 3 次）
 *
 * 退出码：0 正常；2 用法/IO 错误。解析缺口只报告不失败——它是台账的已知限度，不是门禁。
 */

import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import process from 'node:process'

const ROOT = path.resolve(import.meta.dirname, '..')

/**
 * 根因规则表。**顺序有意义**：先匹配到的算主因——一条发现常常同时沾几类（比如"缓存陈旧
 * 导致外键 500"），把它归到更靠前、更接近真正病根的那一类。这张表是给人类读的，不是分类学：
 * 宁可粗一点，只要能指导"下一次该怎么防"。
 */
const ROOT_CAUSES = [
  // 这七类是第一轮跑完 --unclassified 之后补的：pom/package.json 的版本与工具链、跨端重复实现、
  // 硬编码、不安全的默认值、被吞掉的失败、测试库生命周期、全局响应包装。
  {
    id: 'build-hygiene',
    label: '构建与依赖卫生（版本漂移、重复声明、工具链未声明）',
    patterns: [
      /SNAPSHOT/,
      /dependencyManagement|spring-boot-dependencies|父 POM|父工程/,
      /重复声明|duplicate declaration/,
      /devDependencies|未声明 typescript|\btsc\b/,
      /依赖.{0,6}版本|硬编码.{0,4}版本/,
    ],
    upgrade:
      '版本只有一处可写：Boot BOM 管理的依赖不写版本、子模块继承父 POM；脚本调用的工具（tsc 等）必须在本包 devDependencies 声明。' +
      '再加一条 CI 检查把"靠 hoisting 才能跑"变成构建失败（Maven 的 duplicate/版本警告升级为失败；前端用 syncpack 之类比对工作区版本）。',
  },
  {
    id: 'session-flow',
    label: '会话状态机与副作用时机（占位实现、过早 clear、副作用过宽）',
    patterns: [/onNeedsLogin|signed-out|会话失效|登录态|refresh token|refresh 初始|先 clear|主动登出|误触发/],
    upgrade:
      '会话状态只用一个显式状态机表达（未知/已登录/已失效/主动登出），"失效"与"登出"必须是两个不同事件；' +
      '占位实现（恒返回 false 的 refresh）要以类型或注释标注"未接入前行为"，并配一条用例固定它。',
  },
  {
    id: 'a11y',
    label: '无障碍与语义（aria 关联、焦点、点击目标）',
    patterns: [/aria-|无障碍|屏幕阅读器|焦点|键盘可达|role="alert"|点击目标|对比度/],
    upgrade:
      '表单错误必须与字段建立关联（aria-invalid + aria-describedby），这条写成 UI 包的约定并由 lint 规则（eslint-plugin-jsx-a11y）兜住；' +
      '页面级体检（H1、标题阶梯、点击目标 ≥24px）按 docs 里的实测清单逐条销账，别每次重做一遍判断。',
  },
  {
    id: 'http-client',
    label: 'HTTP 客户端语义（头覆盖、this 绑定、异常穿透、编码）',
    patterns: [/headers|Content-Type|Accept 头|Illegal invocation|atob|JSON\.parse|fetch 会 reject|fetch 的 TypeError/],
    upgrade:
      '只有一个 fetch 入口：头合并、this 绑定、网络异常到 ApiError 的转换、响应解码都在那一处做完，调用方只处理 ApiError；' +
      '这几条各配一条单测（Request 对象 + init.headers、globalThis.fetch 解构、非 2xx 与网络中断）。',
  },
  {
    id: 'input-robustness',
    label: '畸形输入让进程直接炸（URL/编码/路径解码不包裹）',
    patterns: [/URIError|decodeURIComponent|畸形|EISDIR|没有 try\/catch|未被捕获|会在回调里抛/],
    upgrade:
      '凡是"外部来的字符串"（URL、路径、百分号编码）先落到一个总入口做解析，解析失败返回 400/404 而不是抛；' +
      '兜底逻辑不允许把资源缺失伪装成 200 HTML（MIME 不符会让症状更难定位）。',
  },
  {
    id: 'type-safety',
    label: '类型被 any 绕过（索引签名、类型别名重复定义）',
    patterns: [/\bany\b|索引签名|ImportMetaEnv|类型.*重复|真值来源/],
    upgrade:
      '环境变量用显式 interface 收口（declare 一个 ImportMetaEnv），跨包共享的联合类型只允许有一个定义处（core 导出、其他包 re-export），' +
      '再加一条 tsconfig/eslint 的 no-explicit-any 约束。',
  },
  {
    id: 'duplication',
    label: '重复实现（同一段逻辑在两处逐行复制）',
    patterns: [/逐行重复|几乎逐行|重复实现|复制粘贴|两处同步|同步修改|重复的.{0,6}逻辑|抽成.{0,6}工厂|重复定义|四处拷贝|高度重复/],
    upgrade:
      '同一职责只能有一个实现：出现第二份就抽工厂或共享包（app 与 admin 的 auth 接线已经抽过一次，' +
      '说明"复制一份"是本仓库的默认惯性）；再用一条 import 边界测试挡住跨端复制。',
  },
  {
    id: 'hardcoded-config',
    label: '硬编码与配置漂移（地址/端口/阈值写死在源码里）',
    patterns: [/硬编码|写死|固定在源码|端口.{0,4}重复|magic number/],
    upgrade:
      '可部署参数一律走配置：源码里只允许出现本地默认值，并且默认值集中在一个常量文件里，供 dev server 与构建共用。',
  },
  {
    id: 'security-default',
    label: '不安全的默认值（敏感信息进日志、缺安全响应头、默认放行）',
    patterns: [/明文|密钥|签名密钥|CSP|安全响应头|默认放行|降级为|泄露|限流|rate limit/],
    upgrade:
      '默认值必须是安全的那一侧：敏感 record/POJO 覆写 toString；缺关键配置时启动失败，而不是降级成"把验证码打进日志"；' +
      'CSP 这类响应头由部署层统一注入并写进部署脚本，不指望每个 index.html 都记得写。',
  },
  {
    id: 'silent-failure',
    label: '失败被静默吞掉（空实现、忽略返回值、没有任何提示）',
    patterns: [/忽略返回值|空实现|吞掉|静默|无声|没有任何提示|无反馈/],
    upgrade:
      '约定：catch 块与空实现里必须写一句"为什么可以忽略"，写不出来就是缺陷；fetch 层的会话失效信号要么被处理，要么显式抛出。',
  },
  {
    id: 'test-infra',
    label: '测试基础设施（库状态、种子、乱序迁移、flaky）',
    patterns: [/playwright|测试库|种子|flaky|out-of-order|重新建库|会累积|测试环境/],
    upgrade:
      '测试库的生命周期必须由脚本负责（本机派生独占库、远程库串行），不靠"跑之前手动清"；' +
      'out-of-order 与忽略 future/missing 只能是本地开关，CI 里关掉，否则迁移漂移永远发现不了。',
  },
  {
    id: 'api-contract',
    label: '接口契约与响应包装（全局包装误伤、前缀判断过宽）',
    patterns: [/ResponseBodyAdvice|响应包装|全局包装|包装|序列化|supports\b/],
    upgrade:
      '全局切面只按显式标注生效（注解或返回类型白名单），不做前缀猜测；契约测试补一条"文件下载不被包装"的用例。',
  },
  {
    id: 'nullable-unboxing',
    label: '可空值被当非空用（拆箱 NPE / 空串 vs null）',
    patterns: [/拆箱|NullPointerException|NPE\b/, /getHost\(\)/, /可能返回空字符串/, /为 null|null 判断|判空/],
    upgrade:
      '把"可空"写进类型：**外键与可选字段一律用包装类型**（Long 而非 long），查询结果到 DTO 的映射禁止隐式拆箱；' +
      '再加一条 ArchUnit/Checkstyle 规则拦住 primitive 的 nullable 字段。迁移侧对必须存在的列显式 NOT NULL。',
  },
  {
    id: 'time-precision',
    label: '时间精度与时区不一致（DATETIME(3)/(6)、UTC 约定）',
    patterns: [/DATETIME\(/, /时区|UTC_|connectionTimeZone/, /时间精度|时间戳/],
    upgrade:
      '时间列统一 DATETIME(3)，写入统一 UTC_TIMESTAMP(3)：**这条已经写在约定里，缺的是一条能自动发现的检查**' +
      '（一个扫 db/migration 的脚本，或 MigrationXxxTest 里加一条断言），否则第 4 次还会发生。',
  },
  {
    id: 'cache-staleness',
    label: '缓存陈旧窗口（TTL 内的快照被当成事实）',
    patterns: [/缓存|TTL|陈旧|快照|Redis/],
    upgrade:
      '缓存只允许用于"展示可容忍旧值"的地方；**任何写路径上的前置校验不得只读缓存**' +
      '（要么读库，要么对最终写入的约束冲突做捕获与转换）。',
  },
  {
    id: 'fk-cascade',
    label: '外键与级联删除的边界',
    patterns: [/外键|级联|CASCADE|ON DELETE/],
    upgrade: '把"删谁带走谁"画进 docs/architecture 的表关系图（可脚本生成），并在集成测试里按删除入口逐条验证。',
  },
  {
    id: 'transaction',
    label: '事务边界与回滚',
    patterns: [/事务|@Transactional|回滚|rollback/],
    upgrade: '约定：跨聚合的写操作显式声明传播行为；测试里断言"失败后没有任何残留行"。',
  },
  {
    id: 'idempotency',
    label: '幂等与重复处理',
    patterns: [/幂等|重复入库|重放|Duplicate|唯一键|重复创建/],
    upgrade: '凡是"重试/回收/补抓"的路径，先把幂等键落到库（唯一索引兜底），再谈业务逻辑。',
  },
  {
    id: 'authorization',
    label: '授权与隔离（越权、令牌隔离、访问级别声明）',
    patterns: [/越权|授权|权限|访问级别|白名单|allowlist|令牌隔离|按用户隔离/],
    upgrade: 'AuthorizationIsolationTest 已经在挡这一类；新增端点必须同时补 401/403 用例，这条写进 PR 模板。',
  },
  {
    id: 'validation',
    label: '输入校验与边界条件',
    patterns: [/校验|上限|长度|超长|边界|空集合|空数组|非法输入/],
    upgrade: '把上限常量集中到一处（而不是散在 if 里），并对"正好等于上限/上限+1"各写一条测试。',
  },
  {
    id: 'concurrency',
    label: '并发与竞态（覆盖写、检查后再写）',
    patterns: [/并发|竞态|竞争|race|覆盖写|lost update|先查后写/],
    upgrade: '先查后写的模式一律改成条件更新（UPDATE ... WHERE 版本/状态）或加行锁，并在测试里并发跑两次。',
  },
  {
    id: 'doc-drift',
    label: '注释与实现漂移（文档说 A、代码做 B）',
    patterns: [/注释|Javadoc|文档|README|描述仍|口径/, /已改为|不再走|与.*相互矛盾/],
    upgrade: '注释里出现的数字与阈值（超时秒数、上限、TTL）改成引用常量而不是抄写，抄写的那份一定会过期。',
  },
  {
    id: 'test-gap',
    label: '测试缺口（改了但没测、或只测了 happy path）',
    patterns: [/缺测试|未覆盖|没有测试|无测试|只测|建议补.*测试/],
    upgrade: '按"改动点 ↔ 断言"配对检查：改了一个分支就要有一条能让它变红的用例；集成模块里尤其如此。',
  },
  {
    id: 'perf',
    label: '性能与查询模式（N+1、循环内 IO、全表扫）',
    patterns: [/N\+1|循环内|性能|慢查询|全表扫|一次查完/],
    upgrade: '列表接口默认假设"分页 + 批量取关联"，在 Mapper 层用测试断言 SQL 条数（而不是只看耗时）。',
  },
  {
    id: 'frontend-state',
    label: '前端状态与渲染（依赖数组、竞态、重渲染）',
    patterns: [/useEffect|useState|依赖数组|重渲染|stale closure|渲染/],
    upgrade: '取数一律走统一的 hook（含取消与竞态保护），页面组件里不再直接拼请求。',
  },
  {
    id: 'error-mapping',
    label: '错误转换（技术异常直接冒成 500）',
    patterns: [/转成用户可读|业务错误|500|错误码|异常映射|用户可读/],
    upgrade: '约定：领域异常 → 用户可读错误必须在一处集中映射；任何"点了没反应/一直失败"的路径都要有可读文案。',
  },
  {
    id: 'resource',
    label: '资源与生命周期（未关闭、未回收、占位未实现）',
    patterns: [/泄露|未关闭|超时回收|回收|未实现|占位/],
    upgrade: '凡是有"领取/回收"语义的任务，把 attempts 与 claim 信息带进日志，否则排查时只能另查库。',
  },
  {
    id: 'unused-cleanup',
    label: '死代码与无用痕迹（未使用 import/变量/重复 testid）',
    patterns: [/未使用|unused|重复.*testid|冗余|残留|可以删除|是否仍需保留/],
    upgrade: '这类交给工具而不是人：ESLint 的 no-unused-vars 与一条重复 testid 的扫描脚本（e2e 里同名 testid 会让选择器取错元素）。',
  },
  {
    id: 'schema-consistency',
    label: '同一概念在多处不一致（字段名/schema/键名）',
    patterns: [/schema 不一致|字段名|键名|两处.*不同|统一为|命名不一致/],
    upgrade: '同一概念只能有一个权威定义：生成脚本产出的 schema 是唯一来源，手写的证据文件必须由脚本生成而不是手抄。',
  },
  {
    id: 'data-consistency',
    label: '计数与状态结算不一致（少算、漏账、口径不一)',
    patterns: [/计数|结算|漏账|少算|统计不一致|口径不一致/],
    upgrade: '凡是"计数"必须由一个地方算：写入时结算而不是查询时倒推，并用测试固定"失败也计数/成功也计数"的对称性。',
  },
]

const SEVERITY_ORDER = ['critical', 'high', 'medium', 'low', 'info']
const SEVERITY_ALIASES = {
  critical: 'critical',
  high: 'high',
  medium: 'medium',
  low: 'low',
  info: 'info',
  严重: 'critical',
}

function parseArgs(argv) {
  const options = { dir: '.agent/reviews', top: 12, promote: 3, dryRun: false, stats: false, unclassified: 0 }
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i]
    if (arg === '--dir') options.dir = argv[++i]
    else if (arg === '--top') options.top = Number(argv[++i])
    else if (arg === '--promote') options.promote = Number(argv[++i])
    else if (arg === '--unclassified') options.unclassified = Number(argv[++i])
    else if (arg === '--dry-run') options.dryRun = true
    else if (arg === '--stats') options.stats = true
    else if (arg === '--help' || arg === '-h') {
      console.log(
        '用法：node scripts/review-ledger.mjs [--dir .agent/reviews] [--top 12] [--promote 3] [--stats] [--unclassified N] [--dry-run]',
      )
      process.exit(0)
    } else {
      console.error(`未知参数：${arg}`)
      process.exit(2)
    }
  }
  return options
}

function classify(text) {
  for (const cause of ROOT_CAUSES) {
    if (cause.patterns.some((re) => re.test(text))) return cause
  }
  return null
}

const normalizeSeverity = (raw) => SEVERITY_ALIASES[String(raw).trim().toLowerCase()] ?? String(raw).trim().toLowerCase()

/** 位置字符串 `path : 115` / `` `path:115` `` → { path, start, end } */
function parseLocation(raw) {
  const text = String(raw).replaceAll('`', '').trim()
  const match = text.match(/^(.+?)\s*:\s*(\d+)(?:\s*-\s*(\d+))?$/)
  if (!match) return { path: text, start: 0, end: 0 }
  return { path: match[1].trim(), start: Number(match[2]), end: Number(match[3] ?? match[2]) }
}

/**
 * 格式一（2026-11-15 起）：`─── path:start-end ───` + `[category · severity] 正文`
 */
function parseAnchored(raw) {
  const findings = []
  const anchors = [...raw.matchAll(/^───\s+(.+?):(\d+)-(\d+)\s+───\s*$/gm)].map((m) => ({
    path: m[1].trim(),
    start: Number(m[2]),
    end: Number(m[3]),
    index: m.index,
    length: m[0].length,
  }))

  for (const [i, anchor] of anchors.entries()) {
    const next = anchors[i + 1]?.index ?? raw.length
    const body = raw.slice(anchor.index + anchor.length, next).trim()
    if (!body) continue
    const lines = body.split('\n')
    const headerIndex = lines.findIndex((line) => /^\[[\w-]+\s*·\s*[\w-]+\]/.test(line.trim()))
    if (headerIndex === -1) continue
    const header = lines[headerIndex].trim().match(/^\[([\w-]+)\s*·\s*([\w-]+)\]\s*(.*)$/)

    // 正文：header 之后到第一个代码围栏或 diff 行为止——那些是补丁，不是描述。
    const messageLines = []
    for (const line of lines.slice(headerIndex)) {
      if (/^```/.test(line.trim())) break
      if (/^[+-]\s{2,}/.test(line)) break
      messageLines.push(line.trim())
    }
    findings.push({
      path: anchor.path,
      start: anchor.start,
      end: anchor.end,
      category: header[1],
      severity: normalizeSeverity(header[2]),
      message: `${header[3]} ${messageLines.slice(1).join(' ')}`.replace(/\s+/g, ' ').trim(),
      format: 'anchored',
    })
  }
  return findings
}

/**
 * 格式二（2026-11-03 那份）：`## 逐条` 下的 markdown 表 `| # | 严重度 | 文件:行 | 摘要 |`
 */
function parseTable(raw) {
  const start = raw.search(/^##\s*逐条/m)
  if (start === -1) return []
  const findings = []
  for (const line of raw.slice(start).split('\n')) {
    if (!line.startsWith('|')) continue
    const cells = line.split('|').map((cell) => cell.trim())
    // | # | 严重度 | 位置 | 摘要 | → split 后首位与末位是空串
    if (cells.length < 5) continue
    if (!/^\d+$/.test(cells[1])) continue
    const severity = normalizeSeverity(cells[2])
    if (!SEVERITY_ORDER.includes(severity)) continue
    const location = parseLocation(cells[3])
    const message = cells.slice(4, -1).join(' ').trim()
    findings.push({
      path: location.path,
      start: location.start,
      end: location.end,
      category: 'unknown',
      severity,
      message,
      format: 'table',
    })
  }
  return findings
}

/**
 * 格式三（2026-10 各份）：`### \`path\`` 分节 + `- **severity/category L12** 正文`
 */
function parseSections(raw) {
  const findings = []
  let currentPath = null
  let pending = null
  const flush = () => {
    if (pending && pending.message.trim()) findings.push({ ...pending, message: pending.message.replace(/\s+/g, ' ').trim() })
    pending = null
  }

  for (const line of raw.split('\n')) {
    const section = line.match(/^###\s+`([^`]+)`\s*$/)
    if (section) {
      flush()
      currentPath = section[1].trim()
      continue
    }
    if (/^##\s/.test(line)) {
      flush()
      currentPath = null
      continue
    }
    const item = line.match(/^-\s+\*\*([\w-]+)\/([\w-]+)\s+L(\d+)(?:-L?(\d+))?\*\*\s*(.*)$/)
    if (item && currentPath) {
      flush()
      pending = {
        path: currentPath,
        start: Number(item[3]),
        end: Number(item[4] ?? item[3]),
        category: item[2],
        severity: normalizeSeverity(item[1]),
        message: item[5],
        format: 'sections',
      }
      continue
    }
    // 续行：缩进段落接到上一条发现上。
    if (pending && line.trim() && !line.startsWith('- ')) pending.message += ` ${line.trim()}`
    else if (pending && line.startsWith('- ')) flush()
  }
  flush()
  return findings
}

function parseReport(file) {
  // 必须先把 CRLF 归一化：2026-10-18 与 2026-11-02 两份报告是 \r\n 行尾，
  // 不归一化时所有以 $ 结尾的正则全部匹配不上，两份共 578 条发现会被静默解析成 0 条。
  const raw = fs.readFileSync(file, 'utf8').replaceAll('\r\n', '\n')
  let findings = parseAnchored(raw)
  let format = 'anchored'
  if (findings.length === 0) {
    findings = parseTable(raw)
    format = 'table'
  }
  if (findings.length === 0) {
    findings = parseSections(raw)
    format = 'sections'
  }

  // 报告里"占位（下发失败，跳过）"这类行留了位置但没有内容，不该进台账计数。
  const placeholders = findings.filter((f) => /^占位|下发失败/.test(f.message)).length
  findings = findings
    .filter((f) => !/^占位|下发失败/.test(f.message))
    .map((f) => {
      const cause = classify(`${f.message} ${f.path}`)
      return {
        ...f,
        rootCause: cause?.id ?? null,
        rootCauseLabel: cause?.label ?? '未归类',
        // 同一条发现跨批次复用：路径 + 归一化正文前缀。行号故意不进 key（改几行代码就会漂）。
        key: crypto
          .createHash('sha1')
          .update(`${f.path}|${f.message.replace(/\d+/g, '#').slice(0, 120)}`)
          .digest('hex')
          .slice(0, 12),
      }
    })

  // 报告头声明的条数（新格式有），或 YAML frontmatter 里的 comments 计数（老格式有）。
  const declared =
    raw.match(/(\d+)\s+finding\(s\)/)?.[1] ?? raw.match(/^comments:\s*(\d+)\s*$/m)?.[1] ?? null
  return { findings, placeholders, declared: declared ? Number(declared) : null, format, bytes: Buffer.byteLength(raw) }
}

function pad(text, width) {
  const wide = [...String(text)].reduce((sum, ch) => sum + (/[\u4e00-\u9fff\uff00-\uffef]/.test(ch) ? 2 : 1), 0)
  return String(text) + ' '.repeat(Math.max(0, width - wide))
}

function main() {
  const options = parseArgs(process.argv.slice(2))
  const dir = path.join(ROOT, options.dir)
  if (!fs.existsSync(dir)) {
    console.error(`[ledger] 找不到目录：${options.dir}`)
    process.exit(2)
  }

  const reports = fs
    .readdirSync(dir)
    .filter((name) => name.endsWith('.md') && name !== 'LEDGER.md')
    .sort()

  const all = []
  const perReview = []
  for (const name of reports) {
    const { findings, placeholders, declared, format, bytes } = parseReport(path.join(dir, name))
    const review = name.replace(/\.md$/, '')
    all.push(...findings.map((f) => ({ ...f, review })))
    perReview.push({ review, findings: findings.length, placeholders, declared, format, bytes })
  }

  const bySeverity = {}
  for (const f of all) bySeverity[f.severity] = (bySeverity[f.severity] ?? 0) + 1

  const byCause = new Map()
  for (const f of all) {
    const entry = byCause.get(f.rootCauseLabel) ?? {
      label: f.rootCauseLabel,
      id: f.rootCause,
      count: 0,
      reviews: new Set(),
      severities: {},
      samples: [],
    }
    entry.count += 1
    entry.reviews.add(f.review)
    entry.severities[f.severity] = (entry.severities[f.severity] ?? 0) + 1
    if (entry.samples.length < 3) entry.samples.push(`${f.path}:${f.start}`)
    byCause.set(f.rootCauseLabel, entry)
  }
  const causes = [...byCause.values()].sort((a, b) => b.count - a.count)

  const keyMap = new Map()
  for (const f of all) {
    const entry = keyMap.get(f.key) ?? { key: f.key, reviews: new Set(), finding: f }
    entry.reviews.add(f.review)
    keyMap.set(f.key, entry)
  }
  const recurring = [...keyMap.values()]
    .filter((e) => e.reviews.size >= 2)
    .sort((a, b) => b.reviews.size - a.reviews.size)

  // 未归类不参与"升格"：没有规则就没有可执行的动作，凑数会让建议变空话。
  const promote = causes.filter((c) => c.id !== null && c.count >= options.promote)

  console.log(`[ledger] 报告 ${reports.length} 份，发现 ${all.length} 条`)
  console.log(
    `[ledger] 严重度：${SEVERITY_ORDER.filter((s) => bySeverity[s]).map((s) => `${s} ${bySeverity[s]}`).join('｜') || '无'}`,
  )

  if (options.stats) {
    console.log('')
    console.log(`  ${pad('报告', 40)}${pad('格式', 10)}${pad('解析', 6)}${pad('占位', 6)}${pad('声明', 6)}大小`)
    for (const r of perReview) {
      console.log(
        `  ${pad(r.review, 40)}${pad(r.format, 10)}${pad(r.findings, 6)}${pad(r.placeholders, 6)}${pad(r.declared ?? '-', 6)}${(r.bytes / 1024).toFixed(0)}KB`,
      )
    }
  }
  // 占位行不进台账，所以要拿"解析 + 占位"跟声明数比，否则会把正常的占位当成解析缺口。
  const gaps = perReview.filter((r) => r.declared !== null && r.declared !== r.findings + r.placeholders)
  const empty = perReview.filter((r) => r.findings === 0)
  if (gaps.length > 0)
    console.log(
      `[ledger] 解析与声明不一致：${gaps.map((g) => `${g.review} 声明 ${g.declared} / 解析 ${g.findings}+占位 ${g.placeholders}`).join('；')}`,
    )
  if (empty.length > 0) console.log(`[ledger] 一条都没解析出来的报告：${empty.map((r) => r.review).join('、')}`)

  console.log('')
  console.log(`根因分布（前 ${Math.min(options.top, causes.length)} 类）：`)
  console.log(`  ${pad('次数', 6)}${pad('报告', 6)}${pad('严重度', 22)}根因`)
  for (const c of causes.slice(0, options.top)) {
    const sev = SEVERITY_ORDER.filter((s) => c.severities[s]).map((s) => `${s[0]}${c.severities[s]}`).join(' ')
    console.log(`  ${pad(c.count, 6)}${pad(c.reviews.size, 6)}${pad(sev, 22)}${c.label}`)
  }

  console.log('')
  console.log(`该升格成约束的根因（出现 ≥${options.promote} 次，共 ${promote.length} 类）：`)
  if (promote.length === 0) {
    console.log('  无。没有哪类问题重复到需要立规矩的程度。')
  } else {
    for (const c of promote) {
      const rule = ROOT_CAUSES.find((r) => r.id === c.id)
      console.log(`  · ${c.label}（${c.count} 次 / ${c.reviews.size} 份报告）`)
      if (rule) console.log(`    升格：${rule.upgrade}`)
      console.log(`    样本：${c.samples.join('、')}`)
    }
  }

  if (recurring.length > 0) {
    console.log('')
    console.log(`跨报告复发（${recurring.length} 条，同一处问题在 ≥2 份报告里又出现）：`)
    for (const entry of recurring.slice(0, options.top)) {
      console.log(`  ${entry.reviews.size} 次  ${entry.finding.path}:${entry.finding.start}`)
      console.log(`        ${entry.finding.message.slice(0, 110)}`)
    }
  }

  if (options.unclassified > 0) {
    const items = all.filter((f) => f.rootCause === null).slice(0, options.unclassified)
    console.log('')
    console.log(`未归类样本（${items.length} 条，看完决定要不要给 ROOT_CAUSES 补规则）：`)
    for (const f of items) console.log(`  [${f.severity}] ${f.path}:${f.start} — ${f.message.slice(0, 140)}`)
  }

  if (options.dryRun) {
    console.log('')
    console.log('[ledger] --dry-run：不写文件。')
    return
  }

  const ledger = {
    generatedAt: new Date().toISOString(),
    reports: perReview,
    totals: { findings: all.length, bySeverity },
    rootCauses: causes.map((c) => ({
      id: c.id,
      label: c.label,
      count: c.count,
      reviews: [...c.reviews],
      severities: c.severities,
      samples: c.samples,
    })),
    promote: promote.map((c) => ({ label: c.label, count: c.count })),
    recurring: recurring.map((e) => ({
      key: e.key,
      reviews: [...e.reviews],
      path: e.finding.path,
      line: e.finding.start,
      severity: e.finding.severity,
      message: e.finding.message,
    })),
    findings: all.map((f) => ({
      review: f.review,
      path: f.path,
      start: f.start,
      end: f.end,
      category: f.category,
      severity: f.severity,
      rootCause: f.rootCause,
      rootCauseLabel: f.rootCauseLabel,
      key: f.key,
      message: f.message,
    })),
  }
  fs.writeFileSync(path.join(dir, 'ledger.json'), `${JSON.stringify(ledger, null, 2)}\n`, 'utf8')

  const md = []
  md.push('# 代码审查台账')
  md.push('')
  md.push(
    '> 由 `node scripts/review-ledger.mjs` 从 `.agent/reviews/*.md` 汇总生成，**不要手改**；重跑即可刷新。' +
      '原始报告保持按批次归档不变，这份台账只回答一个问题：同一类根因到底出现过几次。',
  )
  md.push('')
  md.push(`生成时间：${ledger.generatedAt}｜报告 ${reports.length} 份｜发现 ${all.length} 条`)
  md.push('')
  md.push('## 根因分布')
  md.push('')
  md.push('| 次数 | 报告 | critical | high | medium | low | 根因 |')
  md.push('| ---: | ---: | ---: | ---: | ---: | ---: | --- |')
  for (const c of causes) {
    md.push(
      `| ${c.count} | ${c.reviews.size} | ${c.severities.critical ?? 0} | ${c.severities.high ?? 0} | ${c.severities.medium ?? 0} | ${c.severities.low ?? 0} | ${c.label} |`,
    )
  }
  md.push('')
  md.push(`## 该升格成约束的根因（≥${options.promote} 次）`)
  md.push('')
  md.push('这些不该靠下一次审查再抓一遍——每一条都该变成类型、测试或约定。')
  md.push('')
  if (promote.length === 0) {
    md.push('无。')
  } else {
    for (const c of promote) {
      const rule = ROOT_CAUSES.find((r) => r.id === c.id)
      md.push(`### ${c.label}（${c.count} 次 / ${c.reviews.size} 份报告）`)
      md.push('')
      if (rule) md.push(`- **升格为**：${rule.upgrade}`)
      md.push(`- **样本**：${c.samples.join('、')}`)
      md.push('')
    }
  }
  md.push('## 跨报告复发')
  md.push('')
  if (recurring.length === 0) {
    md.push('无：没有同一条发现在两份报告里重复出现。')
  } else {
    md.push('| 次数 | 位置 | 严重度 | 摘要 |')
    md.push('| ---: | --- | --- | --- |')
    for (const entry of recurring) {
      md.push(
        `| ${entry.reviews.size} | \`${entry.finding.path}:${entry.finding.start}\` | ${entry.finding.severity} | ${entry.finding.message.slice(0, 80).replaceAll('|', '\\|')} |`,
      )
    }
  }
  md.push('')
  md.push('## 每份报告')
  md.push('')
  md.push('| 报告 | 格式 | 声明条数 | 解析条数 | 大小 |')
  md.push('| --- | --- | ---: | ---: | ---: |')
  for (const r of perReview) {
    md.push(`| ${r.review} | ${r.format} | ${r.declared ?? '-'} | ${r.findings} | ${(r.bytes / 1024).toFixed(0)}KB |`)
  }
  md.push('')
  fs.writeFileSync(path.join(dir, 'LEDGER.md'), `${md.join('\n')}`, 'utf8')

  console.log('')
  console.log(`[ledger] 已写出 ${options.dir}/ledger.json 与 ${options.dir}/LEDGER.md`)
}

main()
