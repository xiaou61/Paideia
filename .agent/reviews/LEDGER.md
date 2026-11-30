# 代码审查台账

> 由 `node scripts/review-ledger.mjs` 从 `.agent/reviews/*.md` 汇总生成，**不要手改**；重跑即可刷新。原始报告保持按批次归档不变，这份台账只回答一个问题：同一类根因到底出现过几次。

生成时间：2026-11-30T05:54:51.852Z｜报告 12 份｜发现 3031 条

## 根因分布

| 次数 | 报告 | critical | high | medium | low | 根因 |
| ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 647 | 12 | 6 | 41 | 258 | 342 | 未归类 |
| 355 | 12 | 0 | 29 | 154 | 172 | 注释与实现漂移（文档说 A、代码做 B） |
| 342 | 12 | 2 | 43 | 182 | 115 | 失败被静默吞掉（空实现、忽略返回值、没有任何提示） |
| 337 | 11 | 3 | 30 | 155 | 149 | 输入校验与边界条件 |
| 163 | 11 | 1 | 11 | 85 | 66 | 前端状态与渲染（依赖数组、竞态、重渲染） |
| 133 | 11 | 2 | 14 | 68 | 49 | 缓存陈旧窗口（TTL 内的快照被当成事实） |
| 119 | 10 | 0 | 5 | 55 | 59 | 硬编码与配置漂移（地址/端口/阈值写死在源码里） |
| 110 | 11 | 4 | 13 | 49 | 44 | 可空值被当非空用（拆箱 NPE / 空串 vs null） |
| 97 | 12 | 1 | 17 | 48 | 31 | 不安全的默认值（敏感信息进日志、缺安全响应头、默认放行） |
| 61 | 9 | 0 | 12 | 35 | 14 | 并发与竞态（覆盖写、检查后再写） |
| 60 | 10 | 0 | 0 | 14 | 46 | 死代码与无用痕迹（未使用 import/变量/重复 testid） |
| 60 | 9 | 1 | 16 | 36 | 7 | 事务边界与回滚 |
| 57 | 8 | 0 | 6 | 32 | 19 | 构建与依赖卫生（版本漂移、重复声明、工具链未声明） |
| 53 | 9 | 0 | 6 | 29 | 18 | 授权与隔离（越权、令牌隔离、访问级别声明） |
| 52 | 11 | 0 | 4 | 20 | 28 | 无障碍与语义（aria 关联、焦点、点击目标） |
| 49 | 9 | 0 | 4 | 29 | 16 | 接口契约与响应包装（全局包装误伤、前缀判断过宽） |
| 46 | 10 | 1 | 5 | 21 | 19 | 测试基础设施（库状态、种子、乱序迁移、flaky） |
| 39 | 9 | 0 | 2 | 21 | 16 | 幂等与重复处理 |
| 33 | 8 | 0 | 1 | 14 | 18 | 重复实现（同一段逻辑在两处逐行复制） |
| 29 | 9 | 0 | 4 | 14 | 11 | 外键与级联删除的边界 |
| 27 | 7 | 0 | 3 | 12 | 12 | 时间精度与时区不一致（DATETIME(3)/(6)、UTC 约定） |
| 24 | 8 | 0 | 3 | 14 | 7 | 计数与状态结算不一致（少算、漏账、口径不一) |
| 23 | 8 | 0 | 3 | 10 | 10 | HTTP 客户端语义（头覆盖、this 绑定、异常穿透、编码） |
| 23 | 7 | 0 | 2 | 16 | 5 | 性能与查询模式（N+1、循环内 IO、全表扫） |
| 20 | 6 | 0 | 3 | 10 | 7 | 错误转换（技术异常直接冒成 500） |
| 17 | 5 | 0 | 6 | 8 | 3 | 会话状态机与副作用时机（占位实现、过早 clear、副作用过宽） |
| 17 | 7 | 0 | 0 | 3 | 14 | 同一概念在多处不一致（字段名/schema/键名） |
| 13 | 8 | 0 | 0 | 11 | 2 | 资源与生命周期（未关闭、未回收、占位未实现） |
| 10 | 5 | 1 | 0 | 5 | 4 | 畸形输入让进程直接炸（URL/编码/路径解码不包裹） |
| 10 | 5 | 0 | 0 | 5 | 5 | 类型被 any 绕过（索引签名、类型别名重复定义） |
| 5 | 3 | 1 | 0 | 1 | 3 | 测试缺口（改了但没测、或只测了 happy path） |

