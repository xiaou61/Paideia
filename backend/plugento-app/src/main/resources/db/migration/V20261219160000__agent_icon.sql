-- Agent 图标支持上传图片 URL（默认仍可使用 emoji）
ALTER TABLE agent_profiles MODIFY COLUMN icon VARCHAR(255) NULL;
