---
id: WORK-093
title: 「懂了」提取验证
mode: managed
workflow: compact
mode_reason: 单条链路的增量（一张新表 + 两个端点 + 一个弹窗），判分与掌握度全部复用既有实现，边界清楚；project-lifecycle Skill 未安装，工件按仓库既有布局手写，workflow 取值沿用 WORK-091。
status: approved
depends_on: []
created_at: 2026-12-08T17:00:00+08:00
approved_by: xiaou61
approved_at: 2026-12-08 16:46:00 +0800
approver_role: CTO
---

# 需求：点「懂了」先做一道题，把自评与实测配对记下来

## 目标

点「懂了」不再直接落库：先出一道**条目正文自带**的题，作答后把「用户这么说」与「那一刻实测是什么结果」一起记进账本。账本是后续判断自评可信度的唯一资产，本期不做任何推断。

## 背景

- `knowledge_self_assessments` 只记用户**现在怎么说**，没有任何对照；而这个主观标记随后被概念掌握度当成一路证据用（`ConceptMastery.java:97-101`、`148-149` 读 `selfLevel`）。「懂了」如果系统性高估，掌握度会被一起带偏，而系统对此毫无察觉。
- 错题本只读（`WrongBookService.list` 只返回最近一次答错的题面），没有归因、没有重练；`tutor-v2` 后端就绪、前端零入口。缺的都是「把一次作答变成下一步动作」的闭环。
- 调研结论（详见本次会话的调研报告）：同类产品的自评都是**无成本点击**，没有任何一家把它和实测配对；这既是空白，也是最容易做出差异的地方——因为它不要求用户多做多少事。

## 已确认事实

- 判分、概念掌握度、复习调度已全部存在于 `QuestionAttemptService.record`（`judge()` 里答错即 `mapper.scheduleReview(userId, entryId, now.plus(1, DAYS))`，`QuestionAttemptMapper.java:171-178` 更新 `learning_progress`）。本功能**不写第二套判定**。
- `scheduleReview` 只 `UPDATE` 已有的学习记录，没有记录时不补建——所以验证流程必须先 `LearningProgressMapper.ensureRow`，否则「读完但没点过练习」的人答错后永远不会被安排复习。
- 条目自带的题由 `QuestionIndexService.snapshots(entryId)` 给出（`QuestionSnapshot` 含 `answerIndex`，注释明确「接口层不得下发」）。
- 注销清理是显式列表（`KnowledgeUserDeletionListener` + `AccountDeletionCascadeIntegrationTest` 守卫），新表没有外键，必须同时加进两处。

## 实现选择

- 新表 `self_assessment_checks`：只追加、不更新；存 `fingerprint`（题目内容一改，旧统计不套到新题上）、`level_at_check`、`correct`、`latency_ms`、`judged_by`。
- 两个端点：`POST /entries/{id}/self-assessment/check`（出题，响应**不含答案**）与 `POST /entries/{id}/self-assessment/check/answer`（判分 + 记账 + 落标记，同一事务）。
- 只验 `understood`：`unsure` 已经承认不会，验证没有信息量，只是摩擦。
- **答错不覆盖用户的标记**：只记 mismatch，并让条目进复习队列。强制改标记会引发抵触，也可能只是手滑。
- 冷却 7 天（按 `user_id + entry_id`），压住摩擦；`force=true` 供主动「再验一次」用。
- 出题规则做成纯函数 `SelfAssessmentCheckPicker`：优先没答过的，其次答得最少的，同票按正文顺序；不做随机（同一份数据必须挑出同一道题）。

## 用户决定

- 2026-12-08：调研报告给出候选方向后，用户选择「直接弄成一个 WORK 开始实现」（本次会话）。

## 非目标

- 不做 AI 现场出题（`source='ai'` 留字段，本期不实现）。
- 不验证「还不懂」；不改用户的标记；不做「懂了却答错」的比例看板（数据先攒）。
- 不做 `tutor-v2` 前端入口、不做错题本重练。

## 验收标准

- [x] AC-001 迁移新增 `self_assessment_checks`，只建结构、不插业务数据；迁移三件守卫通过。
- [x] AC-002 点「懂了」先出题，作答后才落标记；判分与掌握度复用 `QuestionAttemptService`，账本与 `question_attempts` 同一 `fingerprint`。
- [x] AC-003 冷却期内或条目没有自带题时不弹题，直接落标记（行为与上线前一致）。
- [x] AC-004 答错不覆盖标记，`level` 仍为 `understood`，且条目被排进复习。
- [x] AC-005 出题响应不含答案；注销账号时该表数据被删除（守卫测试真种一行）。
- [x] AC-006 后端切片测试 + 前端 typecheck/build + 两个 e2e 文件通过。

## 验收证据（2026-12-08 实测）

- AC-001：`MigrationVersionFormatTest`/`MigrationChecksumTest`/`MigrationSeedOverlapTest` 全绿；迁移文件里只有 `CREATE TABLE`，没有 `INSERT`。
- AC-002：`SelfAssessmentCheckIntegrationTest` 断言「出题后、作答前」标记表与验证账本都是空的，作答后才各有一行；两张账本用 join 断言 `fingerprint` 相等。
- AC-003：同上的集成测试覆盖 `reason=cooldown`（7 天内再验）与 `reason=no_question`（条目没有 quiz 围栏）两种跳过，且都不落标记；原有 `PUT …/self-assessment` 直接标记仍返回 200。
- AC-004：集成测试强制答错——`level` 仍是 `understood`、`reviewScheduled=true`、`self_assessment_checks.correct=0`、`learning_progress.review_due_at` 落在明天（并验 `ensureRow` 给「从没点过练习的用户」补了行）。
- AC-005：出题响应 `doesNotContain("answerIndex")`；`AccountDeletionCascadeIntegrationTest` 真种一行 `self_assessment_checks` 并断言注销后被删（4 条 0 失败）。
- AC-006：后端 `!paideia-app` 内环 + 守卫/集成 45 条 0 失败；前端 `typecheck` exit 0、`build` exit 0；e2e 两个文件 **13 passed**。
- 仍然没验的只有一条：出题请求失败（`startCheck.isError`）那条新提示没有 e2e（要接口打桩才能稳定复现）。

## 待确认问题

- 无阻断项。
