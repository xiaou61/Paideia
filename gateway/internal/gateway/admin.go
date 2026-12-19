package gateway

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/xiaou61/plugento/gateway/internal/crypto"
	"github.com/xiaou61/plugento/gateway/internal/domain"
	"github.com/xiaou61/plugento/gateway/internal/store"
)

func writeAdminError(w http.ResponseWriter, status int, msg string) {
	writeJSON(w, status, map[string]any{"error": msg})
}

func decodeBody(r *http.Request, out any) error {
	dec := json.NewDecoder(io.LimitReader(r.Body, 2<<20))
	if err := dec.Decode(out); err != nil {
		return fmt.Errorf("请求体格式错误：%w", err)
	}
	return nil
}

func (g *Gateway) handleAdmin(w http.ResponseWriter, r *http.Request) {
	rest := strings.Trim(strings.TrimPrefix(r.URL.Path, "/admin/api/"), "/")
	parts := []string{}
	if rest != "" {
		parts = strings.Split(rest, "/")
	}
	if rest == "stream" && r.Method == http.MethodGet {
		g.handleEventStream(w, r)
		return
	}
	if rest == "overview" && r.Method == http.MethodGet {
		g.adminOverview(w, r)
		return
	}
	if rest == "providers" {
		switch r.Method {
		case http.MethodGet:
			g.adminListProviders(w, r)
			return
		case http.MethodPost:
			g.adminCreateProvider(w, r)
			return
		}
	}
	if len(parts) == 2 && parts[0] == "providers" {
		id, err := strconv.ParseInt(parts[1], 10, 64)
		if err == nil {
			switch r.Method {
			case http.MethodPatch:
				g.adminUpdateProvider(w, r, id)
				return
			case http.MethodDelete:
				g.adminDeleteProvider(w, r, id)
				return
			}
		}
	}
	if len(parts) == 3 && parts[0] == "providers" && parts[2] == "keys" && r.Method == http.MethodPost {
		id, err := strconv.ParseInt(parts[1], 10, 64)
		if err == nil {
			g.adminCreateKey(w, r, id)
			return
		}
	}
	if len(parts) == 2 && parts[0] == "keys" {
		id, err := strconv.ParseInt(parts[1], 10, 64)
		if err == nil {
			switch r.Method {
			case http.MethodPatch:
				g.adminUpdateKey(w, r, id)
				return
			case http.MethodDelete:
				g.adminDeleteKey(w, r, id)
				return
			}
		}
	}
	if rest == "models" {
		switch r.Method {
		case http.MethodGet:
			g.adminListModels(w, r)
			return
		case http.MethodPost:
			g.adminCreateModel(w, r)
			return
		}
	}
	if len(parts) == 2 && parts[0] == "models" {
		id, err := strconv.ParseInt(parts[1], 10, 64)
		if err == nil {
			switch r.Method {
			case http.MethodPatch:
				g.adminUpdateModel(w, r, id)
				return
			case http.MethodDelete:
				g.adminDeleteModel(w, r, id)
				return
			}
		}
	}
	if rest == "client-keys" {
		switch r.Method {
		case http.MethodGet:
			g.adminListClientKeys(w, r)
			return
		case http.MethodPost:
			g.adminCreateClientKey(w, r)
			return
		}
	}
	if len(parts) == 2 && parts[0] == "client-keys" {
		id, err := strconv.ParseInt(parts[1], 10, 64)
		if err == nil {
			switch r.Method {
			case http.MethodPatch:
				g.adminUpdateClientKey(w, r, id)
				return
			case http.MethodDelete:
				g.adminDeleteClientKey(w, r, id)
				return
			}
		}
	}
	if rest == "requests" && r.Method == http.MethodGet {
		g.adminListRequests(w, r)
		return
	}
	if len(parts) == 2 && parts[0] == "requests" && r.Method == http.MethodGet {
		g.adminGetRequest(w, r, parts[1])
		return
	}
	writeAdminError(w, http.StatusNotFound, "接口不存在")
}

