-- Agent 可选择运行底座：NATIVE 为 Plugento 内置执行，其余值为 agent_runtimes.runtime_key（Docker 云端沙箱中的外部 Agent 底座）。
ALTER TABLE agent_profiles
    ADD COLUMN runtime_kind VARCHAR(64) NOT NULL DEFAULT 'NATIVE' AFTER category;
