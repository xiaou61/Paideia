<!--
  本文件由 scripts/gen-arch-diagram.mjs 生成，**不要手改**。
  手改会让 `node scripts/gen-arch-diagram.mjs --check` 失败（那是刻意的：这张图必须等于迁移文件的事实）。
  要改图就改迁移文件或改生成脚本，然后重跑生成。
-->

# 数据库表

由 `backend/paideia-app/src/main/resources/db/migration/` 的 68 个迁移生成：
共 **80 张表**，其中只有 **16 条外键**。

外键少是**刻意的**，不是遗漏：跨模块的关联（比如 `ai_memories_structured.user_id` → `users.id`）
由应用层保证，不交给数据库。所以下面这张图只画**有真实外键约束**的关系，
看不到关联不代表没关系——去读 mapper 或实体。

```mermaid
flowchart LR
  ai_knowledge_chunk_edits["ai_knowledge_chunk_edits"]
  knowledge_categories["knowledge_categories"]
  knowledge_concept_edges["knowledge_concept_edges"]
  knowledge_entries["knowledge_entries"]
  knowledge_entry_concepts["knowledge_entry_concepts"]
  knowledge_entry_relations["knowledge_entry_relations"]
  knowledge_entry_views["knowledge_entry_views"]
  knowledge_self_assessments["knowledge_self_assessments"]
  learning_progress["learning_progress"]
  learning_track_stages["learning_track_stages"]
  password_reset_tokens["password_reset_tokens"]
  refresh_tokens["refresh_tokens"]
  user_identities["user_identities"]
  learning_progress -->|entry_id| knowledge_entries
  knowledge_entry_concepts -->|entry_id| knowledge_entries
  knowledge_entry_concepts -->|concept_id| knowledge_concepts
  knowledge_concept_edges -->|from_concept_id| knowledge_concepts
  knowledge_concept_edges -->|to_concept_id| knowledge_concepts
  knowledge_entry_views -->|entry_id| knowledge_entries
  refresh_tokens -->|user_id| users
  user_identities -->|user_id| users
  ai_knowledge_chunk_edits -->|entry_id| knowledge_entries
  password_reset_tokens -->|user_id| users
  learning_track_stages -->|entry_id| knowledge_entries
  knowledge_categories -->|parent_id| knowledge_categories
  knowledge_entries -->|category_id| knowledge_categories
  knowledge_entry_relations -->|from_entry_id| knowledge_entries
  knowledge_entry_relations -->|to_entry_id| knowledge_entries
  knowledge_self_assessments -->|entry_id| knowledge_entries
```

## 全部表

