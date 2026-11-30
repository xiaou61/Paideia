import { AppShell, Badge, PageHeader } from '@paideia/ui'
import { Banknote, Briefcase, CalendarClock, GraduationCap } from 'lucide-react'

import { LearnerHeader } from '../components/LearnerHeader'
import {
  JOB_MARKET,
  type JobMarketDirection,
  type JobMarketSkill,
} from '../job-market-data'

/** 比例 → 百分比文案。四舍五入到整数，小数位在这个页面上没有意义。 */
const pct = (ratio: number) => `${Math.round(ratio * 100)}%`

/**
 * 可能算不出来的比例。算不出来就显示破折号——「0%」和「没有数据」在页面上长得一样，
 * 但读者对前者的理解是「这个行业不要本科」，对后者才是「我们不知道」。
 */
const pctOrDash = (ratio: number | null) => (ratio === null ? '—' : pct(ratio))

/** 月薪中位数 → 「1.55 万」。低于 1 万的直接给元。 */
const money = (value: number | null) => {
  if (value === null) {
    return '—'
  }
  return value >= 10000 ? `${(value / 10000).toFixed(2)} 万` : `${value} 元`
}

/**
 * 岗位画像（2026-11-30）。
 *
 * <p><b>为什么是一张只读的看板</b>：这个页面的数字来自对真实招聘 JD 的统计，是「市场要什么」，
 * 而不是「你缺什么」——后者要拿简历比对，属于另一个功能。把两者混在一页会让人以为这些百分比
 * 是照着他在算。所以这里不提供任何输入：没有上传、没有生成、没有按钮。
 *
 * <p><b>为什么把日期摆在页头</b>：数据是一次抓取的快照（见 `job-market-data.ts`）。不写日期，
 * 读者会把它当成实时值，然后在半年后拿它做决定。
 *
 * <p><b>为什么要把来源写出来</b>：语料来自两个站，口径不一样——一个有薪资和学历字段、
 * 正文分「职责 / 要求」两段，另一个只有一个正文字段。混成一行「N 条 JD」再报百分比，
 * 读者会以为所有数字同源同准。哪个方向算不了必备率，就在那个方向上说算不了。
 */
