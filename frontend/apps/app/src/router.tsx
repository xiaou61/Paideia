import { RequireAuth } from '@paideia/auth'
import { Spinner } from '@paideia/ui'
import { Suspense, lazy } from 'react'
import { createHashRouter } from 'react-router'

import { HomePage } from './pages/HomePage'
import { BooksPage } from './pages/BooksPage'
import { BookChaptersPage } from './pages/BookChaptersPage'
import { GraphPage } from './pages/GraphPage'
import { ProgressPage } from './pages/ProgressPage'
import { ReviewPage } from './pages/ReviewPage'
import { KnowledgeEntryPage } from './pages/KnowledgeEntryPage'
import { KnowledgeWikiPage } from './pages/KnowledgeWikiPage'
import { CampDetailPage } from './pages/CampDetailPage'
import { CampListPage } from './pages/CampListPage'
import { CategoryEntriesPage } from './pages/CategoryEntriesPage'
import { DigestPage } from './pages/DigestPage'
import { EssayPage } from './pages/EssayPage'
import { JobMarketPage } from './pages/JobMarketPage'
import { LearnPage } from './pages/LearnPage'
import { TrackMapPage } from './pages/TrackMapPage'
import { SqlPracticePage } from './pages/SqlPracticePage'
import { LoginPage } from './pages/LoginPage'
import { ForgotPasswordPage } from './pages/ForgotPasswordPage'
import { InterviewPage } from './pages/InterviewPage'
import { AssistantPage } from './pages/AssistantPage'
import { ProfilePage } from './pages/ProfilePage'
import { McpTokensPage } from './pages/McpTokensPage'
import { AppearancePage } from './pages/AppearancePage'
import { MyAssessmentsPage } from './pages/MyAssessmentsPage'
import { NoteNewPage } from './pages/NoteNewPage'
import { NoteBooksPage } from './pages/NoteBooksPage'
import { NoteNewBookPage } from './pages/NoteNewBookPage'
import { NotesPage } from './pages/NotesPage'
import { NoteWorkspacePage } from './pages/NoteWorkspacePage'
import { OAuthCallbackPage } from './pages/OAuthCallbackPage'
import { RegisterPage } from './pages/RegisterPage'
import { ResetPasswordPage } from './pages/ResetPasswordPage'
import { ResumeEditorPage } from './pages/ResumeEditorPage'
import { ResumeImportReviewPage } from './pages/ResumeImportReviewPage'
import { ResumeListPage, ResumeCreatePage } from './pages/ResumeListPage'
import { ResumeOptimizePage } from './pages/ResumeOptimizePage'
import { ResumePreviewPage } from './pages/ResumePreviewPage'
import { ResumePrintPage } from './pages/ResumePrintPage'
import { SharedNotePage } from './pages/SharedNotePage'
import { SourceChapterPage } from './pages/SourceChapterPage'
import { SourceProjectPage } from './pages/SourceProjectPage'
import { SourceProjectsPage } from './pages/SourceProjectsPage'
import { PracticePage } from './pages/PracticePage'
import { PaperListPage } from './pages/PaperListPage'
import { PaperPage } from './pages/PaperPage'
import { PaperResultPage } from './pages/PaperResultPage'
import { WrongBookPage } from './pages/WrongBookPage'

/**
 * 免登录试读页（`/#/preview`）。**整仓唯一一处页面级 `lazy()`**：它内联了三篇样张正文
 * （约 40KB），只服务未登录访客；让已经登录的人每次进站都下载这三篇没有道理。
 * 其余页面都很轻，拆出去只是多一次请求，所以保持静态 import。
 */
const PreviewPage = lazy(() =>
  import('./pages/PreviewPage').then((module) => ({ default: module.PreviewPage })),
)