| 表 | 迁移 | 外键 |
| --- | --- | --- |
| `ai_conversations` | `V5__create_assistant_tables` | （无） |
| `ai_credit_accounts` | `V11__create_credit_tables` | （无） |
| `ai_credit_ledger` | `V11__create_credit_tables` | （无） |
| `ai_credit_reservations` | `V20261125141000__add_ai_credit_reservations` | （无） |
| `ai_entry_summaries` | `V4__create_ai_tables` | （无） |
| `ai_essay_verifications` | `V20261119103000__create_ai_essay_verifications` | （无） |
| `ai_feedback` | `V20261023140000__create_ai_feedback` | （无） |
| `ai_interview_evaluations` | `V14__create_learner_profiles` | （无） |
| `ai_knowledge_chunk_edits` | `V20261106173000__create_ai_knowledge_chunk_edits` | `entry_id` → `knowledge_entries` |
| `ai_knowledge_chunks` | `V20261104160000__create_ai_knowledge_chunks` | （无） |
| `ai_knowledge_imports` | `V20261106172000__create_ai_knowledge_imports` | （无） |
| `ai_memories_structured` | `V6__create_memory_tables` | （无） |
| `ai_memories_text` | `V6__create_memory_tables` | （无） |
| `ai_memory_candidates` | `V20261028150000__memory_relevance_candidates_and_ttl` | （无） |
| `ai_memory_extraction_jobs` | `V20261102200000__create_memory_extraction_jobs` | （无） |
| `ai_messages` | `V5__create_assistant_tables` | （无） |
| `ai_model_credentials` | `V4__create_ai_tables` | （无） |
| `ai_run_payloads` | `V20261021181500__create_ai_run_payloads` | （无） |
| `ai_run_spans` | `V21__create_ai_telemetry_tables` | （无） |
| `ai_runs` | `V21__create_ai_telemetry_tables` | （无） |
| `ai_user_settings` | `V12__memory_auto_extraction_and_settings` | （无） |
| `camp_attempts` | `V20261021135406__create_camp_tables` | （无） |
| `camp_items` | `V20261021135406__create_camp_tables` | （无） |
| `camp_plans` | `V20261021135406__create_camp_tables` | （无） |
| `camp_programs` | `V20261021135406__create_camp_tables` | （无） |
| `camp_tasks` | `V20261021135406__create_camp_tables` | （无） |
| `code_runs` | `V13__create_code_runs` | （无） |
| `concept_mastery_state` | `V20261022170000__create_question_attempts_and_mastery` | （无） |
| `digest_item_clicks` | `V20261027170000__create_analytics_events` | （无） |
| `digest_items` | `V20261021161000__create_digest_tables` | （无） |
| `digest_weeklies` | `V20261021161000__create_digest_tables` | （无） |
| `knowledge_categories` | `V3__create_knowledge_tables` | `parent_id` → `knowledge_categories` |
| `knowledge_concept_edges` | `V19__create_concept_and_view_tables` | `from_concept_id` → `knowledge_concepts`、`to_concept_id` → `knowledge_concepts` |
| `knowledge_concepts` | `V19__create_concept_and_view_tables` | （无） |
| `knowledge_entries` | `V3__create_knowledge_tables` | `category_id` → `knowledge_categories` |
| `knowledge_entry_concepts` | `V19__create_concept_and_view_tables` | `entry_id` → `knowledge_entries`、`concept_id` → `knowledge_concepts` |
| `knowledge_entry_relations` | `V3__create_knowledge_tables` | `from_entry_id` → `knowledge_entries`、`to_entry_id` → `knowledge_entries` |
| `knowledge_entry_views` | `V19__create_concept_and_view_tables` | `entry_id` → `knowledge_entries` |
| `knowledge_files` | `V3__create_knowledge_tables` | （无） |
| `knowledge_search_log` | `V20261027170000__create_analytics_events` | （无） |
| `knowledge_self_assessments` | `V3__create_knowledge_tables` | `entry_id` → `knowledge_entries` |
| `learner_profiles` | `V14__create_learner_profiles` | （无） |
| `learning_plan_items` | `V20261102120000__create_learning_plan_items` | （无） |
| `learning_progress` | `V18__create_learning_progress` | `entry_id` → `knowledge_entries` |
| `learning_track_stages` | `V22__create_learning_tracks` | `entry_id` → `knowledge_entries` |
| `learning_tracks` | `V22__create_learning_tracks` | （无） |
| `mcp_access_tokens` | `V16__create_mcp_access_tokens` | （无） |
| `mcp_token_usage` | `V20261027160100__create_mcp_token_usage` | （无） |
| `note_books` | `V20261124120000__note_books_tree_links` | （无） |
| `note_links` | `V20261124120000__note_books_tree_links` | （无） |
| `note_reports` | `V9__create_note_report_tables` | （无） |
| `note_shares` | `V8__create_note_share_tables` | （无） |
| `notes` | `V7__create_note_tables` | （无） |
| `ops_diagnoses` | `V20261026180000__create_ops_diagnoses` | （无） |
| `ops_incident_events` | `V20261027140000__create_ops_incidents` | （无） |
| `ops_incidents` | `V20261027140000__create_ops_incidents` | （无） |
| `ops_log_template_buckets` | `V20261119110000__create_ops_log_patterns` | （无） |
| `ops_log_templates` | `V20261119110000__create_ops_log_patterns` | （无） |
| `ops_pattern_anomalies` | `V20261119110000__create_ops_log_patterns` | （无） |
| `ops_postmortems` | `V20261119160000__create_ops_postmortems` | （无） |
| `paper_answers` | `V20261118161000__create_papers` | （无） |
| `paper_items` | `V20261118161000__create_papers` | （无） |
| `papers` | `V20261118161000__create_papers` | （无） |
| `password_reset_tokens` | `V20261119150000__create_password_reset_tokens` | `user_id` → `users` |
| `question_attempts` | `V20261022170000__create_question_attempts_and_mastery` | （无） |
| `question_concepts` | `V20261022170000__create_question_attempts_and_mastery` | （无） |
| `question_difficulty` | `V20261022170000__create_question_attempts_and_mastery` | （无） |
| `question_index` | `V20261118160000__create_question_index` | （无） |
| `refresh_tokens` | `V1__create_account_tables` | `user_id` → `users` |
| `resume_documents` | `V15__create_resume_tables` | （无） |
| `resume_edit_history` | `V15__create_resume_tables` | （无） |
| `resume_proposals` | `V15__create_resume_tables` | （无） |
| `resume_versions` | `V15__create_resume_tables` | （无） |
| `review_sessions` | `V20261023120000__create_review_sessions` | （无） |
| `self_assessment_checks` | `V20261208170500__create_self_assessment_checks` | （无） |
| `sql_dataset_reports` | `V20261023110000__create_sql_dataset_tables` | （无） |
| `sql_datasets` | `V20261023110000__create_sql_dataset_tables` | （无） |
| `user_home_layout` | `V20261125100000__create_user_home_layout` | （无） |
| `user_identities` | `V20261023150000__oauth_identities` | `user_id` → `users` |
| `users` | `V1__create_account_tables` | （无） |
