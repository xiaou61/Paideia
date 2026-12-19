package store

import (
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	_ "modernc.org/sqlite"

	"github.com/xiaou61/plugento/gateway/internal/domain"
)

var ErrNotFound = errors.New("not found")

type Store struct {
	db *sql.DB
}

const schema = `
CREATE TABLE IF NOT EXISTS providers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  kind TEXT NOT NULL DEFAULT 'openai',
  base_url TEXT NOT NULL,
  timeout_seconds INTEGER NOT NULL DEFAULT 120,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS provider_keys (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  provider_id INTEGER NOT NULL REFERENCES providers(id) ON DELETE CASCADE,
  name TEXT NOT NULL,
  api_key_enc TEXT NOT NULL,
  key_prefix TEXT NOT NULL DEFAULT '',
  weight INTEGER NOT NULL DEFAULT 1,
  enabled INTEGER NOT NULL DEFAULT 1,
  cooldown_until TEXT NULL,
  last_error TEXT NULL,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS models (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  alias TEXT NOT NULL UNIQUE,
  context_window INTEGER NOT NULL DEFAULT 128000,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS model_routes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  model_id INTEGER NOT NULL REFERENCES models(id) ON DELETE CASCADE,
  provider_id INTEGER NOT NULL REFERENCES providers(id) ON DELETE CASCADE,
  upstream_model TEXT NOT NULL,
  priority INTEGER NOT NULL DEFAULT 100,
  weight INTEGER NOT NULL DEFAULT 1,
  enabled INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS client_keys (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  key_hash TEXT NOT NULL UNIQUE,
  key_prefix TEXT NOT NULL,
  allowed_models_json TEXT NOT NULL DEFAULT '[]',
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS request_logs (
  id TEXT PRIMARY KEY,
  ts TEXT NOT NULL,
  path TEXT NOT NULL,
  client_name TEXT NOT NULL DEFAULT '',
  client_key_id INTEGER NULL,
  requested_model TEXT NOT NULL DEFAULT '',
  provider_id INTEGER NULL,
  provider_name TEXT NOT NULL DEFAULT '',
  key_id INTEGER NULL,
  key_name TEXT NOT NULL DEFAULT '',
  upstream_model TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL,
  http_status INTEGER NOT NULL DEFAULT 0,
  error TEXT NOT NULL DEFAULT '',
  prompt_tokens INTEGER NOT NULL DEFAULT 0,
  completion_tokens INTEGER NOT NULL DEFAULT 0,
  cached_tokens INTEGER NOT NULL DEFAULT 0,
  ttft_ms INTEGER NOT NULL DEFAULT 0,
  duration_ms INTEGER NOT NULL DEFAULT 0,
  speed_tps REAL NOT NULL DEFAULT 0,
  reroutes INTEGER NOT NULL DEFAULT 0,
  stream INTEGER NOT NULL DEFAULT 0,
  breakdown_json TEXT NOT NULL DEFAULT '{}',
  route_trace_json TEXT NOT NULL DEFAULT '[]'
);
CREATE INDEX IF NOT EXISTS idx_request_logs_ts ON request_logs(ts DESC);
`

func Open(dbPath string) (*Store, error) {
	if err := os.MkdirAll(filepath.Dir(dbPath), 0o755); err != nil {
		return nil, err
	}
	dsn := "file:" + filepath.ToSlash(dbPath) + "?_pragma=busy_timeout(5000)&_pragma=journal_mode(WAL)&_pragma=foreign_keys(1)"
	db, err := sql.Open("sqlite", dsn)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(4)
	if _, err := db.Exec(schema); err != nil {
		_ = db.Close()
		return nil, fmt.Errorf("init schema: %w", err)
	}
	return &Store{db: db}, nil
}

func (s *Store) Close() error { return s.db.Close() }

func nowText() string { return time.Now().UTC().Format(time.RFC3339Nano) }

func parseTime(value string) time.Time {
	t, _ := time.Parse(time.RFC3339Nano, value)
	return t
}

func boolInt(v bool) int {
	if v {
		return 1
	}
	return 0
}

// ---------- Providers ----------

type ProviderInput struct {
	Name           string
	Kind           string
	BaseURL        string
	TimeoutSeconds *int
	Enabled        *bool
}

