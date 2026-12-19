package gateway

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"io"
	"net/http"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"github.com/xiaou61/plugento/gateway/internal/config"
	"github.com/xiaou61/plugento/gateway/internal/crypto"
	"github.com/xiaou61/plugento/gateway/internal/domain"
	"github.com/xiaou61/plugento/gateway/internal/hub"
	"github.com/xiaou61/plugento/gateway/internal/store"
	"github.com/xiaou61/plugento/gateway/internal/web"
)

type RuntimeKey struct {
	domain.ProviderKey
	APIKey string
}

type RuntimeModel struct {
	ID            int64
	Alias         string
	ContextWindow int
	Routes        []domain.Route
}

type RuntimeClientKey struct {
	domain.ClientKey
	Allowed map[string]bool
}

type Snapshot struct {
	Providers     map[int64]domain.Provider
	KeysByProvider map[int64][]RuntimeKey
	Models        map[string]RuntimeModel
	ModelList     []RuntimeModel
	ClientKeys    map[string]RuntimeClientKey
}

type keyHealth struct {
	cooldownUntil time.Time
	lastError     string
}

type Gateway struct {
	cfg   config.Config
	store *store.Store
	box   *crypto.Box
	hub   *hub.Hub
	snap  atomic.Pointer[Snapshot]

	healthMu sync.Mutex
	health   map[int64]*keyHealth
	rrMu     sync.Mutex
	rr       map[int64]uint64

	logCh chan domain.RequestLog
	active atomic.Int64
}

func New(cfg config.Config, st *store.Store, box *crypto.Box, h *hub.Hub) (*Gateway, error) {
	g := &Gateway{
		cfg:    cfg,
		store:  st,
		box:    box,
		hub:    h,
		health: make(map[int64]*keyHealth),
		rr:     make(map[int64]uint64),
		logCh:  make(chan domain.RequestLog, 2048),
	}
	if err := g.Reload(); err != nil {
		return nil, err
	}
	go g.logWorker()
	return g, nil
}

func (g *Gateway) Hub() *hub.Hub { return g.hub }

func (g *Gateway) Reload() error {
	providers, err := g.store.ListProviders()
	if err != nil {
		return err
	}
	keys, err := g.store.ListKeys()
	if err != nil {
		return err
	}
	models, err := g.store.ListModels()
	if err != nil {
		return err
	}
	clientKeys, err := g.store.ListClientKeys()
	if err != nil {
		return err
	}
	snap := &Snapshot{
		Providers:      make(map[int64]domain.Provider),
		KeysByProvider: make(map[int64][]RuntimeKey),
		Models:         make(map[string]RuntimeModel),
		ClientKeys:     make(map[string]RuntimeClientKey),
	}
	for _, p := range providers {
		snap.Providers[p.ID] = p
	}
	for _, k := range keys {
		if !k.Enabled {
			continue
		}
		plain, err := g.box.Decrypt(k.APIKeyEnc)
		if err != nil {
			continue
		}
		snap.KeysByProvider[k.ProviderID] = append(snap.KeysByProvider[k.ProviderID], RuntimeKey{ProviderKey: k, APIKey: plain})
	}
	for _, m := range models {
		if !m.Enabled {
			continue
		}
		routes := make([]domain.Route, 0, len(m.Routes))
		for _, r := range m.Routes {
			if r.Enabled {
				routes = append(routes, r)
			}
		}
		sort.SliceStable(routes, func(i, j int) bool {
			if routes[i].Priority == routes[j].Priority {
				return routes[i].ID < routes[j].ID
			}
			return routes[i].Priority < routes[j].Priority
		})
		rm := RuntimeModel{ID: m.ID, Alias: m.Alias, ContextWindow: m.ContextWindow, Routes: routes}
		snap.Models[m.Alias] = rm
		snap.ModelList = append(snap.ModelList, rm)
	}
	for _, ck := range clientKeys {
		allowed := make(map[string]bool)
		for _, alias := range ck.AllowedModels {
			allowed[alias] = true
		}
		snap.ClientKeys[ck.KeyHash] = RuntimeClientKey{ClientKey: ck, Allowed: allowed}
	}
	sort.Slice(snap.ModelList, func(i, j int) bool { return snap.ModelList[i].Alias < snap.ModelList[j].Alias })
	g.snap.Store(snap)
	return nil
}