## 该升格成约束的根因（≥3 次）

这些不该靠下一次审查再抓一遍——每一条都该变成类型、测试或约定。

### 注释与实现漂移（文档说 A、代码做 B）（355 次 / 12 份报告）

- **升格为**：注释里出现的数字与阈值（超时秒数、上限、TTL）改成引用常量而不是抄写，抄写的那份一定会过期。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/AccountApi.java:18、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaImageRenderer.java:69、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/user/User.java:71

### 失败被静默吞掉（空实现、忽略返回值、没有任何提示）（342 次 / 12 份报告）

- **升格为**：约定：catch 块与空实现里必须写一句"为什么可以忽略"，写不出来就是缺陷；fetch 层的会话失效信号要么被处理，要么显式抛出。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaImageRenderer.java:100、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/mail/MailPort.java:21、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/mail/MailProperties.java:35

### 输入校验与边界条件（337 次 / 11 份报告）

- **升格为**：把上限常量集中到一处（而不是散在 if 里），并对"正好等于上限/上限+1"各写一条测试。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaImageRenderer.java:50、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaImageRenderer.java:84、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/login/LoginService.java:80

### 前端状态与渲染（依赖数组、竞态、重渲染）（163 次 / 11 份报告）

- **升格为**：取数一律走统一的 hook（含取消与竞态保护），页面组件里不再直接拼请求。
- **样本**：frontend/apps/admin/src/main.tsx:30、frontend/apps/app/src/auth.ts:57、frontend/apps/app/src/pages/HomePage.tsx:140

### 缓存陈旧窗口（TTL 内的快照被当成事实）（133 次 / 11 份报告）

- **升格为**：缓存只允许用于"展示可容忍旧值"的地方；**任何写路径上的前置校验不得只读缓存**（要么读库，要么对最终写入的约束冲突做捕获与转换）。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/EmailCodeService.java:83、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/support/ExpiredStatePurger.java:4、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/support/ExpiringStore.java:57

### 硬编码与配置漂移（地址/端口/阈值写死在源码里）（119 次 / 10 份报告）

- **升格为**：可部署参数一律走配置：源码里只允许出现本地默认值，并且默认值集中在一个常量文件里，供 dev server 与构建共用。
- **样本**：backend/paideia-security/src/main/java/io/github/xiaou61/security/JwtAuthService.java:71、backend/paideia-security/src/main/java/io/github/xiaou61/security/JwtAuthService.java:24、frontend/apps/admin/src/guard.tsx:24

### 可空值被当非空用（拆箱 NPE / 空串 vs null）（110 次 / 11 份报告）

- **升格为**：把"可空"写进类型：**外键与可选字段一律用包装类型**（Long 而非 long），查询结果到 DTO 的映射禁止隐式拆箱；再加一条 ArchUnit/Checkstyle 规则拦住 primitive 的 nullable 字段。迁移侧对必须存在的列显式 NOT NULL。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/AccountApiImplementation.java:26、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaImageRenderer.java:58、backend/paideia-platform/src/main/java/io/github/xiaou61/platform/ApiResponse.java:16

### 不安全的默认值（敏感信息进日志、缺安全响应头、默认放行）（97 次 / 12 份报告）

- **升格为**：默认值必须是安全的那一侧：敏感 record/POJO 覆写 toString；缺关键配置时启动失败，而不是降级成"把验证码打进日志"；CSP 这类响应头由部署层统一注入并写进部署脚本，不指望每个 index.html 都记得写。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaService.java:61、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/EmailCodeService.java:61、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/EmailCodeService.java:100

### 并发与竞态（覆盖写、检查后再写）（61 次 / 9 份报告）