func (g *Gateway) handleEventStream(w http.ResponseWriter, r *http.Request) {
	flusher, ok := w.(http.Flusher)
	if !ok {
		writeAdminError(w, http.StatusInternalServerError, "当前连接不支持流式响应")
		return
	}
	w.Header().Set("Content-Type", "text/event-stream; charset=utf-8")
	w.Header().Set("Cache-Control", "no-cache")
	w.Header().Set("Connection", "keep-alive")
	w.Header().Set("X-Accel-Buffering", "no")
	w.WriteHeader(http.StatusOK)
	flusher.Flush()
	ch, cancel := g.hub.Subscribe()
	defer cancel()
	ticker := time.NewTicker(15 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-r.Context().Done():
			return
		case payload, ok := <-ch:
			if !ok {
				return
			}
			if _, err := fmt.Fprintf(w, "data: %s\n\n", payload); err != nil {
				return
			}
			flusher.Flush()
		case <-ticker.C:
			if _, err := fmt.Fprint(w, ": ping\n\n"); err != nil {
				return
			}
			flusher.Flush()
		}
	}
}

func (g *Gateway) adminOverview(w http.ResponseWriter, r *http.Request) {
	stats, err := g.store.RequestStats()
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	recent, _, err := g.store.ListRequestLogs(1, 20, "", "")
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	snap := g.snapshot()
	writeJSON(w, http.StatusOK, map[string]any{
		"stats":          stats,
		"active":         g.active.Load(),
		"providers":      len(snap.Providers),
		"models":         len(snap.ModelList),
		"clientKeys":     len(snap.ClientKeys),
		"recentRequests": recent,
	})
}

// ---------- Providers & Keys ----------

type providerInput struct {
	Name           string `json:"name"`
	Kind           string `json:"kind"`
	BaseURL        string `json:"baseUrl"`
	TimeoutSeconds *int   `json:"timeoutSeconds"`
	Enabled        *bool  `json:"enabled"`
}

func validateProviderInput(in providerInput, creating bool) error {
	if creating && strings.TrimSpace(in.Name) == "" {
		return errors.New("Provider 名称不能为空")
	}
	if creating && strings.TrimSpace(in.BaseURL) == "" {
		return errors.New("Base URL 不能为空")
	}
	if in.BaseURL != "" {
		u := strings.TrimSpace(in.BaseURL)
		if !strings.HasPrefix(u, "http://") && !strings.HasPrefix(u, "https://") {
			return errors.New("Base URL 需以 http:// 或 https:// 开头")
		}
	}
	if in.TimeoutSeconds != nil && (*in.TimeoutSeconds < 1 || *in.TimeoutSeconds > 3600) {
		return errors.New("超时时间需在 1 ~ 3600 秒之间")
	}
	return nil
}

func (g *Gateway) keyView(k domain.ProviderKey) map[string]any {
	until, lastErr := g.keyHealthState(k.ID)
	view := map[string]any{
		"id":         k.ID,
		"providerId": k.ProviderID,
		"name":       k.Name,
		"keyPrefix":  k.KeyPrefix,
		"hasApiKey":  k.APIKeyEnc != "",
		"weight":     k.Weight,
		"enabled":    k.Enabled,
		"createdAt":  k.CreatedAt,
		"updatedAt":  k.UpdatedAt,
	}
	if !until.IsZero() && until.After(time.Now()) {
		view["cooldownUntil"] = until
		if lastErr != "" {
			view["lastError"] = lastErr
		}
	}
	return view
}

func (g *Gateway) adminListProviders(w http.ResponseWriter, r *http.Request) {
	providers, err := g.store.ListProviders()
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	keys, err := g.store.ListKeys()
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	keysByProvider := make(map[int64][]map[string]any)
	for _, k := range keys {
		keysByProvider[k.ProviderID] = append(keysByProvider[k.ProviderID], g.keyView(k))
	}
	out := make([]map[string]any, 0, len(providers))
	for _, p := range providers {
		ks := keysByProvider[p.ID]
		if ks == nil {
			ks = []map[string]any{}
		}
		out = append(out, map[string]any{
			"id": p.ID, "name": p.Name, "kind": p.Kind, "baseUrl": p.BaseURL,
			"timeoutSeconds": p.TimeoutSeconds, "enabled": p.Enabled,
			"keys": ks, "createdAt": p.CreatedAt, "updatedAt": p.UpdatedAt,
		})
	}
	writeJSON(w, http.StatusOK, out)
}

