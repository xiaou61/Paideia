-- Agent 市场：为 Agent Profile 增加分类，用于市场分组展示（icon / skill_keys_json 已在初始表中预留）
ALTER TABLE agent_profiles ADD COLUMN category VARCHAR(64) NOT NULL DEFAULT '通用' AFTER description;