- **升格为**：先查后写的模式一律改成条件更新（UPDATE ... WHERE 版本/状态）或加行锁，并在测试里并发跑两次。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/VerificationCode.java:38、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/support/RateLimiter.java:57、backend/paideia-web/src/main/java/io/github/xiaou61/web/TraceIdFilter.java:41

### 死代码与无用痕迹（未使用 import/变量/重复 testid）（60 次 / 10 份报告）

- **升格为**：这类交给工具而不是人：ESLint 的 no-unused-vars 与一条重复 testid 的扫描脚本（e2e 里同名 testid 会让选择器取错元素）。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/VerificationCode.java:17、frontend/packages/auth/src/register-form.tsx:32、frontend/packages/ui/src/components/dropdown-menu.tsx:113

### 事务边界与回滚（60 次 / 9 份报告）

- **升格为**：约定：跨聚合的写操作显式声明传播行为；测试里断言"失败后没有任何残留行"。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/token/RefreshTokenMapper.java:36、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/token/TokenService.java:57、backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/memory/MemoryStore.java:244

### 构建与依赖卫生（版本漂移、重复声明、工具链未声明）（57 次 / 8 份报告）

- **升格为**：版本只有一处可写：Boot BOM 管理的依赖不写版本、子模块继承父 POM；脚本调用的工具（tsc 等）必须在本包 devDependencies 声明。再加一条 CI 检查把"靠 hoisting 才能跑"变成构建失败（Maven 的 duplicate/版本警告升级为失败；前端用 syncpack 之类比对工作区版本）。
- **样本**：backend/paideia-account/pom.xml:10、backend/paideia-app/pom.xml:53、backend/paideia-app/pom.xml:10

### 授权与隔离（越权、令牌隔离、访问级别声明）（53 次 / 9 份报告）

- **升格为**：AuthorizationIsolationTest 已经在挡这一类；新增端点必须同时补 401/403 用例，这条写进 PR 模板。
- **样本**：backend/paideia-platform/src/main/java/io/github/xiaou61/platform/PageQuery.java:19、backend/paideia-security/src/main/java/io/github/xiaou61/security/CurrentUser.java:43、backend/paideia-security/src/main/java/io/github/xiaou61/security/CurrentUser.java:35

### 无障碍与语义（aria 关联、焦点、点击目标）（52 次 / 11 份报告）

- **升格为**：表单错误必须与字段建立关联（aria-invalid + aria-describedby），这条写成 UI 包的约定并由 lint 规则（eslint-plugin-jsx-a11y）兜住；页面级体检（H1、标题阶梯、点击目标 ≥24px）按 docs 里的实测清单逐条销账，别每次重做一遍判断。
- **样本**：frontend/apps/public/src/PublicPage.tsx:23、frontend/apps/ui-kit/src/pages/UiKitPage.tsx:297、frontend/packages/auth/src/login-form.tsx:63

### 接口契约与响应包装（全局包装误伤、前缀判断过宽）（49 次 / 9 份报告）

- **升格为**：全局切面只按显式标注生效（注解或返回类型白名单），不做前缀猜测；契约测试补一条"文件下载不被包装"的用例。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/mail/SmtpMailPort.java:53、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/mail/SmtpMailPort.java:48、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/user/User.java:47

### 测试基础设施（库状态、种子、乱序迁移、flaky）（46 次 / 10 份报告）

- **升格为**：测试库的生命周期必须由脚本负责（本机派生独占库、远程库串行），不靠"跑之前手动清"；out-of-order 与忽略 future/missing 只能是本地开关，CI 里关掉，否则迁移漂移永远发现不了。
- **样本**：backend/paideia-app/src/main/resources/db/devdata/V950__seed_accounts.sql:15、backend/paideia-app/src/main/resources/db/migration/.gitkeep:4、frontend/apps/admin/playwright.config.ts:40

### 幂等与重复处理（39 次 / 9 份报告）

- **升格为**：凡是"重试/回收/补抓"的路径，先把幂等键落到库（唯一索引兜底），再谈业务逻辑。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/token/RefreshTokenMapper.java:32、backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/token/RefreshTokenMapper.java:42、frontend/apps/app/src/api.ts:9