func (s *Store) ListProviders() ([]domain.Provider, error) {
	rows, err := s.db.Query(`SELECT id, name, kind, base_url, timeout_seconds, enabled, created_at, updated_at
		FROM providers ORDER BY id ASC`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := make([]domain.Provider, 0)
	for rows.Next() {
		var p domain.Provider
		var enabled int
		var created, updated string
		if err := rows.Scan(&p.ID, &p.Name, &p.Kind, &p.BaseURL, &p.TimeoutSeconds, &enabled, &created, &updated); err != nil {
			return nil, err
		}
		p.Enabled = enabled == 1
		p.CreatedAt = parseTime(created)
		p.UpdatedAt = parseTime(updated)
		out = append(out, p)
	}
	return out, rows.Err()
}

func (s *Store) GetProvider(id int64) (domain.Provider, error) {
	var p domain.Provider
	var enabled int
	var created, updated string
	err := s.db.QueryRow(`SELECT id, name, kind, base_url, timeout_seconds, enabled, created_at, updated_at
		FROM providers WHERE id = ?`, id).
		Scan(&p.ID, &p.Name, &p.Kind, &p.BaseURL, &p.TimeoutSeconds, &enabled, &created, &updated)
	if errors.Is(err, sql.ErrNoRows) {
		return p, ErrNotFound
	}
	if err != nil {
		return p, err
	}
	p.Enabled = enabled == 1
	p.CreatedAt = parseTime(created)
	p.UpdatedAt = parseTime(updated)
	return p, nil
}

func (s *Store) CreateProvider(in ProviderInput) (domain.Provider, error) {
	now := nowText()
	timeout := 120
	if in.TimeoutSeconds != nil && *in.TimeoutSeconds > 0 {
		timeout = *in.TimeoutSeconds
	}
	enabled := true
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	kind := strings.TrimSpace(in.Kind)
	if kind == "" {
		kind = "openai"
	}
	res, err := s.db.Exec(`INSERT INTO providers (name, kind, base_url, timeout_seconds, enabled, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?)`, strings.TrimSpace(in.Name), kind, strings.TrimRight(strings.TrimSpace(in.BaseURL), "/"),
		timeout, boolInt(enabled), now, now)
	if err != nil {
		return domain.Provider{}, err
	}
	id, _ := res.LastInsertId()
	return s.GetProvider(id)
}

func (s *Store) UpdateProvider(id int64, in ProviderInput) (domain.Provider, error) {
	cur, err := s.GetProvider(id)
	if err != nil {
		return domain.Provider{}, err
	}
	if strings.TrimSpace(in.Name) != "" {
		cur.Name = strings.TrimSpace(in.Name)
	}
	if strings.TrimSpace(in.Kind) != "" {
		cur.Kind = strings.TrimSpace(in.Kind)
	}
	if strings.TrimSpace(in.BaseURL) != "" {
		cur.BaseURL = strings.TrimRight(strings.TrimSpace(in.BaseURL), "/")
	}
	if in.TimeoutSeconds != nil && *in.TimeoutSeconds > 0 {
		cur.TimeoutSeconds = *in.TimeoutSeconds
	}
	if in.Enabled != nil {
		cur.Enabled = *in.Enabled
	}
	now := nowText()
	if _, err := s.db.Exec(`UPDATE providers SET name = ?, kind = ?, base_url = ?, timeout_seconds = ?, enabled = ?, updated_at = ?
		WHERE id = ?`, cur.Name, cur.Kind, cur.BaseURL, cur.TimeoutSeconds, boolInt(cur.Enabled), now, id); err != nil {
		return domain.Provider{}, err
	}
	return s.GetProvider(id)
}

func (s *Store) DeleteProvider(id int64) error {
	res, err := s.db.Exec(`DELETE FROM providers WHERE id = ?`, id)
	if err != nil {
		return err
	}
	n, _ := res.RowsAffected()
	if n == 0 {
		return ErrNotFound
	}
	return nil
}

// ---------- Provider Keys ----------

func (s *Store) ListKeys() ([]domain.ProviderKey, error) {
	rows, err := s.db.Query(`SELECT id, provider_id, name, api_key_enc, key_prefix, weight, enabled,
		cooldown_until, COALESCE(last_error, ''), created_at, updated_at FROM provider_keys ORDER BY id ASC`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := make([]domain.ProviderKey, 0)
	for rows.Next() {
		var k domain.ProviderKey
		var enabled int
		var cooldown sql.NullString
		var created, updated string
		if err := rows.Scan(&k.ID, &k.ProviderID, &k.Name, &k.APIKeyEnc, &k.KeyPrefix, &k.Weight, &enabled,
			&cooldown, &k.LastError, &created, &updated); err != nil {
			return nil, err
		}
		k.Enabled = enabled == 1
		if cooldown.Valid && cooldown.String != "" {
			t := parseTime(cooldown.String)
			k.CooldownUntil = &t
		}
		k.CreatedAt = parseTime(created)
		k.UpdatedAt = parseTime(updated)
		out = append(out, k)
	}
	return out, rows.Err()
}

func (s *Store) GetKey(id int64) (domain.ProviderKey, error) {
	keys, err := s.ListKeys()
	if err != nil {
		return domain.ProviderKey{}, err
	}
	for _, k := range keys {
		if k.ID == id {
			return k, nil
		}
	}
	return domain.ProviderKey{}, ErrNotFound
}

func (s *Store) CreateKey(providerID int64, name, apiKeyEnc, prefix string, weight int, enabled bool) (domain.ProviderKey, error) {
	if weight <= 0 {
		weight = 1
	}
	now := nowText()
	res, err := s.db.Exec(`INSERT INTO provider_keys (provider_id, name, api_key_enc, key_prefix, weight, enabled, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?)`, providerID, name, apiKeyEnc, prefix, weight, boolInt(enabled), now, now)
	if err != nil {
		return domain.ProviderKey{}, err
	}
	id, _ := res.LastInsertId()
	return s.GetKey(id)
}

func (s *Store) UpdateKey(id, providerID int64, name, apiKeyEnc, prefix string, weight int, enabled bool, clearCooldown bool) (domain.ProviderKey, error) {
	if weight <= 0 {
		weight = 1
	}
	now := nowText()
	if clearCooldown {
		_, err := s.db.Exec(`UPDATE provider_keys SET provider_id = ?, name = ?, api_key_enc = ?, key_prefix = ?, weight = ?,
			enabled = ?, cooldown_until = NULL, last_error = NULL, updated_at = ? WHERE id = ?`,
			providerID, name, apiKeyEnc, prefix, weight, boolInt(enabled), now, id)
		if err != nil {
			return domain.ProviderKey{}, err
		}
	} else {
		_, err := s.db.Exec(`UPDATE provider_keys SET provider_id = ?, name = ?, api_key_enc = ?, key_prefix = ?, weight = ?,
			enabled = ?, updated_at = ? WHERE id = ?`, providerID, name, apiKeyEnc, prefix, weight, boolInt(enabled), now, id)
		if err != nil {
			return domain.ProviderKey{}, err
		}
	}
	return s.GetKey(id)
}

func (s *Store) DeleteKey(id int64) error {
	res, err := s.db.Exec(`DELETE FROM provider_keys WHERE id = ?`, id)
	if err != nil {
		return err
	}
	n, _ := res.RowsAffected()
	if n == 0 {
		return ErrNotFound
	}
	return nil
}

// ---------- Models & Routes ----------

type RouteInput struct {
	ProviderID    int64  `json:"providerId"`
	UpstreamModel string `json:"upstreamModel"`
	Priority      int    `json:"priority"`
	Weight        int    `json:"weight"`
	Enabled       bool   `json:"enabled"`
}

func (s *Store) ListModels() ([]domain.Model, error) {
	rows, err := s.db.Query(`SELECT id, alias, context_window, enabled, created_at, updated_at FROM models ORDER BY id ASC`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	models := make([]domain.Model, 0)
	index := make(map[int64]int)
	for rows.Next() {
		var m domain.Model
		var enabled int
		var created, updated string
		if err := rows.Scan(&m.ID, &m.Alias, &m.ContextWindow, &enabled, &created, &updated); err != nil {
			return nil, err
		}
		m.Enabled = enabled == 1
		m.CreatedAt = parseTime(created)
		m.UpdatedAt = parseTime(updated)
		index[m.ID] = len(models)
		models = append(models, m)
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	rrows, err := s.db.Query(`SELECT r.id, r.model_id, r.provider_id, COALESCE(p.name, ''), r.upstream_model,
		r.priority, r.weight, r.enabled
		FROM model_routes r LEFT JOIN providers p ON p.id = r.provider_id
		ORDER BY r.model_id ASC, r.priority ASC, r.id ASC`)
	if err != nil {
		return nil, err
	}
	defer rrows.Close()
	for rrows.Next() {
		var r domain.Route
		var enabled int
		if err := rrows.Scan(&r.ID, &r.ModelID, &r.ProviderID, &r.ProviderName, &r.UpstreamModel,
			&r.Priority, &r.Weight, &enabled); err != nil {
			return nil, err
		}
		r.Enabled = enabled == 1
		if i, ok := index[r.ModelID]; ok {
			models[i].Routes = append(models[i].Routes, r)
		}
	}
	if err := rrows.Err(); err != nil {
		return nil, err
	}
	for i := range models {
		if models[i].Routes == nil {
			models[i].Routes = []domain.Route{}
		}
	}
	return models, nil
}

func (s *Store) GetModel(id int64) (domain.Model, error) {
	models, err := s.ListModels()
	if err != nil {
		return domain.Model{}, err
	}
	for _, m := range models {
		if m.ID == id {
			return m, nil
		}
	}
	return domain.Model{}, ErrNotFound
}

func validateRoutes(tx *sql.Tx, routes []RouteInput) error {
	for _, r := range routes {
		if strings.TrimSpace(r.UpstreamModel) == "" {
			return errors.New("上游模型名称不能为空")
		}
		var exists int
		if err := tx.QueryRow(`SELECT COUNT(*) FROM providers WHERE id = ?`, r.ProviderID).Scan(&exists); err != nil {
			return err
		}
		if exists == 0 {
			return fmt.Errorf("Provider %d 不存在", r.ProviderID)
		}
	}
	return nil
}

func insertRoutes(tx *sql.Tx, modelID int64, routes []RouteInput) error {
	for _, r := range routes {
		priority := r.Priority
		if priority <= 0 {
			priority = 100
		}
		weight := r.Weight
		if weight <= 0 {
			weight = 1
		}
		if _, err := tx.Exec(`INSERT INTO model_routes (model_id, provider_id, upstream_model, priority, weight, enabled)
			VALUES (?, ?, ?, ?, ?, ?)`, modelID, r.ProviderID, strings.TrimSpace(r.UpstreamModel), priority, weight, boolInt(r.Enabled)); err != nil {
			return err
		}
	}
	return nil
}

func (s *Store) CreateModel(alias string, contextWindow int, enabled bool, routes []RouteInput) (domain.Model, error) {
	tx, err := s.db.Begin()
	if err != nil {
		return domain.Model{}, err
	}
	defer func() { _ = tx.Rollback() }()
	now := nowText()
	res, err := tx.Exec(`INSERT INTO models (alias, context_window, enabled, created_at, updated_at) VALUES (?, ?, ?, ?, ?)`,
		strings.TrimSpace(alias), contextWindow, boolInt(enabled), now, now)
	if err != nil {
		return domain.Model{}, err
	}
	id, _ := res.LastInsertId()
	if err := validateRoutes(tx, routes); err != nil {
		return domain.Model{}, err
	}
	if err := insertRoutes(tx, id, routes); err != nil {
		return domain.Model{}, err
	}
	if err := tx.Commit(); err != nil {
		return domain.Model{}, err
	}
	return s.GetModel(id)
}

func (s *Store) UpdateModel(id int64, alias string, contextWindow int, enabled bool, routes []RouteInput) (domain.Model, error) {
	if _, err := s.GetModel(id); err != nil {
		return domain.Model{}, err
	}
	tx, err := s.db.Begin()
	if err != nil {
		return domain.Model{}, err
	}
	defer func() { _ = tx.Rollback() }()
	if err := validateRoutes(tx, routes); err != nil {
		return domain.Model{}, err
	}
	now := nowText()
	if _, err := tx.Exec(`UPDATE models SET alias = ?, context_window = ?, enabled = ?, updated_at = ? WHERE id = ?`,
		strings.TrimSpace(alias), contextWindow, boolInt(enabled), now, id); err != nil {
		return domain.Model{}, err
	}
	if _, err := tx.Exec(`DELETE FROM model_routes WHERE model_id = ?`, id); err != nil {
		return domain.Model{}, err
	}
	if err := insertRoutes(tx, id, routes); err != nil {
		return domain.Model{}, err
	}
	if err := tx.Commit(); err != nil {
		return domain.Model{}, err
	}
	return s.GetModel(id)
}

func (s *Store) DeleteModel(id int64) error {
	res, err := s.db.Exec(`DELETE FROM models WHERE id = ?`, id)
	if err != nil {
		return err
	}
	n, _ := res.RowsAffected()
	if n == 0 {
		return ErrNotFound
	}
	return nil
}

// ---------- Client Keys ----------

func (s *Store) ListClientKeys() ([]domain.ClientKey, error) {
	rows, err := s.db.Query(`SELECT id, name, key_hash, key_prefix, allowed_models_json, enabled, created_at, updated_at
		FROM client_keys ORDER BY id ASC`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := make([]domain.ClientKey, 0)
	for rows.Next() {
		var k domain.ClientKey
		var enabled int
		var allowed, created, updated string
		if err := rows.Scan(&k.ID, &k.Name, &k.KeyHash, &k.KeyPrefix, &allowed, &enabled, &created, &updated); err != nil {
			return nil, err
		}
		k.Enabled = enabled == 1
		k.AllowedJSON = allowed
		_ = json.Unmarshal([]byte(allowed), &k.AllowedModels)
		if k.AllowedModels == nil {
			k.AllowedModels = []string{}
		}
		k.CreatedAt = parseTime(created)
		k.UpdatedAt = parseTime(updated)
		out = append(out, k)
	}
	return out, rows.Err()
}

func (s *Store) GetClientKey(id int64) (domain.ClientKey, error) {
	keys, err := s.ListClientKeys()
	if err != nil {
		return domain.ClientKey{}, err
	}
	for _, k := range keys {
		if k.ID == id {
			return k, nil
		}
	}
	return domain.ClientKey{}, ErrNotFound
}

func (s *Store) CreateClientKey(name, hash, prefix string, allowed []string, enabled bool) (domain.ClientKey, error) {
	now := nowText()
	raw, _ := json.Marshal(nonNilStrings(allowed))
	res, err := s.db.Exec(`INSERT INTO client_keys (name, key_hash, key_prefix, allowed_models_json, enabled, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?)`, name, hash, prefix, string(raw), boolInt(enabled), now, now)
	if err != nil {
		return domain.ClientKey{}, err
	}
	id, _ := res.LastInsertId()
	return s.GetClientKey(id)
}

func (s *Store) UpdateClientKey(id int64, name string, allowed []string, enabled bool) (domain.ClientKey, error) {
	if _, err := s.GetClientKey(id); err != nil {
		return domain.ClientKey{}, err
	}
	raw, _ := json.Marshal(nonNilStrings(allowed))
	now := nowText()
	if _, err := s.db.Exec(`UPDATE client_keys SET name = ?, allowed_models_json = ?, enabled = ?, updated_at = ? WHERE id = ?`,
		name, string(raw), boolInt(enabled), now, id); err != nil {
		return domain.ClientKey{}, err
	}
	return s.GetClientKey(id)
}

func (s *Store) DeleteClientKey(id int64) error {
	res, err := s.db.Exec(`DELETE FROM client_keys WHERE id = ?`, id)
	if err != nil {
		return err
	}
	n, _ := res.RowsAffected()
	if n == 0 {
		return ErrNotFound
	}
	return nil
}

func nonNilStrings(v []string) []string {
	if v == nil {
		return []string{}
	}
	return v
}

// ---------- Request logs ----------

func (s *Store) InsertRequestLog(log domain.RequestLog) error {
	breakdownJSON := "{}"
	if log.Breakdown != nil {
		if raw, err := json.Marshal(log.Breakdown); err == nil {
			breakdownJSON = string(raw)
		}
	}
	traceJSON := "[]"
	if raw, err := json.Marshal(log.RouteTrace); err == nil {
		traceJSON = string(raw)
	}
	_, err := s.db.Exec(`INSERT OR REPLACE INTO request_logs
		(id, ts, path, client_name, client_key_id, requested_model, provider_id, provider_name, key_id, key_name,
		 upstream_model, status, http_status, error, prompt_tokens, completion_tokens, cached_tokens, ttft_ms,
		 duration_ms, speed_tps, reroutes, stream, breakdown_json, route_trace_json)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
		log.ID, log.TS.UTC().Format(time.RFC3339Nano), log.Path, log.ClientName, log.ClientKeyID, log.RequestedModel,
		log.ProviderID, log.ProviderName, log.KeyID, log.KeyName, log.UpstreamModel, log.Status, log.HTTPStatus,
		log.Error, log.PromptTokens, log.CompletionTokens, log.CachedTokens, log.TTFTMs, log.DurationMs, log.SpeedTPS,
		log.Reroutes, boolInt(log.Stream), breakdownJSON, traceJSON)
	return err
}

func scanRequestLog(scanner interface{ Scan(...any) error }, withDetail bool) (domain.RequestLog, error) {
	var l domain.RequestLog
	var ts, breakdown, trace string
	var clientKeyID, providerID, keyID sql.NullInt64
	var stream int
	if err := scanner.Scan(&l.ID, &ts, &l.Path, &l.ClientName, &clientKeyID, &l.RequestedModel,
		&providerID, &l.ProviderName, &keyID, &l.KeyName, &l.UpstreamModel, &l.Status, &l.HTTPStatus,
		&l.Error, &l.PromptTokens, &l.CompletionTokens, &l.CachedTokens, &l.TTFTMs, &l.DurationMs, &l.SpeedTPS,
		&l.Reroutes, &stream, &breakdown, &trace); err != nil {
		return l, err
	}
	l.TS = parseTime(ts)
	l.Stream = stream == 1
	if clientKeyID.Valid {
		v := clientKeyID.Int64
		l.ClientKeyID = &v
	}
	if providerID.Valid {
		v := providerID.Int64
		l.ProviderID = &v
	}
	if keyID.Valid {
		v := keyID.Int64
		l.KeyID = &v
	}
	if withDetail {
		var b domain.Breakdown
		if json.Unmarshal([]byte(breakdown), &b) == nil {
			l.Breakdown = &b
		}
		var t []domain.RouteAttempt
		if json.Unmarshal([]byte(trace), &t) == nil {
			l.RouteTrace = t
		}
	}
	return l, nil
}

const logColumns = `id, ts, path, client_name, client_key_id, requested_model, provider_id, provider_name, key_id, key_name,
 upstream_model, status, http_status, error, prompt_tokens, completion_tokens, cached_tokens, ttft_ms,
 duration_ms, speed_tps, reroutes, stream, breakdown_json, route_trace_json`

func (s *Store) ListRequestLogs(page, size int, status, model string) ([]domain.RequestLog, int, error) {
	where := []string{"1=1"}
	args := make([]any, 0)
	if status != "" {
		where = append(where, "status = ?")
		args = append(args, status)
	}
	if model != "" {
		where = append(where, "(requested_model LIKE ? OR upstream_model LIKE ?)")
		args = append(args, "%"+model+"%", "%"+model+"%")
	}
	whereSQL := strings.Join(where, " AND ")
	var total int
	countArgs := append([]any{}, args...)
	if err := s.db.QueryRow("SELECT COUNT(*) FROM request_logs WHERE "+whereSQL, countArgs...).Scan(&total); err != nil {
		return nil, 0, err
	}
	queryArgs := append(append([]any{}, args...), size, (page-1)*size)
	rows, err := s.db.Query("SELECT "+logColumns+" FROM request_logs WHERE "+whereSQL+
		" ORDER BY ts DESC, id DESC LIMIT ? OFFSET ?", queryArgs...)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()
	out := make([]domain.RequestLog, 0)
	for rows.Next() {
		l, err := scanRequestLog(rows, false)
		if err != nil {
			return nil, 0, err
		}
		out = append(out, l)
	}
	return out, total, rows.Err()
}

func (s *Store) GetRequestLog(id string) (domain.RequestLog, error) {
	row := s.db.QueryRow("SELECT "+logColumns+" FROM request_logs WHERE id = ?", id)
	l, err := scanRequestLog(row, true)
	if errors.Is(err, sql.ErrNoRows) {
		return l, ErrNotFound
	}
	return l, err
}

type Stats struct {
	Total            int64   `json:"total"`
	Completed        int64   `json:"completed"`
	Failed           int64   `json:"failed"`
	Reroutes         int64   `json:"reroutes"`
	PromptTokens     int64   `json:"promptTokens"`
	CompletionTokens int64   `json:"completionTokens"`
	CachedTokens     int64   `json:"cachedTokens"`
	AvgDurationMs    float64 `json:"avgDurationMs"`
}

func (s *Store) RequestStats() (Stats, error) {
	var st Stats
	err := s.db.QueryRow(`SELECT COUNT(*),
		COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0),
		COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0),
		COALESCE(SUM(reroutes), 0),
		COALESCE(SUM(prompt_tokens), 0),
		COALESCE(SUM(completion_tokens), 0),
		COALESCE(SUM(cached_tokens), 0),
		COALESCE(AVG(duration_ms), 0)
		FROM request_logs`).Scan(&st.Total, &st.Completed, &st.Failed, &st.Reroutes,
		&st.PromptTokens, &st.CompletionTokens, &st.CachedTokens, &st.AvgDurationMs)
	return st, err
}