func (g *Gateway) snapshot() *Snapshot {
	s := g.snap.Load()
	if s == nil {
		return &Snapshot{
			Providers:      map[int64]domain.Provider{},
			KeysByProvider: map[int64][]RuntimeKey{},
			Models:         map[string]RuntimeModel{},
			ClientKeys:     map[string]RuntimeClientKey{},
		}
	}
	return s
}

// ---------- Key health ----------

func (g *Gateway) markKeyFailure(keyID int64, status int, msg string, retryAfter time.Duration) {
	now := time.Now()
	var cooldown time.Duration
	switch {
	case status == 401 || status == 403:
		cooldown = 10 * time.Minute
	case status == 429:
		cooldown = retryAfter
		if cooldown <= 0 {
			cooldown = 30 * time.Second
		}
		if cooldown > 5*time.Minute {
			cooldown = 5 * time.Minute
		}
	default:
		cooldown = 15 * time.Second
	}
	g.healthMu.Lock()
	defer g.healthMu.Unlock()
	g.health[keyID] = &keyHealth{cooldownUntil: now.Add(cooldown), lastError: truncate(msg, 300)}
}

func (g *Gateway) markKeySuccess(keyID int64) {
	g.healthMu.Lock()
	defer g.healthMu.Unlock()
	delete(g.health, keyID)
}

func (g *Gateway) clearKeyHealth(keyID int64) {
	g.markKeySuccess(keyID)
}

func (g *Gateway) keyHealthState(keyID int64) (time.Time, string) {
	g.healthMu.Lock()
	defer g.healthMu.Unlock()
	if h, ok := g.health[keyID]; ok {
		return h.cooldownUntil, h.lastError
	}
	return time.Time{}, ""
}

func (g *Gateway) pickKey(snap *Snapshot, providerID int64, tried map[int64]bool) (RuntimeKey, bool) {
	keys := snap.KeysByProvider[providerID]
	now := time.Now()
	candidates := make([]RuntimeKey, 0, len(keys))
	totalWeight := 0
	for _, k := range keys {
		if tried[k.ID] || !k.Enabled {
			continue
		}
		if until, _ := g.keyHealthState(k.ID); !until.IsZero() && now.Before(until) {
			continue
		}
		w := k.Weight
		if w <= 0 {
			w = 1
		}
		totalWeight += w
		candidates = append(candidates, k)
	}
	if len(candidates) == 0 {
		return RuntimeKey{}, false
	}
	g.rrMu.Lock()
	idx := int(g.rr[providerID]) % totalWeight
	g.rr[providerID]++
	g.rrMu.Unlock()
	acc := 0
	for _, k := range candidates {
		w := k.Weight
		if w <= 0 {
			w = 1
		}
		acc += w
		if idx < acc {
			return k, true
		}
	}
	return candidates[len(candidates)-1], true
}

// ---------- Logging worker ----------

func (g *Gateway) logWorker() {
	for log := range g.logCh {
		if err := g.store.InsertRequestLog(log); err != nil {
			// 日志写失败不影响代理；丢一条日志比阻塞请求安全
			continue
		}
	}
}

func (g *Gateway) enqueueLog(log domain.RequestLog) {
	select {
	case g.logCh <- log:
	default:
	}
}

// ---------- HTTP server ----------