export function JobMarketPage() {
  const { directions, sharedSkills, pendingDirections, postings, fetchedAt, sources } = JOB_MARKET
  /** 各方向覆盖的城市不一样（后端没抓到成都、数据只覆盖 4 城），页头要的是并集而不是第一个方向。 */
  const cities = [...new Set(directions.flatMap((item) => item.cities))]

  return (
    <AppShell title="Paideia" actions={<LearnerHeader />} wide>
      <PageHeader
        title="岗位画像"
        description={`${postings} 条真实招聘 JD 算出来的需求断面：哪些技能被点名、薪水落在哪、什么学历与经验是门槛。数字是 ${fetchedAt} 抓取那一天的截面，不是实时值。`}
      />

      {/*
        概览条。四个数各自回答「样本够不够信」的一个方面，没有一个是装饰：
        条数决定结论稳不稳，方向与城市决定结论适用于谁，日期决定它有多旧。
      */}
      <dl className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4" data-testid="job-market-overview">
        <Stat icon={<Briefcase />} label="JD 条数" value={`${postings}`} hint={directions.map((item) => `${item.name} ${item.postings}`).join(' · ')} />
        <Stat icon={<GraduationCap />} label="覆盖方向" value={`${directions.length} 个`} hint={directions.map((item) => item.name).join(' / ')} />
        <Stat icon={<CalendarClock />} label="覆盖城市" value={`${cities.length} 座`} hint={cities.join(' / ')} />
        <Stat icon={<Banknote />} label="抓取日期" value={fetchedAt} hint="快照，不随后续招聘变动更新" />
      </dl>

      {/* 来源单独一行：两个站的口径不同，混进上面四个数里就没人看得见了。 */}
      <p className="text-muted-foreground mt-3 text-xs leading-6" data-testid="job-market-sources">
        语料来源：
        {sources.map((source, index) => (
          <span key={source.name}>
            {index > 0 ? ' · ' : ''}
            {source.name} {source.postings} 条
          </span>
        ))}
        。两个站能提供的字段不一样，缺字段的统计方式在各方向卡片上单独说明。
      </p>

      <div className="mt-6 grid gap-4 lg:grid-cols-2">
        {directions.map((direction) => (
          <DirectionCard key={direction.key} direction={direction} />
        ))}
      </div>

      {/*
        跨方向共用技能。这一块的价值在于「学一次两边都算数」——单独看任一方向的榜单看不出来。
      */}
      <section
        className="border-border bg-card mt-6 rounded-xl border p-5"
        data-testid="job-market-shared"
      >
        <h2 className="text-base font-semibold">多个方向都点名的技能</h2>
        <p className="text-muted-foreground mt-1 text-sm leading-6">
          在多个方向的 JD 里都被点名的技能。还在犹豫选哪个方向的话，先把这些学了，换方向时不算白学。
        </p>
        <ul className="mt-4 flex flex-wrap gap-2">
          {sharedSkills.map((skill) => (
            <li key={skill.key}>
              <Badge variant="secondary" className="gap-1.5">
                {skill.name}
                <span className="text-muted-foreground text-xs">{skill.directions} 个方向</span>
              </Badge>
            </li>
          ))}
        </ul>
      </section>

      {/*
        口径说明。这个页面上每个数字后面都跟着一个「怎么算的」问题——
        尤其「必备」与「加权」两个比例看着像同一件事，不解释就会被当成重复。
      */}
      <section
        className="border-border bg-card mt-6 rounded-xl border p-5"
        data-testid="job-market-method"
      >
        <h2 className="text-base font-semibold">这些数字是怎么算的</h2>
        <ul className="text-muted-foreground mt-3 space-y-2 text-sm leading-6">
          <li>
            <span className="text-foreground font-medium">「必备」只算硬性段落</span>
            ：职位描述里「任职要求 / 岗位要求」这类小标题下的内容。这是「不会就别投」的口径。
          </li>
          <li>
            <span className="text-foreground font-medium">「加权」把其余段落也折进来</span>
            ：加分项按 0.4、岗位职责按 0.35 折算后求平均，榜单按它排序。「被提到」比「被要求」严格程度低，
            但能看出一个技能在招聘方嘴里出现得有多频繁。
          </li>
          <li>
            <span className="text-foreground font-medium">有些方向只有「提及率」这两个字</span>
            ：腾讯招聘的公开接口只有一个正文字段，职责和要求混在一段里、没有小标题，
            分不出哪句是硬门槛。这种方向的卡片上不写「必备」，榜单按「多少比例的岗位提到」排——
            给一个算不出来的数比不给更糟。
          </li>
          <li>
            <span className="text-foreground font-medium">薪资</span>
            取的是原帖写明的月薪中位数，写「面议」的岗位不计入；能算出薪资的条数列在卡片底部。
            只有前程无忧的条目带薪资字段，所以没有薪资的方向显示「—」，不是「薪资很低」。
          </li>
          <li>
            <span className="text-foreground font-medium">学历里的「未写」</span>
            是原帖没提学历门槛，不是「不限学历」。
          </li>
          <li>
            <span className="text-foreground font-medium">技能识别靠词表</span>
            ，不是模型猜的：每个技能配一组别名（如「MySQL / 关系型数据库」），按词边界在 JD 正文里匹配。
            词表外的技术（很新的框架、公司内部工具）不会上榜。
          </li>
        </ul>
      </section>

      {/* 没抓到的方向。这是这个页面当前最大的局限，不能藏在角落。 */}
      <p className="text-muted-foreground mt-4 text-xs leading-6" data-testid="job-market-pending">
        {pendingDirections.length > 0
          ? `目前统计了 ${directions.length} 个方向。${pendingDirections.join(' / ')} 这 ${pendingDirections.length} 个方向还没抓到——招聘站点的列表接口按 IP 限流，抓完一阵要等它放开。「这里没有」不等于「市场上没有需求」。`
          : `目前统计了 ${directions.length} 个方向，覆盖了计划内的全部方向。样本量少的方向（卡片上 JD 条数低于 50）结论要打折看。`}
      </p>
    </AppShell>
  )
}

/** 概览里的一个数。 */
function Stat({
  icon,
  label,
  value,
  hint,
}: {
  icon: React.ReactNode
  label: string
  value: string
  hint: string
}) {
  return (
    <div className="border-border bg-card rounded-xl border p-4">
      <dt className="text-muted-foreground flex items-center gap-1.5 text-xs">
        <span className="[&>svg]:size-3.5">{icon}</span>
        {label}
      </dt>
      <dd className="mt-1.5 text-xl font-semibold tabular-nums">{value}</dd>
      <dd className="text-muted-foreground mt-0.5 line-clamp-1 text-xs">{hint}</dd>
    </div>
  )
}

