package gateway

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/xiaou61/plugento/gateway/internal/contextinfo"
	"github.com/xiaou61/plugento/gateway/internal/domain"
)

var upstreamClient = &http.Client{
	Transport: &http.Transport{
		Proxy: http.ProxyFromEnvironment,
		DialContext: (&net.Dialer{
			Timeout:   10 * time.Second,
			KeepAlive: 30 * time.Second,
		}).DialContext,
		ForceAttemptHTTP2:     true,
		MaxIdleConns:          200,
		MaxIdleConnsPerHost:   100,
		IdleConnTimeout:       90 * time.Second,
		TLSHandshakeTimeout:   10 * time.Second,
		ExpectContinueTimeout: time.Second,
		DisableCompression:    true,
	},
}

func (g *Gateway) handleProxy(w http.ResponseWriter, r *http.Request) {
	start := time.Now()
	reqID := newRequestID()
	g.active.Add(1)
	defer g.active.Add(-1)

	bodyBytes, err := io.ReadAll(io.LimitReader(r.Body, 32<<20))
	if err != nil {
		writeOpenAIError(w, http.StatusBadRequest, "读取请求体失败："+err.Error(), "invalid_request_error")
		return
	}
	payload := make(map[string]any)
	dec := json.NewDecoder(bytes.NewReader(bodyBytes))
	dec.UseNumber()
	if err := dec.Decode(&payload); err != nil || payload == nil {
		writeOpenAIError(w, http.StatusBadRequest, "请求体需为 JSON 对象", "invalid_request_error")
		return
	}
	requestedModel := strings.TrimSpace(stringValue(payload["model"]))
	if requestedModel == "" {
		writeOpenAIError(w, http.StatusBadRequest, "缺少 model 字段", "invalid_request_error")
		return
	}
	stream := boolValue(payload["stream"])
	clientKey, provided := g.resolveClient(r)
	if g.cfg.RequireClientKey && !provided {
		writeOpenAIError(w, http.StatusUnauthorized, "缺少有效的网关 API Key", "unauthorized")
		return
	}
	if clientKey != nil && len(clientKey.Allowed) > 0 && !clientKey.Allowed["*"] && !clientKey.Allowed[requestedModel] {
		writeOpenAIError(w, http.StatusForbidden, fmt.Sprintf("当前 API Key 不允许使用模型：%s", requestedModel), "permission_error")
		return
	}
	clientName := detectClientName(r, clientKey)
	snap := g.snapshot()
	model, modelOK := snap.Models[requestedModel]
	contextWindow := 0
	if modelOK {
		contextWindow = model.ContextWindow
	}
	breakdown := contextinfo.Analyze(r.URL.Path, payload, contextWindow)
	startedData := map[string]any{
		"id":             reqID,
		"path":           r.URL.Path,
		"requestedModel": requestedModel,
		"stream":         stream,
		"clientName":     clientName,
	}
	if clientKey != nil {
		startedData["clientKeyId"] = clientKey.ID
		startedData["clientKeyPrefix"] = clientKey.KeyPrefix
	}
	g.hub.Publish("request.started", startedData)

	newLog := func(status string, httpStatus int, errMsg string, trace []domain.RouteAttempt, reroutes int) domain.RequestLog {
		return domain.RequestLog{
			ID:             reqID,
			TS:             start.UTC(),
			Path:           r.URL.Path,
			ClientName:     clientName,
			ClientKeyID:    clientKeyID(clientKey),
			RequestedModel: requestedModel,
			Status:         status,
			HTTPStatus:     httpStatus,
			Error:          errMsg,
			DurationMs:     time.Since(start).Milliseconds(),
			Reroutes:       reroutes,
			Stream:         stream,
			Breakdown:      &breakdown,
			RouteTrace:     trace,
		}
	}
	if !modelOK {
		msg := "模型未配置路由：" + requestedModel
		writeOpenAIError(w, http.StatusNotFound, msg, "model_not_found")
		log := newLog("FAILED", http.StatusNotFound, msg, nil, 0)
		g.finishLog(log, map[string]any{"id": reqID, "status": "FAILED", "httpStatus": http.StatusNotFound, "error": msg})
		return
	}

	trace := make([]domain.RouteAttempt, 0, 4)
	attempts := 0
	reroutes := 0
	lastStatus := 0
	lastErr := "没有可用的路由或 Key"
	clientGone := false

	for _, route := range model.Routes {
		provider, ok := snap.Providers[route.ProviderID]
		if !ok || !provider.Enabled {
			continue
		}
		tried := make(map[int64]bool)
		for {
			key, ok := g.pickKey(snap, provider.ID, tried)
			if !ok {
				break
			}
			tried[key.ID] = true
			attempts++
			rerouted := attempts > 1
			if rerouted {
				reroutes++
			}
			attemptStart := time.Now()
			g.hub.Publish("route.decided", map[string]any{
				"id":             reqID,
				"requestedModel": requestedModel,
				"providerId":     provider.ID,
				"providerName":   provider.Name,
				"keyId":          key.ID,
				"keyName":        key.Name,
				"keyPrefix":      key.KeyPrefix,
				"upstreamModel":  route.UpstreamModel,
				"priority":       route.Priority,
				"attempt":        attempts,
				"rerouted":       rerouted,
			})

			timeout := provider.TimeoutSeconds
			if timeout <= 0 {
				timeout = 120
			}
			ctx, cancel := context.WithTimeout(r.Context(), time.Duration(timeout)*time.Second)
			upstreamPayload := make(map[string]any, len(payload))
			for k, v := range payload {
				upstreamPayload[k] = v
			}
			upstreamPayload["model"] = route.UpstreamModel
			modified, err := json.Marshal(upstreamPayload)
			if err != nil {
				cancel()
				lastErr = "构造上游请求失败"
				continue
			}
			upstreamURL := joinUpstreamURL(provider.BaseURL, r.URL.Path)
			req, err := http.NewRequestWithContext(ctx, http.MethodPost, upstreamURL, bytes.NewReader(modified))
			if err != nil {
				cancel()
				lastErr = "构造上游请求失败：" + err.Error()
				continue
			}
			copyForwardHeaders(req.Header, r.Header)
			req.Header.Set("Content-Type", "application/json")
			if stream {
				req.Header.Set("Accept", "text/event-stream")
			} else if req.Header.Get("Accept") == "" {
				req.Header.Set("Accept", "application/json")
			}
			if key.APIKey != "" {
				req.Header.Set("Authorization", "Bearer "+key.APIKey)
			} else {
				req.Header.Del("Authorization")
			}
			req.Header.Set("X-Plugento-Request-Id", reqID)

			resp, err := upstreamClient.Do(req)
			if err != nil {
				cancel()
				if r.Context().Err() != nil {
					clientGone = true
					lastErr = "客户端已取消"
					trace = append(trace, domain.RouteAttempt{
						TS: attemptStart.UTC(), ProviderID: provider.ID, ProviderName: provider.Name,
						KeyID: key.ID, KeyName: key.Name, UpstreamModel: route.UpstreamModel, Priority: route.Priority,
						Outcome: "canceled", Error: lastErr, DurationMs: time.Since(attemptStart).Milliseconds(),
					})
					break
				}
				g.markKeyFailure(key.ID, 0, err.Error(), 0)
				lastErr = err.Error()
				lastStatus = 0
				trace = append(trace, domain.RouteAttempt{
					TS: attemptStart.UTC(), ProviderID: provider.ID, ProviderName: provider.Name,
					KeyID: key.ID, KeyName: key.Name, UpstreamModel: route.UpstreamModel, Priority: route.Priority,
					Outcome: "network_error", Error: truncate(err.Error(), 300), DurationMs: time.Since(attemptStart).Milliseconds(),
				})
				continue
			}

			if resp.StatusCode >= 200 && resp.StatusCode < 300 {
				g.markKeySuccess(key.ID)
				ttft, usage, readErr := g.forwardSuccess(w, resp, reqID, provider, stream, start)
				cancel()
				_ = resp.Body.Close()
				trace = append(trace, domain.RouteAttempt{
					TS: attemptStart.UTC(), ProviderID: provider.ID, ProviderName: provider.Name,
					KeyID: key.ID, KeyName: key.Name, UpstreamModel: route.UpstreamModel, Priority: route.Priority,
					Outcome: "success", HTTPStatus: resp.StatusCode, DurationMs: time.Since(attemptStart).Milliseconds(),
				})
				status := "COMPLETED"
				errMsg := ""
				if readErr != nil {
					status = "FAILED"
					if r.Context().Err() != nil {
						errMsg = "客户端已断开：" + readErr.Error()
					} else {
						errMsg = "读取上游响应失败：" + readErr.Error()
					}
				}
				estPrompt := breakdown.EstimatedPrompt
				prompt, completion, cached := usage.finalize(estPrompt)
				breakdown.PromptTokens = prompt
				breakdown.CompletionTokens = completion
				breakdown.CachedTokens = cached
				breakdown.ContextWindow = contextWindow
				used := prompt
				if used == 0 {
					used = breakdown.EstimatedPrompt
				}
				breakdown.RemainingTokens = max(0, contextWindow-used)
				if usage.Prompt <= 0 || usage.Completion <= 0 {
					breakdown.Estimated = true
				} else {
					breakdown.Estimated = false
				}
				log := newLog(status, resp.StatusCode, errMsg, trace, reroutes)
				log.ProviderID = &provider.ID
				log.ProviderName = provider.Name
				log.KeyID = &key.ID
				log.KeyName = key.Name
				log.UpstreamModel = route.UpstreamModel
				log.PromptTokens = prompt
				log.CompletionTokens = completion
				log.CachedTokens = cached
				log.TTFTMs = ttft
				log.DurationMs = time.Since(start).Milliseconds()
				if completion > 0 && log.DurationMs > 0 {
					log.SpeedTPS = float64(completion) / (float64(log.DurationMs) / 1000.0)
				}
				eventType := "request.completed"
				if status == "FAILED" {
					eventType = "request.failed"
				}
				_ = eventType
				g.finishLog(log, map[string]any{
					"id": log.ID, "status": log.Status, "httpStatus": log.HTTPStatus, "error": log.Error,
					"clientName": log.ClientName, "requestedModel": log.RequestedModel,
					"providerId": provider.ID, "providerName": provider.Name, "keyId": key.ID, "keyName": key.Name,
					"upstreamModel": route.UpstreamModel, "promptTokens": prompt, "completionTokens": completion,
					"cachedTokens": cached, "ttftMs": ttft, "durationMs": log.DurationMs, "speedTps": log.SpeedTPS,
					"reroutes": reroutes, "stream": stream, "contextWindow": contextWindow,
					"estimatedPromptTokens": breakdown.EstimatedPrompt, "blocks": breakdown.Blocks,
					"estimated": breakdown.Estimated,
				})
				return
			}

			// 非 2xx：先读有限错误体，决定是否切换下一个 Key/路由
			errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
			_ = resp.Body.Close()
			cancel()
			snippet := truncate(string(errBody), 300)
			if retryableStatus(resp.StatusCode) {
				retryAfter := parseRetryAfter(resp.Header.Get("Retry-After"))
				g.markKeyFailure(key.ID, resp.StatusCode, snippet, retryAfter)
				lastStatus = resp.StatusCode
				lastErr = fmt.Sprintf("上游返回 HTTP %d：%s", resp.StatusCode, snippet)
				trace = append(trace, domain.RouteAttempt{
					TS: attemptStart.UTC(), ProviderID: provider.ID, ProviderName: provider.Name,
					KeyID: key.ID, KeyName: key.Name, UpstreamModel: route.UpstreamModel, Priority: route.Priority,
					Outcome: "upstream_error", HTTPStatus: resp.StatusCode, Error: snippet,
					DurationMs: time.Since(attemptStart).Milliseconds(),
				})
				continue
			}
			// 不可重试的 4xx 等：原样返回客户端
			trace = append(trace, domain.RouteAttempt{
				TS: attemptStart.UTC(), ProviderID: provider.ID, ProviderName: provider.Name,
				KeyID: key.ID, KeyName: key.Name, UpstreamModel: route.UpstreamModel, Priority: route.Priority,
				Outcome: "upstream_rejected", HTTPStatus: resp.StatusCode, Error: snippet,
				DurationMs: time.Since(attemptStart).Milliseconds(),
			})
			if ct := resp.Header.Get("Content-Type"); ct != "" {
				w.Header().Set("Content-Type", ct)
			}
			w.Header().Set("X-Plugento-Request-Id", reqID)
			w.WriteHeader(resp.StatusCode)
			_, _ = w.Write(errBody)
			log := newLog("FAILED", resp.StatusCode, "上游拒绝请求："+snippet, trace, reroutes)
			log.ProviderID = &provider.ID
			log.ProviderName = provider.Name
			log.KeyID = &key.ID
			log.KeyName = key.Name
			log.UpstreamModel = route.UpstreamModel
			log.Breakdown.PromptTokens = breakdown.EstimatedPrompt
			log.Breakdown.RemainingTokens = max(0, contextWindow-breakdown.EstimatedPrompt)
			g.finishLog(log, map[string]any{
				"id": reqID, "status": "FAILED", "httpStatus": resp.StatusCode, "error": log.Error,
				"clientName": clientName, "requestedModel": requestedModel,
				"providerId": provider.ID, "providerName": provider.Name, "keyId": key.ID, "keyName": key.Name,
				"upstreamModel": route.UpstreamModel, "reroutes": reroutes, "stream": stream,
			})
			return
		}
		if clientGone {
			break
		}
	}

	if clientGone || r.Context().Err() != nil {
		log := newLog("FAILED", 499, "客户端已取消", trace, reroutes)
		g.finishLog(log, map[string]any{"id": reqID, "status": "FAILED", "httpStatus": 499, "error": log.Error,
			"clientName": clientName, "requestedModel": requestedModel, "reroutes": reroutes})
		return
	}
	finalStatus := http.StatusBadGateway
	if attempts == 0 {
		finalStatus = http.StatusServiceUnavailable
	}
	msg := "所有上游均不可用：" + lastErr
	writeOpenAIError(w, finalStatus, msg, "gateway_error")
	log := newLog("FAILED", finalStatus, msg, trace, reroutes)
	log.Breakdown.PromptTokens = breakdown.EstimatedPrompt
	log.Breakdown.RemainingTokens = max(0, contextWindow-breakdown.EstimatedPrompt)
	_ = lastStatus
	g.finishLog(log, map[string]any{"id": reqID, "status": "FAILED", "httpStatus": finalStatus, "error": msg,
		"clientName": clientName, "requestedModel": requestedModel, "reroutes": reroutes, "stream": stream})
}

