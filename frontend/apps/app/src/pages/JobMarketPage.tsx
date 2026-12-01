import { AppShell, Badge, Button, PageHeader } from '@paideia/ui'
import { createResumeApi } from '@paideia/resume'
import { useQuery } from '@tanstack/react-query'
import { Banknote, Briefcase, CalendarClock, FileText, GraduationCap } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link } from 'react-router'

import { api } from '../api'
import { LearnerHeader } from '../components/LearnerHeader'
import {
  JOB_MARKET,
  type JobMarketCityStat,
  type JobMarketDirection,
  type JobMarketSkill,
} from '../job-market-data'
import { collectResumeText, matchSkills } from '../job-market-match'

const resumes = createResumeApi(api)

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
 * <p><b>为什么默认是全国</b>：先看大盘再挑城市。反过来的话，一个在成都找工作的人会先看到
 * 北京的薪资中位数，然后误判自己的预期。
 *
 * <p><b>为什么城市维度不是每张卡片都有</b>：分城市后每格样本都变薄，低于 30 条的城市
 * 在生成数据时就被丢掉了。选了一个没有数据的城市，卡片会明说「样本不足」而不是
 * 悄悄回落到全国数字——那是最容易被当成「这个城市就是这样」的错。
 *
 * <p><b>为什么「对照简历」要手动点</b>：这个页面的其他数字都是死数据，点不点都一样；
 * 只有简历要发一次请求。默认不请求，页面的加载路径就还是纯静态。
 */
