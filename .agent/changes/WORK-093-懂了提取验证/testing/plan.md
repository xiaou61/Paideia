---
id: WORK-093
status: verified
---

# 测试计划

## 范围

- 后端：迁移三件守卫、`SelfAssessmentCheckPickerTest`（纯函数）、`SelfAssessmentCheckIntegrationTest`（真库走两个端点：答错/答对/冷却/无题/身份对不上/响应不含答案）、注销级联（`AccountDeletionCascadeIntegrationTest`）、`ApiContractTest`/`ApiSurfaceTest`（新端点必须声明访问级别）。
- 前端：typecheck、生产构建、两个 e2e 文件（新 spec + 被改动行为的 `knowledge.spec.ts`）。

## 命令

- `scripts/test-db.sh mvn -B -T 1C -pl '!paideia-app' test`
- `scripts/test-db.sh mvn -B -pl paideia-app -am -Dtest=ModularityTest,MigrationVersionFormatTest,MigrationChecksumTest,MigrationSeedOverlapTest,ApiSurfaceTest,ApiContractTest,AuthorizationIsolationTest,SelfAssessmentCheckIntegrationTest,AccountDeletionCascadeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `pnpm --filter @paideia/app typecheck`
- `pnpm --filter @paideia/app build`
- `E2E_CHANNEL=chrome PAIDEIA_BACKEND_PORT=8083 PAIDEIA_APP_PORT=5185 scripts/test-db.sh pnpm --filter @paideia/app test:e2e e2e/self-assessment-check.spec.ts e2e/knowledge.spec.ts`

## 踩到的坑（2026-12-08 实测）

- 新增迁移后 `MigrationChecksumTest.newMigrationsAreRecorded` 必红一次，这是**正常一步**：先跑
  `mvn -B -pl paideia-app -am -Dtest=MigrationChecksumTest -Dmigration.checksums.update=true -Dsurefire.failIfNoSpecifiedTests=false test`
  登记，再 review `backend/paideia-app/src/test/resources/migration-checksums.txt` 的 diff（应当**只有新增那一行**，
  开关不会改写已登记文件），与迁移一起提交，最后重跑上面第二条命令确认全绿。
- 两条后端命令都要在 `backend/` 目录下跑，脚本路径写 `../scripts/test-db.sh`（脚本在仓库根）。
- `pnpm --filter @paideia/app typecheck` 必须在 `frontend/` 下跑：typescript 只装在 `frontend/node_modules/.bin`。
- e2e 前要起本机 Redis 6379（`scoop/apps/redis/current/redis-server.exe --port 6379 --logfile <路径>`），否则
  `/actuator/health` 503，Playwright 只报「Timed out waiting 120000ms」。
- **e2e 跑的是预构建 jar**（`frontend/apps/app/playwright.config.ts:6-8`）：改完后端必须先
  `cd backend && mvn -B -DskipTests package`（实测 54 秒），否则新端点 404、e2e 假红。详见 `.agent/notes/dev-workflow.md`。
- **并发会话在主工作树留了未提交改动时不能直接从主树发版**：`release.ps1` 按 `git status` 判断重建，
  会把别人的半截改动一起打包。正确做法是开独立 worktree 钉在目标提交再发（见下面「线上验证」）。

## 结果（2026-12-08 实测）

- 后端内环一：BUILD SUCCESS，1 分 44 秒；`SelfAssessmentCheckPickerTest` **5 条 0 失败**。
- 迁移校验和：首次 `MigrationChecksumTest.newMigrationsAreRecorded` 红（未登记）→ 用 `-Dmigration.checksums.update=true` 登记
  **1 行**（`…V20261208170500__create_self_assessment_checks.sql -614168544`，未改写已登记行）→ 重跑内环二 **39 条 0 失败**（2 分 41 秒）。
- 前端：`typecheck` exit 0；`build` exit 0（`✓ built in 5.69s`，PWA precache 16 条）。
- e2e：第一次 **2 红**（`POST …/self-assessment/check` 404，根因是 jar 还是 11-30 的旧产物）→ 重新打包后
  **13 passed（1.6 分钟）**：`knowledge.spec.ts` 12 条 + `self-assessment-check.spec.ts` 1 条。
- 结构图：`gen-arch-diagram.mjs --check` 8 项全绿；`check-diagrams.mjs` 14 个 mermaid 图块全部可解析。
- 补测（补 AC-004 的缺口）：新增 `SelfAssessmentCheckIntegrationTest` **6 条 0 失败**；与守卫三件、迁移三件、注销级联同跑
  **45 条 0 失败**（BUILD SUCCESS）。它钉住了 e2e 断言不到的那条分支：答错后标记仍是 `understood`、
  `reviewScheduled=true`、`learning_progress.review_due_at` 落在明天、账本 `correct=0`，且两张账本 `fingerprint` 一致。
- **未覆盖**：出题请求失败（`startCheck.isError`）那条新提示没有 e2e——它要靠接口打桩才能稳定复现，本轮只做了人工读码。

## 线上验证（2026-12-08 发版后实测）

- 发版方式：主工作树里有别的会话未提交的改动，所以开独立 worktree `.worktrees/deploy-093` 钉在 `90f9013e`，
  `pnpm install --prefer-offline --ignore-scripts` 后跑 `scripts/release.ps1`——**106.8 秒**（后端增量打包 18.2s、
  前端构建 18.9s、上传并应用 56.8s，其中远端健康轮询 30s）。发完已删 worktree。
- 版本与健康：`paideia_build_info{version="90f9013"} 1`；`/actuator/health` 200。
- 迁移：线上日志 `Migrating schema paideia to version "20261208170500 - create self assessment checks"` →
  `Successfully applied 1 migration to schema paideia, now at version v20261208170500`。
- 前端：新文案「懂了？先做一道题」出现在 `/opt/paideia-app/web/assets/index-CJoO7R9D.js`。
- 接口冒烟（学习者账号登录后）：未登录 `POST …/self-assessment/check` → **401**；已发布但没有 quiz 的条目 →
  `200 {skipped:true, reason:"no_question"}`（响应里没有答案字段）；不存在的条目 → `404 条目不存在`。
- 线上没验到的：**带题的出题路径**——线上前 15 条已发布条目都不带 quiz，这条由本地集成测试与 e2e 覆盖。

## 不做的事

- 不跑后端全量、不跑三端全量 e2e（改动不涉及共享包 `@paideia/ui` / `core` / `auth`）。