### 重复实现（同一段逻辑在两处逐行复制）（33 次 / 8 份报告）

- **升格为**：同一职责只能有一个实现：出现第二份就抽工厂或共享包（app 与 admin 的 auth 接线已经抽过一次，说明"复制一份"是本仓库的默认惯性）；再用一条 import 边界测试挡住跨端复制。
- **样本**：frontend/apps/admin/src/auth.ts:22、frontend/apps/admin/vite.config.ts:25、frontend/apps/app/playwright.config.ts:14

### 外键与级联删除的边界（29 次 / 9 份报告）

- **升格为**：把"删谁带走谁"画进 docs/architecture 的表关系图（可脚本生成），并在集成测试里按删除入口逐条验证。
- **样本**：backend/paideia-app/src/main/resources/db/migration/V1__create_account_tables.sql:41、backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/conversation/ConversationMapper.java:70、backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/user/AiUserDeletionListener.java:13

### 时间精度与时区不一致（DATETIME(3)/(6)、UTC 约定）（27 次 / 7 份报告）

- **升格为**：时间列统一 DATETIME(3)，写入统一 UTC_TIMESTAMP(3)：**这条已经写在约定里，缺的是一条能自动发现的检查**（一个扫 db/migration 的脚本，或 MigrationXxxTest 里加一条断言），否则第 4 次还会发生。
- **样本**：frontend/packages/auth/src/register-form.tsx:47、backend/paideia-app/src/main/resources/db/migration/V14__create_learner_profiles.sql:27、backend/paideia-app/src/main/resources/db/migration/V15__create_resume_tables.sql:29

### 计数与状态结算不一致（少算、漏账、口径不一)（24 次 / 8 份报告）

- **升格为**：凡是"计数"必须由一个地方算：写入时结算而不是查询时倒推，并用测试固定"失败也计数/成功也计数"的对称性。
- **样本**：backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/web/AssistantConversationController.java:197、frontend/packages/ui/src/markdown/renderers/code-challenge.tsx:74、backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/interview/InterviewReviewService.java:105

### HTTP 客户端语义（头覆盖、this 绑定、异常穿透、编码）（23 次 / 8 份报告）

- **升格为**：只有一个 fetch 入口：头合并、this 绑定、网络异常到 ApiError 的转换、响应解码都在那一处做完，调用方只处理 ApiError；这几条各配一条单测（Request 对象 + init.headers、globalThis.fetch 解构、非 2xx 与网络中断）。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/web/AuthController.java:67、backend/paideia-web/src/main/java/io/github/xiaou61/web/ApiResponseBodyAdvice.java:25、frontend/apps/desktop/electron/main.cjs:77

### 性能与查询模式（N+1、循环内 IO、全表扫）（23 次 / 7 份报告）

- **升格为**：列表接口默认假设"分页 + 批量取关联"，在 Mapper 层用测试断言 SQL 条数（而不是只看耗时）。
- **样本**：backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/conversation/AgentScopeConversation.java:173、backend/paideia-knowledge/src/main/java/io/github/xiaou61/knowledge/internal/entry/EntryService.java:85、backend/paideia-knowledge/src/main/java/io/github/xiaou61/knowledge/internal/file/FileService.java:103

### 错误转换（技术异常直接冒成 500）（20 次 / 6 份报告）

- **升格为**：约定：领域异常 → 用户可读错误必须在一处集中映射；任何"点了没反应/一直失败"的路径都要有可读文案。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/credential/CaptchaService.java:46、frontend/packages/auth/src/register-form.tsx:60、frontend/packages/core/src/api.ts:73

### 会话状态机与副作用时机（占位实现、过早 clear、副作用过宽）（17 次 / 5 份报告）

- **升格为**：会话状态只用一个显式状态机表达（未知/已登录/已失效/主动登出），"失效"与"登出"必须是两个不同事件；占位实现（恒返回 false 的 refresh）要以类型或注释标注"未接入前行为"，并配一条用例固定它。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/mail/MailConfiguration.java:22、frontend/apps/admin/src/auth.ts:30、frontend/apps/app/src/auth.ts:41

