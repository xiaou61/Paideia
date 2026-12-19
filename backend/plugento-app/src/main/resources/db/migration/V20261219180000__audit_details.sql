-- 审计详情：记录脱敏后的请求参数与字段级变更前后差异
ALTER TABLE audit_logs
  ADD COLUMN request_json TEXT NULL AFTER path,
  ADD COLUMN changes_json TEXT NULL AFTER request_json;
