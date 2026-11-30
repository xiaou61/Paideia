import { MarkdownBody } from '@paideia/knowledge'
import { Card, CardContent, buttonVariants } from '@paideia/ui'
import { useState } from 'react'

import { API_BASE_URL } from '../env'
import { PREVIEW_SAMPLES, PREVIEW_TOTALS } from '../preview-samples.generated'

/**
 * 免登录试读页（`/#/preview`）。
 *
 * <p><b>它解决的是「第一屏在讲什么」</b>：未登录访客的落点是登录页，而登录页只能放一张表单
 * ——表单说不清这站里有什么。这里给出三篇**能整篇读完**的真实文章（由 `content/preview-samples.json`
 * 指定，`scripts/gen-preview-samples.mjs` 生成正文），读完再决定要不要注册。
 *
 * <p>三条刻意的取舍：
 * <ul>
 *   <li><b>样张按构建产物内联，不调接口。</b>免登录页不该为「看一篇文章」引入一次鉴权请求，
 *       否则试读就会变成「502 时白屏」；代价是改样张要重新生成（`--check` 会挡住忘记的情况）。</li>
 *   <li><b>整页懒加载。</b>三篇正文约 40KB，只服务匿名访客；让登录后的每个用户都下载它没有道理，
 *       这是本仓唯一一处页面级 `lazy()`，理由写在这里而不是散在路由里。</li>
 *   <li><b>不套 `AppShell`。</b>外壳的导航全是要登录才可用的入口，给匿名访客看等于一排死链
 *       （分享页 `/#/share/:id` 出于同样理由也是自己搭的骨架）。</li>
 * </ul>
 *
 * <p>数字取自 `content/` 的实际篇数（生成时点），不手写——手写的「480 篇」过两个月就是假的。
 */
export function PreviewPage() {
  const [active, setActive] = useState(0)
  // noUncheckedIndexedAccess 下下标取值可能是 undefined：样张清单是构建期生成的常量，
  // 真的空了就是生成脚本的问题，这里安静地不渲染正文，而不是让整页炸掉。
  const sample = PREVIEW_SAMPLES[active] ?? PREVIEW_SAMPLES[0]
  const rest = PREVIEW_TOTALS.articles - PREVIEW_SAMPLES.length

  return (
    <div className="bg-background min-h-screen" data-testid="preview-page">
      <header className="border-border/60 border-b">
        <div className="mx-auto flex max-w-3xl items-center justify-between gap-4 px-6 py-4">
          <span className="font-semibold tracking-tight">Paideia</span>
          <div className="flex items-center gap-2">
            <a
              href="#/login"
              className={buttonVariants({ variant: 'ghost', size: 'sm' })}
              data-testid="preview-login"
            >
              登录
            </a>
            <a href="#/register" className={buttonVariants({ size: 'sm' })} data-testid="preview-register">
              注册
            </a>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-3xl px-6 py-10">
        <p className="text-muted-foreground text-xs tracking-wide uppercase">免登录试读</p>
        <h1 className="mt-2 text-3xl font-semibold tracking-tight">先看三篇，再决定要不要注册</h1>
        <p className="text-muted-foreground mt-4 text-sm leading-relaxed" data-testid="preview-intro">
          Paideia 是一个自托管的中文技术学习平台：讲的是「为什么这样设计」，每篇都对着这个仓库
          自己的代码写。下面三篇可以整篇读完，不需要账号——注册之后才有进度、自评、笔记和追问。
        </p>
        <p className="text-muted-foreground mt-2 text-sm" data-testid="preview-totals">
          现在站内有 {PREVIEW_TOTALS.articles} 篇可校验的长文（课程关卡 {PREVIEW_TOTALS.courses} 篇、
          架构与源码解读 {PREVIEW_TOTALS.reading} 篇、开源项目精读 {PREVIEW_TOTALS.source} 篇）。
        </p>

        <div className="mt-8 flex flex-wrap gap-2" data-testid="preview-tabs">
          {PREVIEW_SAMPLES.map((item, index) => {
            const selected = index === active
            return (
              <button
                key={item.slug}
                type="button"
                onClick={() => setActive(index)}
                aria-pressed={selected}
                data-testid={`preview-tab-${index}`}
                className={
                  selected
                    ? 'bg-foreground text-background rounded-full px-4 py-1.5 text-sm'
                    : 'border-border text-muted-foreground hover:text-foreground rounded-full border px-4 py-1.5 text-sm'
                }
              >
                {item.title}
                {item.minutes === null ? null : (
                  <span className="ml-2 opacity-70">{item.minutes} 分钟</span>
                )}
              </button>
            )
          })}
        </div>

        {/* 正文用与登录后同一个渲染器（@paideia/knowledge 的 MarkdownBody）：
            免得「试读好看、注册后难看」——两处外观必须同源。 */}
        <article className="mt-6" data-testid="preview-body">
          {sample === undefined ? null : (
            <>
              <h2 className="text-xl font-semibold tracking-tight">{sample.title}</h2>
              {sample.minutes === null ? null : (
                <p className="text-muted-foreground mt-1 text-xs">
                  约 {sample.minutes} 分钟 · {sample.level === null ? '未标难度' : sample.level}
                </p>
              )}
              <div className="mt-6">
                <MarkdownBody markdown={sample.markdown} mediaBaseUrl={API_BASE_URL} />
              </div>
            </>
          )}
        </article>

        <Card className="mt-12">
          <CardContent className="pt-6">
            <p className="text-sm font-medium">上面这三篇之外还有 {rest} 篇。</p>
            <p className="text-muted-foreground mt-2 text-sm leading-relaxed">
              注册之后才有的是：全站正文、课程关卡的自动判分、知识图谱、笔记与自评、简历优化。
              试读不需要账号，是因为决定要不要用这个站，不该先付出一个邮箱。
            </p>
            <div className="mt-4 flex flex-wrap gap-2">
              <a href="#/register" className={buttonVariants()} data-testid="preview-cta-register">
                注册，读剩下的 {rest} 篇
              </a>
              <a
                href="#/login"
                className={buttonVariants({ variant: 'outline' })}
                data-testid="preview-cta-login"
              >
                我已有账号
              </a>
            </div>
          </CardContent>
        </Card>
      </main>
    </div>
  )
}