func (g *Gateway) forwardSuccess(w http.ResponseWriter, resp *http.Response, reqID string,
	provider domain.Provider, stream bool, requestStart time.Time) (ttftMs int64, usage tokenUsage, readErr error) {
	if resp.Header.Get("Content-Type") != "" {
		w.Header().Set("Content-Type", resp.Header.Get("Content-Type"))
	}
	if stream {
		w.Header().Set("Cache-Control", "no-cache")
		w.Header().Set("X-Accel-Buffering", "no")
	}
	w.Header().Set("X-Plugento-Request-Id", reqID)
	w.Header().Set("X-Plugento-Provider", provider.Name)
	w.WriteHeader(resp.StatusCode)
	flusher, _ := w.(http.Flusher)

	if stream {
		buf := make([]byte, 32*1024)
		parser := &sseUsageParser{}
		first := true
		for {
			n, rerr := resp.Body.Read(buf)
			if n > 0 {
				if first {
					first = false
					ttftMs = time.Since(requestStart).Milliseconds()
					g.hub.Publish("upstream.first_token", map[string]any{"id": reqID, "ttftMs": ttftMs})
				}
				parser.Feed(buf[:n])
				if _, werr := w.Write(buf[:n]); werr != nil {
					return ttftMs, parser.Result(), werr
				}
				if flusher != nil {
					flusher.Flush()
				}
			}
			if rerr != nil {
				if rerr == io.EOF {
					return ttftMs, parser.Result(), nil
				}
				return ttftMs, parser.Result(), rerr
			}
		}
	}
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return ttftMs, usage, err
	}
	ttftMs = time.Since(requestStart).Milliseconds()
	g.hub.Publish("upstream.first_token", map[string]any{"id": reqID, "ttftMs": ttftMs})
	if _, werr := w.Write(body); werr != nil {
		return ttftMs, usage, werr
	}
	usage = parseNonStreamUsage(body)
	return ttftMs, usage, nil
}

