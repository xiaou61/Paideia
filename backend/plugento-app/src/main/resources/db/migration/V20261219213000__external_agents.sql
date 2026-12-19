-- 可选外部 Agent 运行时：连接器配置、会话/运行归属类型。
CREATE TABLE agent_runtimes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    workspace_id BIGINT NOT NULL,
    runtime_key VARCHAR(64) NOT NULL,
    name VARCHAR(120) NOT NULL,
    icon VARCHAR(255) NULL,
    category VARCHAR(60) NULL,
    description VARCHAR(500) NULL,
    protocol VARCHAR(32) NOT NULL DEFAULT 'ACP',
    command_json TEXT NOT NULL,
    env_json TEXT NULL,
    secret_env_enc TEXT NULL,
    sandbox_mode VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    sandbox_image VARCHAR(255) NULL,
    permission_mode VARCHAR(24) NOT NULL DEFAULT 'WORKSPACE_WRITE',
    enabled TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    UNIQUE KEY uk_agent_runtimes_workspace_key (workspace_id, runtime_key),
    KEY idx_agent_runtimes_workspace_enabled (workspace_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE sessions
    ADD COLUMN agent_kind VARCHAR(16) NOT NULL DEFAULT 'NATIVE' AFTER agent_profile_id,
    ADD COLUMN external_runtime_id BIGINT NULL AFTER agent_kind;

ALTER TABLE runs
    ADD COLUMN agent_kind VARCHAR(16) NOT NULL DEFAULT 'NATIVE' AFTER agent_profile_id,
    ADD COLUMN external_runtime_id BIGINT NULL AFTER agent_kind;
