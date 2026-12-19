package gateway

import (
	"bytes"
	"encoding/json"
	"strings"

	"github.com/xiaou61/plugento/gateway/internal/contextinfo"
)

type tokenUsage struct {
	Prompt     int
	Completion int
	Cached     int
	Text       strings.Builder
}

func asInt(v any) int {
	switch n := v.(type) {
	case float64:
		return int(n)
	case int:
		return n
	case json.Number:
		i, _ := n.Int64()
		return int(i)
	}
	return 0
}

func asMap(v any) map[string]any {
	if m, ok := v.(map[string]any); ok {
		return m
	}
	return nil
}

func (u *tokenUsage) applyFromObject(obj map[string]any) bool {
	changed := false
	if usage := asMap(obj["usage"]); usage != nil {
		if v := asInt(usage["prompt_tokens"]); v > 0 {
			u.Prompt = v
			changed = true
		}
		if v := asInt(usage["input_tokens"]); v > 0 {
			u.Prompt = v
			changed = true
		}
		if v := asInt(usage["completion_tokens"]); v > 0 {
			u.Completion = v
			changed = true
		}
		if v := asInt(usage["output_tokens"]); v > 0 {
			u.Completion = v
			changed = true
		}
		if v := asInt(usage["prompt_cache_hit_tokens"]); v > 0 {
			u.Cached = v
			changed = true
		}
		if details := asMap(usage["prompt_tokens_details"]); details != nil {
			if v := asInt(details["cached_tokens"]); v > 0 {
				u.Cached = v
				changed = true
			}
		}
		if details := asMap(usage["input_tokens_details"]); details != nil {
			if v := asInt(details["cached_tokens"]); v > 0 {
				u.Cached = v
				changed = true
			}
		}
	}
	if response := asMap(obj["response"]); response != nil {
		if u.applyFromObject(response) {
			changed = true
		}
	}
	// 文本增量（用于上游未返回 usage 时估算 completion tokens）
	if choices, ok := obj["choices"].([]any); ok && len(choices) > 0 {
		if c0 := asMap(choices[0]); c0 != nil {
			if delta := asMap(c0["delta"]); delta != nil {
				if s, ok := delta["content"].(string); ok {
					u.Text.WriteString(s)
				}
			}
			if msg := asMap(c0["message"]); msg != nil {
				if s, ok := msg["content"].(string); ok {
					u.Text.WriteString(s)
				}
			}
		}
	}
	if typ, _ := obj["type"].(string); typ == "response.output_text.delta" {
		if delta, ok := obj["delta"].(string); ok {
			u.Text.WriteString(delta)
		}
	}
	return changed
}

func (u *tokenUsage) finalize(breakdownEstimated int) (prompt, completion, cached int) {
	prompt = u.Prompt
	completion = u.Completion
	if prompt <= 0 {
		prompt = breakdownEstimated
	}
	if completion <= 0 && u.Text.Len() > 0 {
		completion = contextinfo.EstimateTokens(u.Text.String())
	}
	return prompt, completion, u.Cached
}

// sseUsageParser 逐块解析 SSE 中的 data: JSON，提取 usage 与文本增量。
type sseUsageParser struct {
	buf   bytes.Buffer
	line  bytes.Buffer
	usage tokenUsage
}

func (p *sseUsageParser) Feed(chunk []byte) {
	for _, b := range chunk {
		if b == '\n' {
			p.processLine(p.line.Bytes())
			p.line.Reset()
		} else {
			p.line.WriteByte(b)
		}
	}
}

func (p *sseUsageParser) processLine(line []byte) {
	line = bytes.TrimSpace(line)
	if !bytes.HasPrefix(line, []byte("data:")) {
		return
	}
	payload := bytes.TrimSpace(line[5:])
	if len(payload) == 0 || bytes.Equal(payload, []byte("[DONE]")) {
		return
	}
	var obj map[string]any
	dec := json.NewDecoder(bytes.NewReader(payload))
	dec.UseNumber()
	if err := dec.Decode(&obj); err != nil {
		return
	}
	p.usage.applyFromObject(obj)
}

func (p *sseUsageParser) Result() tokenUsage {
	if p.line.Len() > 0 {
		p.processLine(p.line.Bytes())
		p.line.Reset()
	}
	return p.usage
}

func parseNonStreamUsage(body []byte) tokenUsage {
	var u tokenUsage
	var obj map[string]any
	dec := json.NewDecoder(bytes.NewReader(body))
	dec.UseNumber()
	if err := dec.Decode(&obj); err == nil {
		u.applyFromObject(obj)
	}
	return u
}