func (g *Gateway) finishLog(log domain.RequestLog, eventData map[string]any) {
	if log.Status == "COMPLETED" {
		g.hub.Publish("request.completed", eventData)
	} else {
		g.hub.Publish("request.failed", eventData)
	}
	g.enqueueLog(log)
}

func retryableStatus(status int) bool {
	switch status {
	case http.StatusUnauthorized, http.StatusForbidden, http.StatusNotFound, http.StatusRequestTimeout,
		http.StatusTooManyRequests, http.StatusInternalServerError, http.StatusBadGateway,
		http.StatusServiceUnavailable, http.StatusGatewayTimeout:
		return true
	}
	return status >= 500
}

func parseRetryAfter(value string) time.Duration {
	value = strings.TrimSpace(value)
	if value == "" {
		return 0
	}
	if secs, err := strconv.Atoi(value); err == nil && secs > 0 {
		return time.Duration(secs) * time.Second
	}
	if t, err := http.ParseTime(value); err == nil {
		if d := time.Until(t); d > 0 {
			return d
		}
	}
	return 0
}

func joinUpstreamURL(baseURL, incomingPath string) string {
	base := strings.TrimRight(strings.TrimSpace(baseURL), "/")
	suffix := "/chat/completions"
	if strings.HasSuffix(incomingPath, "/responses") {
		suffix = "/responses"
	}
	if strings.HasSuffix(base, suffix) {
		return base
	}
	return base + suffix
}