export function JobMarketPage() {
  const { directions, sharedSkills, pendingDirections, postings, fetchedAt, sources } = JOB_MARKET
  const [city, setCity] = useState<string | null>(null)
  const [comparing, setComparing] = useState(false)

  /** 各方向覆盖的城市不一样（后端没抓到成都、数据只覆盖 4 城），页头要的是并集而不是第一个方向。 */
  const cities = [...new Set(directions.flatMap((item) => item.cities))]

  /**
   * 可选城市按「跨方向的 JD 总量」排序，而不是按字母或预设顺序：
   * 一个城市在几个方向上都抓到了大量岗位，说明它是这几个方向的就业集中地。
   */
  const cityOptions = useMemo(() => {
    const totals = new Map<string, number>()
    for (const direction of directions) {
      for (const [name, stat] of Object.entries(direction.byCity)) {
        totals.set(name, (totals.get(name) ?? 0) + stat.postings)
      }
    }
    return [...totals.entries()].sort((left, right) => right[1] - left[1]).map(([name]) => name)
  }, [directions])

  const {
    data: resumeText,
    isPending: resumePending,
    isError: resumeFailed,
  } = useQuery({
    queryKey: ['resume-default-text'],
    queryFn: async () => {
      const list = await resumes.list()
      const target = list.find((item) => item.isDefault) ?? list[0]
      if (target === undefined) {
        return null
      }
      const document = await resumes.get(target.id)
      return collectResumeText(document.data)
    },
    enabled: comparing,
  })

  const cityPostings = city === null ? postings : directions.reduce(
    (sum, direction) => sum + (direction.byCity[city]?.postings ?? 0),
    0,
  )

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
        <Stat
          icon={<Briefcase />}
          label={city === null ? 'JD 条数' : `${city} 的 JD 条数`}
          value={`${cityPostings}`}
          hint={
            city === null
              ? directions.map((item) => `${item.name} ${item.postings}`).join(' · ')
              : '只统计这个城市，各方向卡片同步切换'
          }
        />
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

      {/*
        城市切换 + 对照简历。两个都是「换个角度重看同一批数据」，所以并排放在卡片上方，
        不占卡片内部的空间。城市切换是纯前端筛选，不重新请求任何东西。
      */}
      <div className="mt-5 flex flex-wrap items-center gap-2" data-testid="job-market-city">
        <span className="text-muted-foreground text-xs">城市</span>
        <CityChip testId="job-market-city-all" active={city === null} onClick={() => setCity(null)}>
          全国
        </CityChip>
        {cityOptions.map((name) => (
          <CityChip
            key={name}
            testId={`job-market-city-${name}`}
            active={city === name}
            onClick={() => setCity(name)}
          >
            {name}
          </CityChip>
        ))}

        <span className="ml-auto flex items-center gap-2">
          <Button
            size="sm"
            variant={comparing ? 'outline' : 'default'}
            onClick={() => setComparing((value) => !value)}
          >
            <FileText />
            {comparing ? '收起简历对照' : '对照我的简历'}
          </Button>
        </span>
      </div>

      {comparing ? (
        <p className="text-muted-foreground mt-2 text-xs leading-6" data-testid="job-market-resume-note">
          {resumePending
            ? '正在读你的默认简历…'
            : resumeFailed
              ? '简历读取失败（可能没登录）。登录后再试。'
              : resumeText === null || resumeText === ''
                ? '还没建简历，没有可对照的内容。'
                : '下面每张卡片多了一行「命中 / 缺」：只判断简历里有没有提到这个技能，不判断掌握程度。'}
          {resumeText === null && !resumePending && !resumeFailed ? (
            <>
              {' '}
              <Link className="text-primary underline-offset-4 hover:underline" to="/resume">
                去建一份简历
              </Link>
            </>
          ) : null}
        </p>
      ) : null}

      <div className="mt-6 grid gap-4 lg:grid-cols-2">
        {directions.map((direction) => (
          <DirectionCard
            key={direction.key}
            direction={direction}
            city={city}
            cityStat={city === null ? undefined : direction.byCity[city]}
            resumeText={comparing ? (resumeText ?? '') : null}
          />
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
            <span className="text-foreground font-medium">切到某个城市后「必备」可能变回「提及」</span>
            ：一个城市里能分清职责与要求的样本往往不足 30 条，这时候只报提及率。分城市的样本更薄，
            百分比跳得也更厉害，别拿两座城市差 3% 当结论。
          </li>
          <li>
            <span className="text-foreground font-medium">薪资</span>
            取的是原帖写明的月薪中位数，写「面议」的岗位不计入；能算出薪资的条数列在卡片底部。
            只有前程无忧的条目带薪资字段，所以没有薪资的方向显示「—」，不是「薪资很低」。
          </li>
          <li>
            <span className="text-foreground font-medium">学历里的「未写」</span>
            是原帖没提学历门槛，不是「不限学历」。分城市视图不给学历——学历是按全国样本算的。
          </li>
          <li>
            <span className="text-foreground font-medium">技能识别靠词表</span>
            ，不是模型猜的：每个技能配一组别名（如「MySQL / 关系型数据库」），按词边界在 JD 正文里匹配。
            词表外的技术（很新的框架、公司内部工具）不会上榜。「对照简历」用的是同一套别名。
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

/** 城市选择里的一个胶囊。 */
function CityChip({
  testId,
  active,
  onClick,
  children,
}: {
  testId: string
  active: boolean
  onClick: () => void
  children: React.ReactNode
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={
        active
          ? 'bg-primary text-primary-foreground rounded-full px-3 py-1 text-xs font-medium'
          : 'border-border text-muted-foreground hover:text-foreground rounded-full border px-3 py-1 text-xs'
      }
      data-testid={testId}
    >
      {children}
    </button>
  )
}

/** 一个方向：三个门槛数 + 学历分布 + 技能榜（+ 可选的简历对照）。 */
function DirectionCard({
  direction,
  city,
  cityStat,
  resumeText,
}: {
  direction: JobMarketDirection
  city: string | null
  cityStat: JobMarketCityStat | undefined
  /** null 表示没开对照；空串表示开了但没简历。 */
  resumeText: string | null
}) {
  /*
    选了城市但这座城市没有这个方向的数据。这时候不能回落到全国数字——
    卡片上写着「深圳」，读者会把全国的百分比当成深圳的。
  */
  if (city !== null && cityStat === undefined) {
    return (
      <article
        className="border-border bg-card flex flex-col rounded-xl border p-5"
        data-testid={`job-market-direction-${direction.key}`}
      >
        <h2 className="text-lg font-semibold">
          {direction.name}
          <Badge variant="secondary" className="ml-2 align-middle text-xs font-normal">
            样本不足
          </Badge>
        </h2>
        <p className="text-muted-foreground mt-2 text-sm leading-6">
          {city} 的「{direction.name}」岗位不足 30 条，单独统计没有意义，所以这里不给数。
          切回「全国」看整体。
        </p>
      </article>
    )
  }

  const skills = cityStat === undefined ? direction.skills : cityStat.skills
  const requiredAvailable = cityStat === undefined ? direction.requiredAvailable : cityStat.requiredAvailable
  const salaryMedian = cityStat === undefined ? direction.salaryMedian : cityStat.salaryMedian
  const postings = cityStat === undefined ? direction.postings : cityStat.postings
  const match = resumeText === null || resumeText === '' ? null : matchSkills(resumeText, skills.slice(0, 8), JOB_MARKET.skillAliases)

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
            {postings < 100 ? (
              <Badge variant="secondary" className="ml-2 align-middle text-xs font-normal">
                样本少
              </Badge>
            ) : null}
          </h2>
          <p className="text-muted-foreground mt-1 text-xs">
            {postings} 条 JD · {city === null ? direction.cities.join(' / ') : city}
          </p>
        </div>
        <Badge variant="secondary" className="shrink-0 tabular-nums">
          中位 {money(salaryMedian)}
        </Badge>
      </header>

      <dl className="border-border grid grid-cols-3 gap-2 border-y px-5 py-3 text-center">
        <div>
          <dt className="text-muted-foreground text-xs">经验中位</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {city !== null || direction.yearsMedian === null ? '—' : `${direction.yearsMedian} 年`}
          </dd>
        </div>
        <div>
          <dt className="text-muted-foreground text-xs">本科及以上</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {pctOrDash(city !== null ? null : direction.bachelorAbove)}
          </dd>
        </div>
        <div>
          <dt className="text-muted-foreground text-xs">无需经验</dt>
          <dd className="mt-0.5 text-sm font-semibold tabular-nums">
            {pctOrDash(city !== null ? null : direction.noExperienceRatio)}
          </dd>
        </div>
      </dl>

      {/*
        学历分布只在「全国」视图出现：分城市时没有单独统计过学历，
        拿全国的分布挂在城市卡片上就是伪造。
      */}
      {city === null ? (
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
      ) : (
        <p className="text-muted-foreground px-5 py-3 text-xs">
          分城市视图不给学历与经验门槛：这两项只按全国样本统计过。
        </p>
      )}

      {/*
        技能榜。两列数字是刻意的：「必备」与「加权」混成一列的话，读者就只能看到排序，
        看不到"这个技能是硬门槛还是加分项"——那恰恰是投递时最该分清的一件事。
      */}
      <div className="border-border mt-auto border-t px-5 py-4">
        <div className="flex items-baseline justify-between">
          <h3 className="text-sm font-semibold">被要求最多的技能</h3>
          <span className="text-muted-foreground text-xs">
            {requiredAvailable ? (
              <>
                <span className="mr-3">必备</span>加权
              </>
            ) : (
              '提及'
            )}
          </span>
        </div>
        <ul className="mt-3 space-y-2.5" data-testid={`job-market-skills-${direction.key}`}>
          {skills.map((skill) => (
            <SkillRow key={skill.key} skill={skill} showRequired={requiredAvailable} />
          ))}
        </ul>

        {match === null ? null : (
          <div className="border-border mt-4 border-t pt-3" data-testid={`job-market-match-${direction.key}`}>
            <h3 className="text-muted-foreground text-xs">对照你的简历（这个方向最高频的 {match.matched.length + match.missing.length} 个技能）</h3>
            <p className="mt-1 text-sm">
              命中 <span className="font-semibold tabular-nums">{match.matched.length}</span> /{' '}
              {match.matched.length + match.missing.length}
              {match.missing.length === 0 ? '，这 8 个都在简历里提到过。' : '。'}
            </p>
            {match.missing.length === 0 ? null : (
              <ul className="mt-2 flex flex-wrap gap-1.5">
                {match.missing.map((skill) => (
                  <li key={skill.key}>
                    <Badge variant="outline" className="text-xs font-normal">
                      缺 {skill.name}
                    </Badge>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}

        <p className="text-muted-foreground mt-3 text-xs">
          {city === null
            ? direction.salarySamples > 0
              ? `薪资样本 ${direction.salarySamples} 条（写「面议」的不计入）。`
              : '这批语料没有薪资字段，所以不算薪资。'
            : `这个城市的中位薪资只用写明月薪的岗位算，「面议」的不计入。`}
          {requiredAvailable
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