/**
 * 使用 Hash 路由：桌面壳从自定义协议加载页面，基于浏览器历史的路径路由在那种来源下会失效。
 * Hash 路由让同一套路由同时服务 Web 与桌面端，不必为两端维护两份路由配置。
 *
 * <p>学习者端**整体要求登录**：内容页统一包在 `RequireAuth` 里。不包 `RequireAuth` 的只有几处，
 * 每一处都在自己的路由上写明了理由：登录/注册、忘记与重置密码（凭据是邮件令牌）、第三方登录
 * 回调，以及给站外的人看的两页——分享页 `/#/share/:id` 与免登录试读 `/#/preview`。
 * 公开页不在本应用里（独立的 apps/public），但当前部署并不服务它，线上根路径就是本应用。
 *
 * <p>这条守卫只做界面分流，**不是授权边界**：真正的拦截在后端每个接口上。
 *
 * <p><b>Hash 路由的一个副作用</b>：地址栏的 hash 就是路由，所以正文目录里的章节锚点
 * **不能**写成 `href="#章节"`——那会被当成一次路由跳转，跳到空白页。目录用的是按钮 +
 * `scrollIntoView`，见 `packages/knowledge` 的 `EntryToc`。
 */
export const router = createHashRouter([
  {
    // 分享页**不包 RequireAuth**：它是给站外的人看的（用户裁决 12）。
    // 代价是这个路由也加载了学习者端的整包（含认证代码）——比为此单开一个前端产物便宜得多，
    // 而且登录门之外这唯一的一个页面，正是匿名访问者真正会走到的入口
    // （apps/public 在当前部署里并没有被服务，线上根路径就是学习者端）。
    path: '/share/:shareId',
    element: <SharedNotePage />,
  },
  {
    // 免登录试读：未登录访客的落点是登录页（一张表单说不清这站里有什么），
    // 这里给出三篇能整篇读完的真实文章。与分享页一样**不包 RequireAuth / RequireGuest**
    // ——已登录时逛进来也不该被弹走。
    path: '/preview',
    element: (
      <Suspense
        fallback={
          <div className="grid min-h-screen place-items-center">
            <Spinner />
          </div>
        }
      >
        <PreviewPage />
      </Suspense>
    ),
  },
  { path: '/login', element: <LoginPage /> },
  { path: '/register', element: <RegisterPage /> },
  // 忘记密码两步（重置链接）：第一步发信、第二步用邮件里的令牌换新口令。
  // 第二步**不包 RequireGuest**——它的凭据是令牌而不是当前会话，详情见 ResetPasswordPage。
  { path: '/forgot-password', element: <ForgotPasswordPage /> },
  { path: '/reset-password', element: <ResetPasswordPage /> },
  // 第三方登录回调（WORK-037）。它**不包 RequireAuth**——此刻还没登录，
  // 正是这个页面把用户变成已登录的。也不包 RequireGuest：已登录时从回调页进来
  // 是正常的（比如在另一个标签页里刚登录过），不该被弹回首页。
  { path: '/oauth/callback', element: <OAuthCallbackPage /> },
  {
    path: '/',
    element: (
      <RequireAuth>
        <HomePage />
      </RequireAuth>
    ),
  },
  // 从零开始（WORK-024）：轨道列表 → 关卡地图。**与知识库无关的独立入口**。
  {
    path: '/learn',
    element: (
      <RequireAuth>
        <LearnPage />
      </RequireAuth>
    ),
  },
  // 学习记录（WORK-053）：四块汇总 + 三个 AI 入口。它不是第二个 /learn，地图还在那边。
  {
    path: '/progress',
    element: (
      <RequireAuth>
        <ProgressPage />
      </RequireAuth>
    ),
  },
  // 复习（WORK-034）：到期列表；S1 只读，不生成新题。
  {
    path: '/review',
    element: (
      <RequireAuth>
        <ReviewPage />
      </RequireAuth>
    ),
  },
  // 试卷与智能组卷（WORK-083）：刷题 / 试卷 / 成绩 / 错题本。
  {
    path: '/practice',
    element: (
      <RequireAuth>
        <PracticePage />
      </RequireAuth>
    ),
  },
  {
    path: '/papers',
    element: (
      <RequireAuth>
        <PaperListPage />
      </RequireAuth>
    ),
  },
  {
    path: '/papers/:id',
    element: (
      <RequireAuth>
        <PaperPage />
      </RequireAuth>
    ),
  },
  {
    path: '/papers/:id/result',
    element: (
      <RequireAuth>
        <PaperResultPage />
      </RequireAuth>
    ),
  },
  {
    path: '/wrong-book',
    element: (
      <RequireAuth>
        <WrongBookPage />
      </RequireAuth>
    ),
  },
  {
    path: '/learn/:slug',
    element: (
      <RequireAuth>
        <TrackMapPage />
      </RequireAuth>
    ),
  },

  // 书籍详解（WORK-046）：按书读的独立入口。地址用固定路径 + slug，
  // **不用分类的数字 id**——id 换库就变，slug 由内容源决定。
  {
    path: '/books',
    element: (
      <RequireAuth>
        <BooksPage />
      </RequireAuth>
    ),
  },
  {
    path: '/books/:slug',
    element: (
      <RequireAuth>
        <BookChaptersPage />
      </RequireAuth>
    ),
  },

  // 核心源码解析（WORK-057）：独立入口，读第三方项目。slug 与 entryId 都放在地址里，
  // 与书籍详解同形；章节正文仍是知识库条目。
  {
    path: '/source',
    element: (
      <RequireAuth>
        <SourceProjectsPage />
      </RequireAuth>
    ),
  },
  {
    path: '/source/:project',
    element: (
      <RequireAuth>
        <SourceProjectPage />
      </RequireAuth>
    ),
  },
  {
    path: '/source/:project/:entryId',
    element: (
      <RequireAuth>
        <SourceChapterPage />
      </RequireAuth>
    ),
  },

  // SQL 自由练习（WORK-032）：不计分、不写进度，与 /learn 并列。
  // 需要登录（执行用户写的 SQL 要能追溯），所以同样包在 RequireAuth 里。
  {
    path: '/practice/sql',
    element: (
      <RequireAuth>
        <SqlPracticePage />
      </RequireAuth>
    ),
  },
  // 每日速递（WORK-027）：当天有什么值得知道的事，一屏看完。
  {
    path: '/digest',
    element: (
      <RequireAuth>
        <DigestPage />
      </RequireAuth>
    ),
  },
  // 个人知识图谱（WORK-021）：2D 主入口，3D 是切换视角。
  {
    path: '/graph',
    element: (
      <RequireAuth>
        <GraphPage />
      </RequireAuth>
    ),
  },
  // 知识库：左侧分类目录 + 右侧条目列表，三条路由共用同一个组件（2026-11-11 定稿）。
  // `/knowledge` 与 `/knowledge/entries` 等价（都显示全部），保留前者是因为导航与旧链接都用它。
  {
    path: '/knowledge',
    element: (
      <RequireAuth>
        <CategoryEntriesPage />
      </RequireAuth>
    ),
  },
  {
    path: '/knowledge/entries',
    element: (
      <RequireAuth>
        <CategoryEntriesPage />
      </RequireAuth>
    ),
  },
  {
    path: '/knowledge/categories/:categoryId',
    element: (
      <RequireAuth>
        <CategoryEntriesPage />
      </RequireAuth>
    ),
  },
  {
    path: '/knowledge/entries/:id',
    element: (
      <RequireAuth>
        <KnowledgeEntryPage />
      </RequireAuth>
    ),
  },
  {
    // 按目录阅读（WORK-076）：左目录 + 中条目 + 右正文的文档站式浏览。
    path: '/knowledge/wiki',
    element: (
      <RequireAuth>
        <KnowledgeWikiPage />
      </RequireAuth>
    ),
  },
  {
    path: '/notes',
    element: (
      <RequireAuth>
        <NoteBooksPage />
      </RequireAuth>
    ),
  },
  // 旧版"全部笔记"扁平列表，保留直达入口（新建页回来也落这里）。
  {
    path: '/notes/all',
    element: (
      <RequireAuth>
        <NotesPage />
      </RequireAuth>
    ),
  },
  // 新建是**独立的一页**而不是"点一下生成一条空的"：这里以后还要长模板、标签、AI 摘要
  {
    path: '/notes/new',
    element: (
      <RequireAuth>
        <NoteNewPage />
      </RequireAuth>
    ),
  },
  // 新建知识库：完整表单页（名称/描述/可见范围/主题色/标签）。
  {
    path: '/notes/new-book',
    element: (
      <RequireAuth>
        <NoteNewBookPage />
      </RequireAuth>
    ),
  },
  // 单个个人知识库的工作区（文档树 + 编辑器）。
  {
    path: '/notes/:bookId',
    element: (
      <RequireAuth>
        <NoteWorkspacePage />
      </RequireAuth>
    ),
  },
  // AI 训练营（WORK-029）：简历 → 出卷 → 判分 → 计划 → 复测。
  // 「还没有学习记录的人」的入口，所以与 /learn 并列，不塞进知识库。
  {
    path: '/camp',
    element: (
      <RequireAuth>
        <CampListPage />
      </RequireAuth>
    ),
  },
  {
    path: '/camp/:id',
    element: (
      <RequireAuth>
        <CampDetailPage />
      </RequireAuth>
    ),
  },
  // 面经题库（WORK-025）：每天抓的牛客面经按四个方向落库。
  // 原来只在首页横幅里出现，导航栏没有入口；2026-11-10 起是「求职」组里的固定一项。
  {
    path: '/essay',
    element: (
      <RequireAuth>
        <EssayPage />
      </RequireAuth>
    ),
  },
  // 岗位画像（2026-11-30）：从真实招聘 JD 统计出来的需求断面，**只读**看板。
  // 放在「求职」组：它回答的是"投哪个方向、补什么技能"这个前置问题。
  {
    path: '/jobs',
    element: (
      <RequireAuth>
        <JobMarketPage />
      </RequireAuth>
    ),
  },
  {
    path: '/interview',
    element: (
      <RequireAuth>
        <InterviewPage />
      </RequireAuth>
    ),
  },
  // 智能助手（OpenUI）：一句话需求 → 生成式界面，渲染到 @paideia/ui。
  {
    path: '/assistant',
    element: (
      <RequireAuth>
        <AssistantPage />
      </RequireAuth>
    ),
  },
  // 简历（WORK-018）。三条页面 + 一条打印视图：
  // 列表/导入 → 核对（未落库）→ 编辑 → 按岗位优化 → 打印。
  // 打印页**不包 AppShell**（它自己就是不带头尾的 sheet），但仍要求登录：
  // 它是"我的某个版本"的视图，不是公开分享页。
  {
    path: '/resume',
    element: (
      <RequireAuth>
        <ResumeListPage />
      </RequireAuth>
    ),
  },
  {
    path: '/resume/new',
    element: (
      <RequireAuth>
        <ResumeImportReviewPage />
      </RequireAuth>
    ),
  },
  {
    path: '/resume/create',
    element: (
      <RequireAuth>
        <ResumeCreatePage />
      </RequireAuth>
    ),
  },
  {
    path: '/resume/:id',
    element: (
      <RequireAuth>
        <ResumeEditorPage />
      </RequireAuth>
    ),
  },
  {
    path: '/resume/:id/optimize',
    element: (
      <RequireAuth>
        <ResumeOptimizePage />
      </RequireAuth>
    ),
  },
  // 主简历预览：不必先跑一次优化就能看版式、存 PDF
  {
    path: '/resume/:id/preview',
    element: (
      <RequireAuth>
        <ResumePreviewPage />
      </RequireAuth>
    ),
  },
  {
    path: '/resume/versions/:versionId/print',
    element: (
      <RequireAuth>
        <ResumePrintPage />
      </RequireAuth>
    ),
  },
  {
    path: '/profile',
    element: (
      <RequireAuth>
        <ProfilePage />
      </RequireAuth>
    ),
  },
  {
    path: '/my-assessments',
    element: (
      <RequireAuth>
        <MyAssessmentsPage />
      </RequireAuth>
    ),
  },
  {
    // MCP 接入凭据（WORK-019）：和"我的身份"一样属于设置，但它是外部助手的入口，
    // 单独一页比塞进 ProfilePage 清楚——那页讲的是推荐偏好，这页讲的是一把钥匙。
    path: '/settings/mcp',
    element: (
      <RequireAuth>
        <McpTokensPage />
      </RequireAuth>
    ),
  },
  {
    // 外观（WORK-079）：换肤 + 明暗。和 MCP 同属"个人设置"，所以放在同一前缀下。
    // 入口在账号菜单（LearnerHeader）里——低频设置不该占主导航的位置。
    path: '/settings/appearance',
    element: (
      <RequireAuth>
        <AppearancePage />
      </RequireAuth>
    ),
  },
])