### 同一概念在多处不一致（字段名/schema/键名）（17 次 / 7 份报告）

- **升格为**：同一概念只能有一个权威定义：生成脚本产出的 schema 是唯一来源，手写的证据文件必须由脚本生成而不是手抄。
- **样本**：frontend/packages/ui/src/components/empty.tsx:49、frontend/packages/ui/src/components/select.tsx:151、frontend/apps/admin/src/components/AdminShell.tsx:221

### 资源与生命周期（未关闭、未回收、占位未实现）（13 次 / 8 份报告）

- **升格为**：凡是有"领取/回收"语义的任务，把 attempts 与 claim 信息带进日志，否则排查时只能另查库。
- **样本**：frontend/apps/app/src/pages/HomePage.tsx:279、backend/paideia-sandbox/src/main/java/io/github/xiaou61/sandbox/internal/run/DockerCodeRunner.java:200、frontend/apps/admin/src/pages/AiCreditsGrantPage.tsx:58

### 畸形输入让进程直接炸（URL/编码/路径解码不包裹）（10 次 / 5 份报告）

- **升格为**：凡是"外部来的字符串"（URL、路径、百分号编码）先落到一个总入口做解析，解析失败返回 400/404 而不是抛；兜底逻辑不允许把资源缺失伪装成 200 HTML（MIME 不符会让症状更难定位）。
- **样本**：backend/paideia-account/src/main/java/io/github/xiaou61/account/internal/support/ExpiredStatePurger.java:40、frontend/apps/desktop/electron/main.cjs:37、frontend/apps/desktop/electron/main.cjs:55

### 类型被 any 绕过（索引签名、类型别名重复定义）（10 次 / 5 份报告）

- **升格为**：环境变量用显式 interface 收口（declare 一个 ImportMetaEnv），跨包共享的联合类型只允许有一个定义处（core 导出、其他包 re-export），再加一条 tsconfig/eslint 的 no-explicit-any 约束。
- **样本**：frontend/apps/admin/src/env.ts:5、frontend/apps/public/index.html:7、frontend/packages/auth/src/auth-api.ts:10

### 测试缺口（改了但没测、或只测了 happy path）（5 次 / 3 份报告）

- **升格为**：按"改动点 ↔ 断言"配对检查：改了一个分支就要有一条能让它变红的用例；集成模块里尤其如此。
- **样本**：backend/paideia-knowledge/src/main/java/io/github/xiaou61/knowledge/internal/relation/RelationMapper.java:99、frontend/packages/knowledge/src/admin-client.ts:67、backend/paideia-ai/src/main/java/io/github/xiaou61/ai/internal/conversation/AgentScopeAssistantAnswerer.java:108

## 跨报告复发

无：没有同一条发现在两份报告里重复出现。

## 每份报告

| 报告 | 格式 | 声明条数 | 解析条数 | 大小 |
| --- | --- | ---: | ---: | ---: |
| 2026-10-10-scan-8ac11d9 | sections | 352 | 350 | 288KB |
| 2026-10-13-8ac11d9..b4ef038 | sections | 134 | 134 | 102KB |
| 2026-10-15-b4ef038..a8b8ea0 | sections | 47 | 47 | 37KB |
| 2026-10-18-9c99033..6b30d4f | sections | 23 | 21 | 17KB |
| 2026-10-18-a8b8ea0..9c99033 | sections | 166 | 164 | 137KB |
| 2026-10-19-6b30d4f..c259084 | sections | 271 | 271 | 222KB |
| 2026-10-21-c259084..c236b9e | sections | 694 | 692 | 380KB |
| 2026-11-02-c236b9e..4a37586 | sections | 412 | 411 | 345KB |
| 2026-11-03-4a37586..HEAD | table | 91 | 91 | 35KB |
| 2026-11-15-c2ca182c..6949b581 | anchored | 301 | 301 | 230KB |
| 2026-11-22-6949b581..10274fc6 | anchored | 249 | 249 | 200KB |
| 2026-11-29-10274fc6..6f01bbd | anchored | 302 | 300 | 203KB |