func (g *Gateway) adminCreateProvider(w http.ResponseWriter, r *http.Request) {
	var in providerInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := validateProviderInput(in, true); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	p, err := g.store.CreateProvider(store.ProviderInput{
		Name: in.Name, Kind: in.Kind, BaseURL: in.BaseURL, TimeoutSeconds: in.TimeoutSeconds, Enabled: in.Enabled,
	})
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"id": p.ID, "name": p.Name, "kind": p.Kind, "baseUrl": p.BaseURL,
		"timeoutSeconds": p.TimeoutSeconds, "enabled": p.Enabled,
		"keys": []any{}, "createdAt": p.CreatedAt, "updatedAt": p.UpdatedAt,
	})
}

func (g *Gateway) adminUpdateProvider(w http.ResponseWriter, r *http.Request, id int64) {
	var in providerInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := validateProviderInput(in, false); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if _, err := g.store.GetProvider(id); err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "Provider 不存在")
		} else {
			writeAdminError(w, http.StatusInternalServerError, err.Error())
		}
		return
	}
	if _, err := g.store.UpdateProvider(id, store.ProviderInput{
		Name: in.Name, Kind: in.Kind, BaseURL: in.BaseURL, TimeoutSeconds: in.TimeoutSeconds, Enabled: in.Enabled,
	}); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (g *Gateway) adminDeleteProvider(w http.ResponseWriter, r *http.Request, id int64) {
	if err := g.store.DeleteProvider(id); err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "Provider 不存在")
		} else {
			writeAdminError(w, http.StatusBadRequest, err.Error())
		}
		return
	}
	_ = g.Reload()
	w.WriteHeader(http.StatusNoContent)
}

type keyInput struct {
	Name    string `json:"name"`
	APIKey  string `json:"apiKey"`
	Weight  *int   `json:"weight"`
	Enabled *bool  `json:"enabled"`
}

func (g *Gateway) adminCreateKey(w http.ResponseWriter, r *http.Request, providerID int64) {
	if _, err := g.store.GetProvider(providerID); err != nil {
		writeAdminError(w, http.StatusNotFound, "Provider 不存在")
		return
	}
	var in keyInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if strings.TrimSpace(in.Name) == "" {
		writeAdminError(w, http.StatusBadRequest, "Key 名称不能为空")
		return
	}
	if strings.TrimSpace(in.APIKey) == "" {
		writeAdminError(w, http.StatusBadRequest, "API Key 不能为空")
		return
	}
	weight := 1
	if in.Weight != nil && *in.Weight > 0 {
		weight = *in.Weight
	}
	enabled := true
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	enc, err := g.box.Encrypt(strings.TrimSpace(in.APIKey))
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, "加密失败")
		return
	}
	k, err := g.store.CreateKey(providerID, strings.TrimSpace(in.Name), enc, crypto.MaskKey(strings.TrimSpace(in.APIKey)), weight, enabled)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, g.keyView(k))
}

func (g *Gateway) adminUpdateKey(w http.ResponseWriter, r *http.Request, id int64) {
	existing, err := g.store.GetKey(id)
	if err != nil {
		writeAdminError(w, http.StatusNotFound, "Key 不存在")
		return
	}
	var in keyInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	name := existing.Name
	if strings.TrimSpace(in.Name) != "" {
		name = strings.TrimSpace(in.Name)
	}
	weight := existing.Weight
	if in.Weight != nil && *in.Weight > 0 {
		weight = *in.Weight
	}
	enabled := existing.Enabled
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	enc := existing.APIKeyEnc
	prefix := existing.KeyPrefix
	keyChanged := false
	if strings.TrimSpace(in.APIKey) != "" {
		key := strings.TrimSpace(in.APIKey)
		enc, err = g.box.Encrypt(key)
		if err != nil {
			writeAdminError(w, http.StatusInternalServerError, "加密失败")
			return
		}
		prefix = crypto.MaskKey(key)
		keyChanged = true
	}
	updated, err := g.store.UpdateKey(id, existing.ProviderID, name, enc, prefix, weight, enabled, keyChanged)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	g.clearKeyHealth(id)
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, g.keyView(updated))
}

