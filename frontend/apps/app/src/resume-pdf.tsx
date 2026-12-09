import type { ResumeData, ResumeTemplateId } from '@paideia/resume'
import { Document, Font, Page, pdf, StyleSheet, Text, View } from '@react-pdf/renderer'
import type { ReactNode } from 'react'

import fontUrl from './assets/noto-sans-sc-400.woff2?url'

// tokens-allow-file: PDF 导出（react-pdf）用固定印刷墨色，不随主题切换，也没有 CSS 令牌可引用
/**
 * 一键导出 PDF（WORK-018 后续）。
 *
 * <p>和打印视图的分工：打印走浏览器，中文字体由系统给，代价是必须过一次
 * 「另存为 PDF」对话框，而且 Chrome 会往纸边塞日期和网址；这里用 react-pdf
 * 自己排版，点一下直接落一个文件，页数、边距、字号都归我们管。
 *
 * <p><b>中文字体是这个方案唯一的成本</b>：react-pdf 读不到系统字体，必须给它
 * 字体文件。`src/assets/noto-sans-sc-400.woff2` 是 1.6 MB 的 Noto Sans SC
 * 子集（SIL OFL 1.1，见同目录 LICENSE），按需加载——不点导出就不下载。
 *
 * <p>字体走 Vite 的 `?url` 导入而不是放 `public/`：生产环境的 nginx 只放行
 * `/assets/` 与少数几个根文件，`/fonts/...` 会被挡成 401（2026-12-01 实测），
 * Vite 会把这份字体按内容哈希发到 `/assets/` 下，天然在线。
 *
 * <p><b>这个模块必须被动态 import</b>（`await import('../resume-pdf')`）：
 * react-pdf 体积不小，静态引入会拖累首屏，也会让「编辑器懒加载」那条守卫失守。
 */
const FONT_FAMILY = 'NotoSansSC'

let registered = false

/**
 * 注册字体。`?url` 给的是相对路径（站点 `base: './'`），按 `document.baseURI`
 * 解析一次，桌面壳的自定义协议下也能落到正确的绝对地址。
 */
function ensureFont(): void {
  if (registered) {
    return
  }
  Font.register({
    family: FONT_FAMILY,
    src: new URL(fontUrl, document.baseURI).toString(),
  })
  registered = true
}

const INK = '#161618'
const MUTED = '#5b5b62'
const LINE = '#d9d9de'

/** 三套版式共用一份样式表，只在这里按版式调字号与间距。 */
function makeStyles(compact: boolean) {
  const body = compact ? 9 : 9.8
  return StyleSheet.create({
    page: {
      fontFamily: FONT_FAMILY,
      color: INK,
      fontSize: body,
      lineHeight: 1.45,
      paddingVertical: compact ? 34 : 44,
      paddingHorizontal: compact ? 34 : 46,
    },
    // 名字的行盒高度比字形小，紧跟着的联系方式会压到字上；行高单独放大，
    // 再给下一行留出间距，别指望 marginBottom 能把两者分开。
    name: { fontSize: compact ? 19 : 21, lineHeight: 1.55, marginBottom: 2 },
    contact: { fontSize: 8.4, color: MUTED, marginTop: 6, marginBottom: 1 },
    intent: { fontSize: 8.4, color: MUTED, marginTop: 3 },
    rule: { borderBottomWidth: 0.7, borderBottomColor: LINE, marginTop: 10, marginBottom: 2 },
    section: { marginTop: compact ? 9 : 12 },
    sectionTitle: {
      fontSize: compact ? 9.4 : 10.2,
      marginBottom: 5,
      paddingBottom: 3,
      borderBottomWidth: 0.7,
      borderBottomColor: LINE,
    },
    entryHead: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' },
    entryTitle: { fontSize: body, maxWidth: '78%' },
    period: { fontSize: 8.2, color: MUTED },
    summary: { fontSize: 8.8, color: MUTED, marginTop: 1 },
    bulletRow: { flexDirection: 'row', marginTop: 2 },
    bulletDot: { width: 10, fontSize: body },
    bulletText: { flex: 1, fontSize: body },
    skillRow: { flexDirection: 'row', marginTop: 2 },
    skillLabel: { width: 74, color: MUTED, fontSize: body },
    skillValue: { flex: 1, fontSize: body },
    plain: { fontSize: body },
    // 侧栏版式：左右两栏是 Page 的直接子节点，才能各自撑满整页高度
    sidebarPage: {
      flexDirection: 'row',
      fontFamily: FONT_FAMILY,
      color: INK,
      fontSize: 9.4,
      lineHeight: 1.45,
    },
    sidebarLeft: { width: 170, backgroundColor: '#f3f3f5', paddingVertical: 34, paddingHorizontal: 20 },
    sidebarRight: { flex: 1, paddingVertical: 34, paddingHorizontal: 24 },
    sidebarName: { fontSize: 17, marginBottom: 8 },
    sidebarSection: {
      fontSize: 9.2,
      marginTop: 14,
      marginBottom: 4,
      borderBottomWidth: 0.7,
      borderBottomColor: LINE,
      paddingBottom: 2,
    },
    sidebarText: { fontSize: 8.6, marginTop: 2, color: MUTED },
  })
}

