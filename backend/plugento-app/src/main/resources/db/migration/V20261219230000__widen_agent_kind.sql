-- runtime_kind / agent_kind 可能是运行底座 key（如 claude-code / codex / pi 或自定义 key），放宽长度。
ALTER TABLE sessions MODIFY COLUMN agent_kind VARCHAR(64) NOT NULL DEFAULT 'NATIVE';
ALTER TABLE runs MODIFY COLUMN agent_kind VARCHAR(64) NOT NULL DEFAULT 'NATIVE';