func (g *Gateway) adminDeleteKey(w http.ResponseWriter, r *http.Request, id int64) {
	if err := g.store.DeleteKey(id); err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "Key 不存在")
		} else {
			writeAdminError(w, http.StatusBadRequest, err.Error())
		}
		return
	}
	g.clearKeyHealth(id)
	_ = g.Reload()
	w.WriteHeader(http.StatusNoContent)
}

// ---------- Models ----------

func (g *Gateway) adminListModels(w http.ResponseWriter, r *http.Request) {
	models, err := g.store.ListModels()
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, models)
}

type adminRouteInput struct {
	ProviderID    int64  `json:"providerId"`
	UpstreamModel string `json:"upstreamModel"`
	Priority      int    `json:"priority"`
	Weight        int    `json:"weight"`
	Enabled       *bool  `json:"enabled"`
}

type modelInput struct {
	Alias         string             `json:"alias"`
	ContextWindow *int               `json:"contextWindow"`
	Enabled       *bool              `json:"enabled"`
	Routes        *[]adminRouteInput `json:"routes"`
}

func convertRoutes(in []adminRouteInput) []store.RouteInput {
	out := make([]store.RouteInput, 0, len(in))
	for _, r := range in {
		enabled := true
		if r.Enabled != nil {
			enabled = *r.Enabled
		}
		out = append(out, store.RouteInput{
			ProviderID: r.ProviderID, UpstreamModel: r.UpstreamModel,
			Priority: r.Priority, Weight: r.Weight, Enabled: enabled,
		})
	}
	return out
}

func validateModelInput(in modelInput, existing *domain.Model) (alias string, contextWindow int, enabled bool, routes []store.RouteInput, err error) {
	alias = strings.TrimSpace(in.Alias)
	contextWindow = 128000
	enabled = true
	if existing != nil {
		alias = existing.Alias
		contextWindow = existing.ContextWindow
		enabled = existing.Enabled
	}
	if strings.TrimSpace(in.Alias) != "" {
		alias = strings.TrimSpace(in.Alias)
	}
	if alias == "" {
		return "", 0, false, nil, errors.New("模型别名不能为空")
	}
	if in.ContextWindow != nil {
		contextWindow = *in.ContextWindow
	}
	if contextWindow < 1024 || contextWindow > 10_000_000 {
		return "", 0, false, nil, errors.New("上下文窗口需在 1024 到 10000000 tokens 之间")
	}
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	if in.Routes != nil {
		routes = convertRoutes(*in.Routes)
	} else if existing != nil {
		for _, r := range existing.Routes {
			e := r.Enabled
			routes = append(routes, store.RouteInput{ProviderID: r.ProviderID, UpstreamModel: r.UpstreamModel,
				Priority: r.Priority, Weight: r.Weight, Enabled: e})
		}
	}
	return alias, contextWindow, enabled, routes, nil
}

func (g *Gateway) adminCreateModel(w http.ResponseWriter, r *http.Request) {
	var in modelInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	alias, cw, enabled, routes, err := validateModelInput(in, nil)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	m, err := g.store.CreateModel(alias, cw, enabled, routes)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, m)
}

func (g *Gateway) adminUpdateModel(w http.ResponseWriter, r *http.Request, id int64) {
	existing, err := g.store.GetModel(id)
	if err != nil {
		writeAdminError(w, http.StatusNotFound, "模型不存在")
		return
	}
	var in modelInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	alias, cw, enabled, routes, err := validateModelInput(in, &existing)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	m, err := g.store.UpdateModel(id, alias, cw, enabled, routes)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, m)
}

