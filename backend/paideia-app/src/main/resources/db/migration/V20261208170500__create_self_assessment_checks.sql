-- 「懂了」提取验证的账本（WORK-093）。
--
-- `knowledge_self_assessments` 只记用户**现在怎么说**（懂了／还不懂），没有任何对照；
-- 而这条主观标记随后被概念掌握度当成一路证据用。这张表记**用户这么说的那一刻，实测是什么结果**：
-- 自评与实测的配对样本，是这个功能唯一要攒下来的资产，所以只追加、不更新、不删历史。
--
-- 与 `question_attempts` 的分工：那张表记「一次作答」，这张表记「一次验证」——
-- 一次验证必然包含一次作答，但反过来不成立（刷题、复习都不经过自评）。
-- 两张表都存 fingerprint：题目内容一改，旧统计就不会套到新题上。
--
-- 只建结构、不插业务数据（MigrationSeedOverlapTest 守着）。
-- 时间由应用给（与 question_attempts 一致），不用数据库默认值：测试要能固定时间。
-- 不建外键：与 question_attempts 同一口径，注销清理由 KnowledgeUserDeletionListener 按 user_id 删。

CREATE TABLE self_assessment_checks (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id        BIGINT UNSIGNED NOT NULL,
  entry_id       BIGINT UNSIGNED NOT NULL,
  -- 验证发生时用户的标记；目前只会是 understood（只验「懂了」）
  level_at_check VARCHAR(16)     NOT NULL,
  block_key      VARCHAR(64)     NOT NULL,
  question_key   VARCHAR(128)    NOT NULL,
  -- 题干 + 选项 + 答案的 SHA-256，与 question_attempts.fingerprint 同一算法
  fingerprint    CHAR(64)        NOT NULL,
  -- embedded = 条目正文自带的 quiz 围栏；ai = 模型现场出题（本期不做，见 requirements.md 非目标）
  source         VARCHAR(16)     NOT NULL,
  correct        TINYINT(1)      NOT NULL,
  latency_ms     INT             NOT NULL,
  -- 判定方：server = 服务端按正文判定，与 question_attempts.judged_by 同一口径
  judged_by      VARCHAR(16)     NOT NULL,
  created_at     DATETIME(3)     NOT NULL,
  PRIMARY KEY (id),
  KEY idx_check_user_time (user_id, created_at),
  KEY idx_check_user_entry (user_id, entry_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