func (g *Gateway) Handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "time": time.Now().UTC().Format(time.RFC3339)})
	})
	mux.HandleFunc("GET /v1/models", g.handleModels)
	mux.HandleFunc("POST /v1/chat/completions", g.handleProxy)
	mux.HandleFunc("POST /v1/responses", g.handleProxy)
	mux.HandleFunc("/admin/api/", g.requireAdmin(g.handleAdmin))
	mux.HandleFunc("/", g.handleStatic)
	return mux
}

func (g *Gateway) handleStatic(w http.ResponseWriter, r *http.Request) {
	if r.URL.Path == "/" || r.URL.Path == "/index.html" {
		// 静态资源走标准文件服务；SPA 路由回退到 index.html
	}
	var fsys http.FileSystem
	if g.cfg.WebDir != "" {
		fsys = http.Dir(g.cfg.WebDir)
	} else {
		sub, err := web.DistFS()
		if err != nil {
			http.NotFound(w, r)
			return
		}
		fsys = http.FS(sub)
	}
	// 只允许静态资源；API 路径不回落
	path := strings.TrimPrefix(r.URL.Path, "/")
	if path == "" {
		path = "index.html"
	}
	if f, err := fsys.Open(path); err == nil {
		_ = f.Close()
		http.FileServer(fsys).ServeHTTP(w, r)
		return
	}
	// SPA 回落
	index, err := fsys.Open("index.html")
	if err != nil {
		http.NotFound(w, r)
		return
	}
	defer index.Close()
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_, _ = io.Copy(w, index)
}

func (g *Gateway) requireAdmin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if g.cfg.AdminToken != "" {
			token := bearerToken(r)
			if token == "" {
				token = r.Header.Get("X-Admin-Token")
			}
			if token != g.cfg.AdminToken {
				writeOpenAIError(w, http.StatusUnauthorized, "管理端 Token 无效", "unauthorized")
				return
			}
		}
		next(w, r)
	}
}

func bearerToken(r *http.Request) string {
	h := strings.TrimSpace(r.Header.Get("Authorization"))
	if len(h) > 7 && strings.EqualFold(h[:7], "Bearer ") {
		return strings.TrimSpace(h[7:])
	}
	if v := strings.TrimSpace(r.Header.Get("X-API-Key")); v != "" {
		return v
	}
	return ""
}

func (g *Gateway) resolveClient(r *http.Request) (*RuntimeClientKey, bool) {
	token := bearerToken(r)
	if token == "" || !strings.HasPrefix(token, "sk-plg-") {
		return nil, false
	}
	hash := crypto.HashKey(token)
	if ck, ok := g.snapshot().ClientKeys[hash]; ok && ck.Enabled {
		copyVal := ck
		return &copyVal, true
	}
	return nil, false
}

func (g *Gateway) handleModels(w http.ResponseWriter, r *http.Request) {
	_, provided := g.resolveClient(r)
	if g.cfg.RequireClientKey && !provided {
		writeOpenAIError(w, http.StatusUnauthorized, "缺少有效的网关 API Key", "unauthorized")
		return
	}
	snap := g.snapshot()
	data := make([]map[string]any, 0, len(snap.ModelList))
	now := time.Now().Unix()
	for _, m := range snap.ModelList {
		data = append(data, map[string]any{
			"id":       m.Alias,
			"object":   "model",
			"created":  now,
			"owned_by": "plugento-gateway",
		})
	}
	writeJSON(w, http.StatusOK, map[string]any{"object": "list", "data": data})
}

func writeJSON(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(value)
}

func writeOpenAIError(w http.ResponseWriter, status int, message, errType string) {
	writeJSON(w, status, map[string]any{
		"error": map[string]any{"message": message, "type": errType},
	})
}

func newRequestID() string {
	buf := make([]byte, 8)
	_, _ = rand.Read(buf)
	return "req_" + hex.EncodeToString(buf)
}

func truncate(s string, n int) string {
	s = strings.TrimSpace(s)
	if len(s) <= n {
		return s
	}
	return s[:n]
}