func (g *Gateway) adminDeleteModel(w http.ResponseWriter, r *http.Request, id int64) {
	if err := g.store.DeleteModel(id); err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "模型不存在")
		} else {
			writeAdminError(w, http.StatusBadRequest, err.Error())
		}
		return
	}
	_ = g.Reload()
	w.WriteHeader(http.StatusNoContent)
}

// ---------- Client keys ----------

type clientKeyInput struct {
	Name          string    `json:"name"`
	AllowedModels *[]string `json:"allowedModels"`
	Enabled       *bool     `json:"enabled"`
}

func (g *Gateway) adminListClientKeys(w http.ResponseWriter, r *http.Request) {
	keys, err := g.store.ListClientKeys()
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, keys)
}

func (g *Gateway) adminCreateClientKey(w http.ResponseWriter, r *http.Request) {
	var in clientKeyInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if strings.TrimSpace(in.Name) == "" {
		writeAdminError(w, http.StatusBadRequest, "客户端名称不能为空")
		return
	}
	allowed := []string{}
	if in.AllowedModels != nil {
		allowed = *in.AllowedModels
	}
	enabled := true
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	plain := crypto.RandomToken("sk-plg-", 24)
	ck, err := g.store.CreateClientKey(strings.TrimSpace(in.Name), crypto.HashKey(plain), crypto.MaskKey(plain), allowed, enabled)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	ck.PlainKey = plain
	writeJSON(w, http.StatusOK, ck)
}

func (g *Gateway) adminUpdateClientKey(w http.ResponseWriter, r *http.Request, id int64) {
	existing, err := g.store.GetClientKey(id)
	if err != nil {
		writeAdminError(w, http.StatusNotFound, "客户端 Key 不存在")
		return
	}
	var in clientKeyInput
	if err := decodeBody(r, &in); err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	name := existing.Name
	if strings.TrimSpace(in.Name) != "" {
		name = strings.TrimSpace(in.Name)
	}
	allowed := existing.AllowedModels
	if in.AllowedModels != nil {
		allowed = *in.AllowedModels
	}
	enabled := existing.Enabled
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	updated, err := g.store.UpdateClientKey(id, name, allowed, enabled)
	if err != nil {
		writeAdminError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := g.Reload(); err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, updated)
}

func (g *Gateway) adminDeleteClientKey(w http.ResponseWriter, r *http.Request, id int64) {
	if err := g.store.DeleteClientKey(id); err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "客户端 Key 不存在")
		} else {
			writeAdminError(w, http.StatusBadRequest, err.Error())
		}
		return
	}
	_ = g.Reload()
	w.WriteHeader(http.StatusNoContent)
}

// ---------- Requests ----------

func (g *Gateway) adminListRequests(w http.ResponseWriter, r *http.Request) {
	page, _ := strconv.Atoi(r.URL.Query().Get("page"))
	size, _ := strconv.Atoi(r.URL.Query().Get("size"))
	if page < 1 {
		page = 1
	}
	if size < 1 {
		size = 10
	}
	if size > 100 {
		size = 100
	}
	status := strings.ToUpper(strings.TrimSpace(r.URL.Query().Get("status")))
	model := strings.TrimSpace(r.URL.Query().Get("model"))
	items, total, err := g.store.ListRequestLogs(page, size, status, model)
	if err != nil {
		writeAdminError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items, "total": total, "page": page, "size": size})
}

func (g *Gateway) adminGetRequest(w http.ResponseWriter, r *http.Request, id string) {
	log, err := g.store.GetRequestLog(id)
	if err != nil {
		if errors.Is(err, store.ErrNotFound) {
			writeAdminError(w, http.StatusNotFound, "请求记录不存在")
		} else {
			writeAdminError(w, http.StatusInternalServerError, err.Error())
		}
		return
	}
	writeJSON(w, http.StatusOK, log)
}
