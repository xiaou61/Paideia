package gateway

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/xiaou61/plugento/gateway/internal/config"
	"github.com/xiaou61/plugento/gateway/internal/crypto"
	"github.com/xiaou61/plugento/gateway/internal/hub"
	"github.com/xiaou61/plugento/gateway/internal/store"
)

type testEnv struct {
	gw     *Gateway
	st     *store.Store
	server *httptest.Server
	token  string
}

func newTestEnv(t *testing.T, requireClientKey bool) *testEnv {
	t.Helper()
	cfg := config.Config{
		DBPath:           filepath.Join(t.TempDir(), "gateway.db"),
		SecretKey:        "test-secret-key",
		AdminToken:       "test-admin",
		RequireClientKey: requireClientKey,
	}
	box, err := crypto.NewBox(cfg.SecretKey)
	if err != nil {
		t.Fatal(err)
	}
	st, err := store.Open(cfg.DBPath)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = st.Close() })
	gw, err := New(cfg, st, box, hub.New())
	if err != nil {
		t.Fatal(err)
	}
	ts := httptest.NewServer(gw.Handler())
	t.Cleanup(ts.Close)
	return &testEnv{gw: gw, st: st, server: ts, token: cfg.AdminToken}
}

func (e *testEnv) admin(t *testing.T, method, path string, body any) (int, []byte) {
	t.Helper()
	var reader io.Reader
	if body != nil {
		raw, _ := json.Marshal(body)
		reader = bytes.NewReader(raw)
	}
	req, _ := http.NewRequest(method, e.server.URL+path, reader)
	req.Header.Set("Authorization", "Bearer "+e.token)
	req.Header.Set("Content-Type", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	data, _ := io.ReadAll(resp.Body)
	return resp.StatusCode, data
}

func (e *testEnv) openai(t *testing.T, method, path string, body any, apiKey string) (int, http.Header, []byte) {
	t.Helper()
	var reader io.Reader
	if body != nil {
		raw, _ := json.Marshal(body)
		reader = bytes.NewReader(raw)
	}
	req, _ := http.NewRequest(method, e.server.URL+path, reader)
	req.Header.Set("Content-Type", "application/json")
	if apiKey != "" {
		req.Header.Set("Authorization", "Bearer "+apiKey)
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	data, _ := io.ReadAll(resp.Body)
	return resp.StatusCode, resp.Header, data
}

func (e *testEnv) addProvider(t *testing.T, name, baseURL string, apiKey string) int64 {
	t.Helper()
	status, raw := e.admin(t, http.MethodPost, "/admin/api/providers", map[string]any{
		"name": name, "kind": "openai", "baseUrl": baseURL, "timeoutSeconds": 10, "enabled": true,
	})
	if status != 200 {
		t.Fatalf("create provider %s: %d %s", name, status, raw)
	}
	var p struct {
		ID int64 `json:"id"`
	}
	if err := json.Unmarshal(raw, &p); err != nil {
		t.Fatal(err)
	}
	if apiKey != "" {
		status, raw = e.admin(t, http.MethodPost, fmt.Sprintf("/admin/api/providers/%d/keys", p.ID), map[string]any{
			"name": "key-" + name, "apiKey": apiKey, "weight": 1, "enabled": true,
		})
		if status != 200 {
			t.Fatalf("create key: %d %s", status, raw)
		}
	}
	return p.ID
}

func (e *testEnv) addModel(t *testing.T, alias string, routes []map[string]any) {
	t.Helper()
	status, raw := e.admin(t, http.MethodPost, "/admin/api/models", map[string]any{
		"alias": alias, "contextWindow": 100000, "enabled": true, "routes": routes,
	})
	if status != 200 {
		t.Fatalf("create model: %d %s", status, raw)
	}
}

func waitRequestLog(t *testing.T, e *testEnv, requestID string) map[string]any {
	t.Helper()
	deadline := time.Now().Add(2 * time.Second)
	for time.Now().Before(deadline) {
		status, raw := e.admin(t, http.MethodGet, "/admin/api/requests/"+requestID, nil)
		if status == 200 {
			var out map[string]any
			_ = json.Unmarshal(raw, &out)
			return out
		}
		time.Sleep(20 * time.Millisecond)
	}
	t.Fatalf("request log %s not found", requestID)
	return nil
}

func TestProxyFallbackStreamAndAdminConfig(t *testing.T) {
	env := newTestEnv(t, false)
	var failingCalls, goodCalls int
	failing := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		failingCalls++
		http.Error(w, `{"error":{"message":"boom"}}`, http.StatusInternalServerError)
	}))
	defer failing.Close()
	good := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		goodCalls++
		if r.Header.Get("Authorization") != "Bearer sk-upstream-good" {
			t.Errorf("upstream auth header = %q", r.Header.Get("Authorization"))
		}
		body, _ := io.ReadAll(r.Body)
		var req map[string]any
		_ = json.Unmarshal(body, &req)
		if req["model"] != "good-upstream-model" {
			t.Errorf("upstream model = %v", req["model"])
		}
		if req["stream"] == true {
			w.Header().Set("Content-Type", "text/event-stream")
			w.WriteHeader(200)
			flusher := w.(http.Flusher)
			_, _ = io.WriteString(w, "data: {\"choices\":[{\"delta\":{\"content\":\"你\"}}]}\n\n")
			flusher.Flush()
			_, _ = io.WriteString(w, "data: {\"choices\":[{\"delta\":{\"content\":\"好\"}}],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2,\"prompt_tokens_details\":{\"cached_tokens\":4}}}\n\n")
			flusher.Flush()
			_, _ = io.WriteString(w, "data: [DONE]\n\n")
			flusher.Flush()
			return
		}
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{"id":"chatcmpl-1","choices":[{"message":{"role":"assistant","content":"ok"}}],"usage":{"prompt_tokens":123,"completion_tokens":45,"prompt_tokens_details":{"cached_tokens":20}}}`)
	}))
	defer good.Close()

	failID := env.addProvider(t, "failing", failing.URL+"/v1", "sk-upstream-fail")
	goodID := env.addProvider(t, "good", good.URL+"/v1", "sk-upstream-good")
	// 注意：addProvider 只在 apiKey 非空时创建 Key；failing 也创建
	env.addModel(t, "demo-model", []map[string]any{
		{"providerId": failID, "upstreamModel": "bad-upstream-model", "priority": 1, "weight": 1, "enabled": true},
		{"providerId": goodID, "upstreamModel": "good-upstream-model", "priority": 2, "weight": 1, "enabled": true},
	})

	ch, cancel := env.gw.Hub().Subscribe()
	defer cancel()

	status, _, body := env.openai(t, http.MethodPost, "/v1/chat/completions", map[string]any{
		"model":    "demo-model",
		"stream":   false,
		"messages": []map[string]any{{"role": "system", "content": "你是助手"}, {"role": "user", "content": "你好"}},
	}, "")
	if status != 200 {
		t.Fatalf("proxy status=%d body=%s", status, body)
	}
	if failingCalls != 1 || goodCalls != 1 {
		t.Fatalf("calls failing=%d good=%d", failingCalls, goodCalls)
	}
	if !strings.Contains(string(body), `"ok"`) {
		t.Fatalf("unexpected body: %s", body)
	}

	// 从事件流中找到 request.completed，拿到 request id 并校验日志
	var reqID string
	deadline := time.After(2 * time.Second)
	for reqID == "" {
		select {
		case payload := <-ch:
			var ev map[string]any
			_ = json.Unmarshal(payload, &ev)
			if ev["type"] == "request.completed" {
				data := ev["data"].(map[string]any)
				reqID = data["id"].(string)
				if data["reroutes"].(float64) != 1 || data["promptTokens"].(float64) != 123 {
					t.Fatalf("unexpected completed event: %v", data)
				}
			}
		case <-deadline:
			t.Fatal("did not receive request.completed event")
		}
	}
	log := waitRequestLog(t, env, reqID)
	if log["status"] != "COMPLETED" || log["upstreamModel"] != "good-upstream-model" {
		t.Fatalf("unexpected log: %v", log)
	}
	if log["reroutes"].(float64) != 1 || log["promptTokens"].(float64) != 123 ||
		log["completionTokens"].(float64) != 45 || log["cachedTokens"].(float64) != 20 {
		t.Fatalf("unexpected token/reroute stats: %v", log)
	}
	bd, ok := log["breakdown"].(map[string]any)
	if !ok || bd["contextWindow"].(float64) != 100000 {
		t.Fatalf("missing breakdown: %v", log["breakdown"])
	}
	trace, _ := log["routeTrace"].([]any)
	if len(trace) != 2 {
		t.Fatalf("routeTrace len=%d", len(trace))
	}

	// 流式请求
	status, _, body = env.openai(t, http.MethodPost, "/v1/chat/completions", map[string]any{
		"model":    "demo-model",
		"stream":   true,
		"messages": []map[string]any{{"role": "user", "content": "流式"}},
	}, "")
	if status != 200 || !strings.Contains(string(body), "data: [DONE]") || !strings.Contains(string(body), `"你"`) {
		t.Fatalf("stream status=%d body=%s", status, body)
	}
	// 等流式日志落库
	var streamLog map[string]any
	deadline2 := time.Now().Add(2 * time.Second)
	for time.Now().Before(deadline2) {
		status, raw := env.admin(t, http.MethodGet, "/admin/api/requests?page=1&size=10", nil)
		if status == 200 {
			var page struct {
				Items []map[string]any `json:"items"`
			}
			_ = json.Unmarshal(raw, &page)
			for _, item := range page.Items {
				if item["id"] != reqID && item["status"] == "COMPLETED" {
					streamLog = item
				}
			}
			if streamLog != nil {
				break
			}
		}
		time.Sleep(20 * time.Millisecond)
	}
	if streamLog == nil {
		t.Fatal("stream request log not persisted")
	}
	if streamLog["promptTokens"].(float64) != 10 || streamLog["completionTokens"].(float64) != 2 || streamLog["cachedTokens"].(float64) != 4 {
		t.Fatalf("unexpected stream usage: %v", streamLog)
	}
}

func TestResponsesPathAndClientKeyAuth(t *testing.T) {
	env := newTestEnv(t, true)
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/v1/responses" {
			t.Errorf("unexpected upstream path: %s", r.URL.Path)
		}
		var req map[string]any
		raw, _ := io.ReadAll(r.Body)
		_ = json.Unmarshal(raw, &req)
		if req["model"] != "upstream-resp" {
			t.Errorf("model not mapped: %v", req["model"])
		}
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{"id":"resp_1","output_text":"ok","usage":{"input_tokens":7,"output_tokens":3,"input_tokens_details":{"cached_tokens":1}}}`)
	}))
	defer upstream.Close()
	pid := env.addProvider(t, "resp-provider", upstream.URL+"/v1", "sk-resp")
	env.addModel(t, "resp-model", []map[string]any{
		{"providerId": pid, "upstreamModel": "upstream-resp", "priority": 1, "weight": 1, "enabled": true},
	})

	// 没有客户端 Key：401
	status, _, _ := env.openai(t, http.MethodPost, "/v1/responses", map[string]any{"model": "resp-model", "input": "hi"}, "")
	if status != http.StatusUnauthorized {
		t.Fatalf("expected 401, got %d", status)
	}

	// 创建客户端 Key
	status, raw := env.admin(t, http.MethodPost, "/admin/api/client-keys", map[string]any{
		"name": "plugento", "allowedModels": []string{"resp-model"}, "enabled": true,
	})
	if status != 200 {
		t.Fatalf("create client key: %d %s", status, raw)
	}
	var ck map[string]any
	_ = json.Unmarshal(raw, &ck)
	plain := ck["key"].(string)
	if !strings.HasPrefix(plain, "sk-plg-") {
		t.Fatalf("unexpected client key: %q", plain)
	}
	// 列表不再泄露明文
	status, raw = env.admin(t, http.MethodGet, "/admin/api/client-keys", nil)
	if status != 200 || strings.Contains(string(raw), plain) {
		t.Fatalf("client key leaked in list: %s", raw)
	}

	status, _, body := env.openai(t, http.MethodPost, "/v1/responses", map[string]any{"model": "resp-model", "input": "hi"}, plain)
	if status != 200 || !strings.Contains(string(body), `"resp_1"`) {
		t.Fatalf("responses proxy status=%d body=%s", status, body)
	}
	// 非允许模型：403
	status, _, _ = env.openai(t, http.MethodPost, "/v1/responses", map[string]any{"model": "other", "input": "hi"}, plain)
	if status != http.StatusForbidden {
		t.Fatalf("expected 403 for disallowed model, got %d", status)
	}
	// /v1/models 带 Key 返回可用模型
	req, _ := http.NewRequest(http.MethodGet, env.server.URL+"/v1/models", nil)
	req.Header.Set("Authorization", "Bearer "+plain)
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	modelsBody, _ := io.ReadAll(resp.Body)
	if resp.StatusCode != 200 || !strings.Contains(string(modelsBody), "resp-model") {
		t.Fatalf("models status=%d body=%s", resp.StatusCode, modelsBody)
	}
}

func TestAdminAuth(t *testing.T) {
	env := newTestEnv(t, false)
	resp, err := http.Get(env.server.URL + "/admin/api/overview")
	if err != nil {
		t.Fatal(err)
	}
	_ = resp.Body.Close()
	if resp.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 without admin token, got %d", resp.StatusCode)
	}
	status, _ := env.admin(t, http.MethodGet, "/admin/api/overview", nil)
	if status != 200 {
		t.Fatalf("expected 200 with admin token, got %d", status)
	}
}