func copyForwardHeaders(dst, src http.Header) {
	for k, values := range src {
		lk := strings.ToLower(k)
		switch lk {
		case "host", "content-length", "connection", "keep-alive", "proxy-authenticate",
			"proxy-authorization", "te", "trailer", "transfer-encoding", "upgrade",
			"authorization", "x-api-key", "accept-encoding", "cookie":
			continue
		}
		for _, v := range values {
			dst.Add(k, v)
		}
	}
}

func detectClientName(r *http.Request, ck *RuntimeClientKey) string {
	if ck != nil && strings.TrimSpace(ck.Name) != "" {
		return ck.Name
	}
	if v := strings.TrimSpace(r.Header.Get("X-Plugento-Client")); v != "" {
		return truncate(v, 60)
	}
	ua := strings.ToLower(r.UserAgent())
	switch {
	case strings.Contains(ua, "claude"):
		return "Claude Code"
	case strings.Contains(ua, "codex"):
		return "Codex"
	case strings.Contains(ua, "pi"):
		return "Pi"
	case strings.Contains(ua, "plugento"):
		return "Plugento Agent"
	default:
		return "OpenAI 客户端"
	}
}

func clientKeyID(ck *RuntimeClientKey) *int64 {
	if ck == nil {
		return nil
	}
	id := ck.ID
	return &id
}

func stringValue(v any) string {
	if s, ok := v.(string); ok {
		return s
	}
	return ""
}

func boolValue(v any) bool {
	if b, ok := v.(bool); ok {
		return b
	}
	return false
}
