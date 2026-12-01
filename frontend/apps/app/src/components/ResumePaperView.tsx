import {
  readResumeTemplate,
  RESUME_TEMPLATES,
  ResumeSheet,
  saveResumeTemplate,
  type ResumeData,
  type ResumeTemplateId,
} from '@paideia/resume'
import { Button } from '@paideia/ui'
import { ArrowLeft, Download, Printer } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'

/**
 * 简历纸张视图：工具栏（返回 / 版式 / 打印）+ A4 纸面。
 *
 * <p>预览页与打印页共用它——两页的差别只在数据从哪来（主简历 / 定稿版本），
 * 纸面与打印规则必须只有一份。
 *
 * <p><b>刻意不包 AppShell</b>：打印时页头、导航都不该出现。工具栏用
 * `data-print-hide` 在 `@media print` 下隐藏。
 *
 * <p>版式选择存 localStorage（`@paideia/resume` 的 read/saveResumeTemplate），
 * 所以"预览里选的"与"打印时用的"是同一套。
 */
export function ResumePaperView({ data }: { data: ResumeData }) {
  const navigate = useNavigate()
  useResumeDocumentTitle(data)
  const [template, setTemplate] = useState<ResumeTemplateId>(() => readResumeTemplate())
  const [exporting, setExporting] = useState(false)
  const [exportError, setExportError] = useState<string | null>(null)

  /**
   * 导出真 PDF：react-pdf 与 1.6 MB 中文字体都走动态 import，
   * 不点这个按钮就不下载，首屏体积不受影响。
   */
  async function exportPdf() {
    setExporting(true)
    setExportError(null)
    try {
      const { downloadResumePdf } = await import('../resume-pdf')
      await downloadResumePdf(data, template)
    } catch (error) {
      setExportError(error instanceof Error ? error.message : '导出失败，可以先用「打印 / 存为 PDF」')
    } finally {
      setExporting(false)
    }
  }

  return (
    <div className="bg-background min-h-screen">
      <div
        className="mx-auto flex max-w-[210mm] flex-wrap items-center justify-between gap-2 px-4 py-4"
        data-print-hide
      >
        <Button variant="ghost" onClick={() => navigate(-1)}>
          <ArrowLeft className="size-4" />
          返回
        </Button>

        <div className="border-border flex items-center gap-1 rounded-lg border p-1" role="group" aria-label="版式">
          {RESUME_TEMPLATES.map((item) => (
            <Button
              key={item.id}
              size="sm"
              variant={template === item.id ? 'secondary' : 'ghost'}
              title={item.hint}
              aria-pressed={template === item.id}
              data-testid={`resume-template-${item.id}`}
              onClick={() => {
                setTemplate(item.id)
                saveResumeTemplate(item.id)
              }}
            >
              {item.name}
            </Button>
          ))}
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            disabled={exporting}
            data-testid="resume-export-pdf"
            onClick={() => void exportPdf()}
          >
            <Download className="size-4" />
            {exporting ? '正在生成…' : '导出 PDF'}
          </Button>
          <Button onClick={() => window.print()}>
            <Printer className="size-4" />
            打印 / 存为 PDF
          </Button>
        </div>
      </div>

      {exportError !== null ? (
        <p className="text-destructive mx-auto mb-2 max-w-[210mm] px-4 text-xs" role="alert" data-print-hide>
          {exportError}
        </p>
      ) : null}

      <p className="text-muted-foreground mx-auto mb-3 max-w-[210mm] px-4 text-xs" data-print-hide>
        打印时选「另存为 PDF」即可：纸张已按 A4 排好，边距由页面自己控制，不用在对话框里改。
      </p>

      {/* 纸张固定白底黑字：深色主题下打印不会变成白字白纸 */}
      <article
        className={`resume-print mx-auto max-w-[210mm] overflow-hidden bg-paper text-paper-ink shadow-sm ${
          template === 'sidebar' ? '' : 'px-8 py-10'
        }`}
        data-testid="resume-print"
      >
        <ResumeSheet data={data} template={template} />
      </article>

      <div className="h-10" data-print-hide />

      <style>{`
        @media print {
          /* 边距设成 0：Chrome 只有在这里留出空间时才画页眉页脚，
             归零后日期、网址、页码都不会被印上去，边距改由纸面内边距自己给。 */
          @page { size: A4; margin: 0; }
          body { background: var(--paper) !important; }
          [data-print-hide] { display: none !important; }
          .resume-print { max-width: none; padding: 12mm !important; box-shadow: none !important; }
          /* 版式里有中性灰（侧栏底、小节标题），统一压成黑白，任何主题与打印机都可读 */
          .resume-print, .resume-print * { color: var(--paper-ink) !important; background: transparent !important; border-color: var(--paper-line) !important; }
          .resume-entry { break-inside: avoid; }
        }
      `}</style>
    </div>
  )
}

/**
 * 把浏览器标题换成简历名字。
 *
 * <p>「另存为 PDF」的默认文件名取的就是标签页标题，不改的话每份都叫
 * 「Paideia」。离开页面时恢复，免得在历史记录里留下别人的名字。
 */
function useResumeDocumentTitle(data: ResumeData) {
  useEffect(() => {
    const previous = document.title
    const name = data.basics?.name?.trim() ?? ''
    const role = data.intent?.role?.trim() ?? ''
    const base = [name, role].filter((item) => item.length > 0).join(' - ')
    document.title = base.length > 0 ? `${base} 简历` : previous
    return () => {
      document.title = previous
    }
  }, [data.basics?.name, data.intent?.role])
}