type Styles = ReturnType<typeof makeStyles>

/** 联系方式一行：空值不占位，和纸面视图同一套拼接规则。 */
function contactParts(data: ResumeData): string[] {
  return [data.basics.phone, data.basics.email, data.basics.city, ...(data.basics.links ?? [])].filter(
    (item) => item.trim().length > 0,
  )
}

/** 日期区间；两头都空时给空串，让右侧不占位。 */
function rangeText(start: string | undefined, end: string | undefined): string {
  return [start ?? '', end ?? ''].filter((item) => item.trim().length > 0).join(' - ')
}

function Section({ title, styles, children }: { title: string; styles: Styles; children: ReactNode }) {
  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle}>{title}</Text>
      {children}
    </View>
  )
}

function Bullets({ items, styles }: { items: readonly string[] | undefined; styles: Styles }) {
  const list = (items ?? []).filter((item) => item.trim().length > 0)
  return (
    <>
      {list.map((item, index) => (
        <View key={`${index}-${item.slice(0, 8)}`} style={styles.bulletRow}>
          <Text style={styles.bulletDot}>•</Text>
          <Text style={styles.bulletText}>{item}</Text>
        </View>
      ))}
    </>
  )
}

function EntryHead({ left, right, styles }: { left: string; right: string; styles: Styles }) {
  return (
    <View style={styles.entryHead}>
      <Text style={styles.entryTitle}>{left}</Text>
      <Text style={styles.period}>{right}</Text>
    </View>
  )
}

/** 单栏：简洁与紧凑共用，只差字号与间距。 */
function SingleColumn({ data, styles }: { data: ResumeData; styles: Styles }) {
  const education = data.education ?? []
  const work = data.work ?? []
  const projects = data.projects ?? []
  const skills = data.skills ?? []
  const contacts = contactParts(data)

  return (
    <>
      <Text style={styles.name}>{data.basics.name}</Text>
      {contacts.length > 0 ? <Text style={styles.contact}>{contacts.join(' · ')}</Text> : null}
      {data.intent.role.trim().length > 0 ? <Text style={styles.intent}>求职意向：{data.intent.role}</Text> : null}
      <View style={styles.rule} />

      {work.length > 0 ? (
        <Section title="工作与实习经历" styles={styles}>
          {work.map((item, index) => (
            <View key={`work-${index}`}>
              <EntryHead
                left={[item.company, item.title].filter((part) => part.trim().length > 0).join(' · ')}
                right={rangeText(item.start, item.end)}
                styles={styles}
              />
              {(item.summary ?? '').trim().length > 0 ? <Text style={styles.summary}>{item.summary}</Text> : null}
              <Bullets items={item.bullets} styles={styles} />
            </View>
          ))}
        </Section>
      ) : null}

      {projects.length > 0 ? (
        <Section title="项目经历" styles={styles}>
          {projects.map((item, index) => (
            <View key={`project-${index}`}>
              <EntryHead
                left={[item.name, item.role].filter((part) => part.trim().length > 0).join(' · ')}
                right={item.period ?? ''}
                styles={styles}
              />
              <Bullets items={item.bullets} styles={styles} />
            </View>
          ))}
        </Section>
      ) : null}

      {education.length > 0 ? (
        <Section title="教育经历" styles={styles}>
          {education.map((item, index) => (
            <View key={`edu-${index}`}>
              <EntryHead
                left={[item.school, item.major, item.degree].filter((part) => part.trim().length > 0).join(' · ')}
                right={rangeText(item.start, item.end)}
                styles={styles}
              />
              <Bullets items={item.highlights} styles={styles} />
            </View>
          ))}
        </Section>
      ) : null}

      {skills.length > 0 ? (
        <Section title="技能" styles={styles}>
          {skills.map((group, index) => (
            <View key={`skill-${index}`} style={styles.skillRow}>
              <Text style={styles.skillLabel}>{group.group}</Text>
              <Text style={styles.skillValue}>{(group.items ?? []).join('、')}</Text>
            </View>
          ))}
        </Section>
      ) : null}

      {(data.selfEvaluation ?? '').trim().length > 0 ? (
        <Section title="自我评价" styles={styles}>
          <Text style={styles.plain}>{data.selfEvaluation}</Text>
        </Section>
      ) : null}
    </>
  )
}