/** 一个方向：三个门槛数 + 学历分布 + 技能榜。 */
function DirectionCard({ direction }: { direction: JobMarketDirection }) {
  return (
    <article
      className="border-border bg-card flex flex-col overflow-hidden rounded-xl border"
      data-testid={`job-market-direction-${direction.key}`}
    >
      <header className="flex items-start justify-between gap-3 px-5 pt-5 pb-3">
        <div className="min-w-0">
          <h2 className="text-lg font-semibold">
            {direction.name}
            {/* 样本低于 100 条时先给一句提醒，避免读者把这些百分比当成行业结论。 */}
            {direction.postings < 100 ? (
              <Badge variant="secondary" className="ml-2 align-middle text-xs font-normal">
                样本少
              </Badge>
            ) : null}
          </h2>
          <p className="text-muted-foreground mt-1 text-xs">
            {direction.postings} 条 JD · {direction.cities.join(' / ')}
          </p>
        </div>
        <Badge variant="secondary" className="shrink-0 tabular-nums">
          中位 {money(direction.salaryMedian)}
        </Badge>
      </header>

      <dl className="border-border grid grid-cols-3 gap-2 border-y px-5 py-3 text-center">
        <div>
          <dt className="text-muted-foreground text-xs">经验中位</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {direction.yearsMedian === null ? '—' : `${direction.yearsMedian} 年`}
          </dd>
        </div>
        <div>
          <dt className="text-muted-foreground text-xs">本科及以上</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {pctOrDash(direction.bachelorAbove)}
          </dd>
        </div>
        <div>
          <dt className="text-muted-foreground text-xs">无需经验</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {pctOrDash(direction.noExperienceRatio)}
          </dd>
        </div>
      </dl>

      <div className="px-5 py-3">
        <h3 className="text-muted-foreground text-xs">学历要求</h3>
        <ul className="mt-2 flex flex-wrap gap-1.5" data-testid={`job-market-degrees-${direction.key}`}>
          {direction.degrees.length > 0 ? (
            direction.degrees.map((degree) => (
              <li key={degree.label}>
                <Badge variant="secondary" className="gap-1 font-normal">
                  {degree.label}
                  <span className="text-muted-foreground tabular-nums">{pct(degree.ratio)}</span>
                </Badge>
              </li>
            ))
          ) : (
            <li className="text-muted-foreground text-xs">
              这批语料没有学历字段，看不出学历门槛。
            </li>
          )}
        </ul>
      </div>

      {/*
        技能榜。两列数字是刻意的：「必备」与「加权」混成一列的话，读者就只能看到排序，
        看不到"这个技能是硬门槛还是加分项"——那恰恰是投递时最该分清的一件事。
      */}
      <div className="border-border mt-auto border-t px-5 py-4">
        <div className="flex items-baseline justify-between">
          <h3 className="text-sm font-semibold">被要求最多的技能</h3>
          <span className="text-muted-foreground text-xs">
            {direction.requiredAvailable ? (
              <>
                <span className="mr-3">必备</span>加权
              </>
            ) : (
              '提及'
            )}
          </span>
        </div>
        <ul className="mt-3 space-y-2.5" data-testid={`job-market-skills-${direction.key}`}>
          {direction.skills.map((skill) => (
            <SkillRow key={skill.key} skill={skill} showRequired={direction.requiredAvailable} />
          ))}
        </ul>
        <p className="text-muted-foreground mt-3 text-xs">
          {direction.salarySamples > 0
            ? `薪资样本 ${direction.salarySamples} 条（写「面议」的不计入）。`
            : '这批语料没有薪资字段，所以不算薪资。'}
          {direction.requiredAvailable
            ? ` 能分清职责与要求的样本 ${direction.requiredSamples} 条。`
            : ` 其中 ${direction.requiredSamples} 条能分清职责与要求，不足以算必备率。`}
        </p>
      </div>
    </article>
  )
}

/** 一条技能：名称 + 提及率条 + 比例。 */
function SkillRow({ skill, showRequired }: { skill: JobMarketSkill; showRequired: boolean }) {
  /**
   * 条形长度一律用提及率，不用加权需求：加权需求在「分不清段落」的语料上会被统一
   * 折算成 0.35，两个方向并排放时条形长短就不再可比。
   */
  return (
    <li className="flex items-center gap-3" data-testid={`job-market-skill-${skill.key}`}>
      <span className="w-32 shrink-0 truncate text-sm" title={skill.name}>
        {skill.name}
      </span>
      <span className="bg-muted h-1.5 min-w-0 flex-1 overflow-hidden rounded-full">
        <span
          className="bg-primary block h-full rounded-full"
          style={{ width: `${Math.max(2, Math.round(skill.present * 100))}%` }}
        />
      </span>
      {showRequired ? (
        <span className="text-muted-foreground w-9 shrink-0 text-right text-xs tabular-nums">
          {pct(skill.required ?? 0)}
        </span>
      ) : null}
      <span className="w-9 shrink-0 text-right text-sm font-semibold tabular-nums">
        {pct(showRequired ? skill.demand : skill.present)}
      </span>
    </li>
  )
}
