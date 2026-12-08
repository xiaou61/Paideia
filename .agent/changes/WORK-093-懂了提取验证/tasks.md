---
id: WORK-093
status: approved
approved_by: xiaou61
approved_at: 2026-12-08 16:46:00 +0800
approver_role: CTO
---

# 任务

## TASK-001 | done | 后端账本与两个端点

- 对应：AC-001、AC-002、AC-004、AC-005
- 新建：`backend/paideia-app/src/main/resources/db/migration/V20261208170500__create_self_assessment_checks.sql`、`SelfAssessmentCheckMapper.java`、`SelfAssessmentCheckPicker.java`、`SelfAssessmentCheckService.java`
- 修改：`SelfAssessmentController.java`（两个 POST 端点）、`KnowledgeUserDeletionListener.java`（注销清理）、`AccountDeletionCascadeIntegrationTest.java`（表清单 + 真种一行）
- 验证：`scripts/test-db.sh mvn -B -T 1C -pl '!paideia-app' test`

## TASK-002 | done | 出题规则的纯函数单测

- 对应：AC-003
- 新建：`backend/paideia-knowledge/src/test/java/io/github/xiaou61/knowledge/internal/assessment/SelfAssessmentCheckPickerTest.java`
- 验证：同 TASK-001 的第一条命令

## TASK-003 | done | 前端接入验证弹窗

- 对应：AC-002、AC-003、AC-004
- 修改：`frontend/packages/knowledge/src/types.ts`、`client.ts`、`index.ts`、`frontend/apps/app/src/pages/KnowledgeEntryPage.tsx`
- 补一处：出题请求失败时要**看得见**（`data-testid="self-assessment-check-start-error"`）——既不装作没事，也不偷偷落标记绕过验证。
- 验证：`pnpm --filter @paideia/app typecheck`（exit 0）、`pnpm --filter @paideia/app build`（exit 0，5.69s）

## TASK-004 | done | e2e 与回归

- 对应：AC-006
- 新建：`frontend/apps/app/e2e/self-assessment-check.spec.ts`
- 修改：`frontend/apps/app/e2e/knowledge.spec.ts`（点「懂了」现在可能先弹题，原断言要按分支处理）
- 前置：`cd backend && mvn -B -DskipTests package`（e2e 跑的是预构建 jar，不重打包新端点会 404）
- 验证：`E2E_CHANNEL=chrome PAIDEIA_BACKEND_PORT=8083 PAIDEIA_APP_PORT=5185 scripts/test-db.sh pnpm --filter @paideia/app test:e2e e2e/self-assessment-check.spec.ts e2e/knowledge.spec.ts` → **13 passed（1.6 分钟）**

## TASK-005 | done | 结构图与计数同步

- 重新生成 `docs/architecture/05-database-tables.md`（80 张表）与 `06-api-surface.md`（238 个端点），并把 `docs/architecture/README.md` 的计数改成 79→80、236→238。
- 验证：`node scripts/gen-arch-diagram.mjs --check` 8 项全绿、`node scripts/check-diagrams.mjs` 14 个图块可解析。

## TASK-006 | done | 补 AC-004 的集成测试

- 对应：AC-002、AC-003、AC-004、AC-005
- 新建：`backend/paideia-app/src/test/java/io/github/xiaou61/SelfAssessmentCheckIntegrationTest.java`（6 条）
- 为什么补：e2e 只断言了「作答后 `level` 是 understood」，没有强制答错，`reviewScheduled` 与
  `learning_progress.review_due_at` 一直没人断言——AC-004 的「答错→排进复习」那条分支等于没验。
- 钉死三条：答错不覆盖标记但排进明天复习（并验 `ensureRow` 对「从没点过练习的人」确实补了行）；
  答对不排复习；出题不落标记、题目身份对不上时整笔回滚不留半截状态。
- 顺带补上：两张账本 `fingerprint` 一致（join 断言）、出题响应不含答案、原有 `PUT` 直接标记仍可用。
- 验证：`cd backend && ../scripts/test-db.sh mvn -B -pl paideia-app -am -Dtest=ModularityTest,MigrationVersionFormatTest,MigrationChecksumTest,MigrationSeedOverlapTest,ApiSurfaceTest,ApiContractTest,AuthorizationIsolationTest,SelfAssessmentCheckIntegrationTest,AccountDeletionCascadeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