/** 侧栏：左边联系方式/技能/教育，右边经历。 */
function SidebarColumns({ data, styles }: { data: ResumeData; styles: Styles }) {
  const education = data.education ?? []
  const work = data.work ?? []
  const projects = data.projects ?? []
  const skills = data.skills ?? []
  const contacts = contactParts(data)

  return (
    <>
      <View style={styles.sidebarLeft}>
        <Text style={styles.sidebarName}>{data.basics.name}</Text>
        {contacts.map((item, index) => (
          <Text key={`contact-${index}`} style={styles.sidebarText}>
            {item}
          </Text>
        ))}

        {data.intent.role.trim().length > 0 ? (
          <>
            <Text style={styles.sidebarSection}>求职意向</Text>
            <Text style={styles.sidebarText}>{data.intent.role}</Text>
            {data.intent.availability.trim().length > 0 ? (
              <Text style={styles.sidebarText}>到岗：{data.intent.availability}</Text>
            ) : null}
          </>
        ) : null}

        {skills.length > 0 ? <Text style={styles.sidebarSection}>技能</Text> : null}
        {skills.map((group, index) => (
          <View key={`sidebar-skill-${index}`}>
            <Text style={styles.sidebarText}>{group.group}</Text>
            <Text style={styles.sidebarText}>{(group.items ?? []).join('、')}</Text>
          </View>
        ))}

        {education.length > 0 ? <Text style={styles.sidebarSection}>教育经历</Text> : null}
        {education.map((item, index) => (
          <View key={`sidebar-edu-${index}`}>
            <Text style={styles.sidebarText}>{item.school}</Text>
            <Text style={styles.sidebarText}>
              {[item.major, item.degree].filter((part) => part.trim().length > 0).join(' · ')}
            </Text>
            <Text style={styles.sidebarText}>{rangeText(item.start, item.end)}</Text>
          </View>
        ))}
      </View>

      <View style={styles.sidebarRight}>
        {work.length > 0 ? (
          <Section title="工作与实习经历" styles={styles}>
            {work.map((item, index) => (
              <View key={`sidebar-work-${index}`}>
                <EntryHead
                  left={[item.company, item.title].filter((part) => part.trim().length > 0).join(' · ')}
                  right={rangeText(item.start, item.end)}
                  styles={styles}
                />
                {(item.summary ?? '').trim().length > 0 ? <Text style={styles.summary}>{item.summary}</Text> : null}
                <Bullets items={item.bullets} styles={styles} />
              </View>
            ))}
          </Section>
        ) : null}

        {projects.length > 0 ? (
          <Section title="项目经历" styles={styles}>
            {projects.map((item, index) => (
              <View key={`sidebar-project-${index}`}>
                <EntryHead
                  left={[item.name, item.role].filter((part) => part.trim().length > 0).join(' · ')}
                  right={item.period ?? ''}
                  styles={styles}
                />
                <Bullets items={item.bullets} styles={styles} />
              </View>
            ))}
          </Section>
        ) : null}

        {(data.selfEvaluation ?? '').trim().length > 0 ? (
          <Section title="自我评价" styles={styles}>
            <Text style={styles.plain}>{data.selfEvaluation}</Text>
          </Section>
        ) : null}
      </View>
    </>
  )
}

/** 文件名沿用标签页标题那套：名字-方向 简历。 */
export function resumePdfFileName(data: ResumeData): string {
  const base = [data.basics.name.trim(), data.intent.role.trim()].filter((item) => item.length > 0).join('-')
  return `${base.length > 0 ? base : '简历'} 简历.pdf`
}

/**
 * 排版成 PDF 并触发下载。
 *
 * <p>直接下载而不返回 blob：这个按钮唯一的用途就是落到磁盘，
 * 多一层返回值只会让调用方再写一遍 `<a download>`。
 */
export async function downloadResumePdf(data: ResumeData, template: ResumeTemplateId): Promise<void> {
  ensureFont()
  const styles = makeStyles(template === 'compact')
  const sidebar = template === 'sidebar'
  const file = resumePdfFileName(data)

  const doc = (
    <Document title={file} author={data.basics.name} language="zh-CN">
      <Page size="A4" style={sidebar ? styles.sidebarPage : styles.page}>
        {sidebar ? (
          <SidebarColumns data={data} styles={styles} />
        ) : (
          <SingleColumn data={data} styles={styles} />
        )}
      </Page>
    </Document>
  )

  const blob = await pdf(doc).toBlob()
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = file
  anchor.rel = 'noopener'
  anchor.click()
  // 立刻 revoke 会让部分浏览器拿不到内容，延后释放。
  setTimeout(() => URL.revokeObjectURL(url), 10_000)
}
