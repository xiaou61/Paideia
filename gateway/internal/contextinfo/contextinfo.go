package contextinfo

import (
	"encoding/json"
	"fmt"
	"strings"

	"github.com/xiaou61/plugento/gateway/internal/domain"
)

// EstimateTokens 粗略估算 token：CJK 约 1 token/字，ASCII 约 4 字符/token；仅用于上下文分块展示。
func EstimateTokens(text string) int {
	if text == "" {
		return 0
	}
	cjk := 0
	ascii := 0
	for _, r := range text {
		if r > 127 {
			cjk++
		} else {
			ascii++
		}
	}
	tokens := cjk + (ascii+3)/4
	if tokens == 0 {
		return 1
	}
	return tokens
}

type Counter struct {
	system   int
	tools    int
	files    int
	toolRes  int
	rounds   []int
}

func (c *Counter) contentTokens(content any) (text, file int) {
	switch v := content.(type) {
	case string:
		return EstimateTokens(v), 0
	case []any:
		var sb strings.Builder
		fileCount := 0
		for _, part := range v {
			obj, ok := part.(map[string]any)
			if !ok {
				continue
			}
			typ, _ := obj["type"].(string)
			switch typ {
			case "text", "input_text", "output_text":
				if t, ok := obj["text"].(string); ok {
					sb.WriteString(t)
					sb.WriteByte('\n')
				}
			case "image_url", "input_image", "image", "input_file", "file":
				fileCount++
			}
		}
		return EstimateTokens(sb.String()), fileCount * 1000
	default:
		if v == nil {
			return 0, 0
		}
		raw, _ := json.Marshal(v)
		return EstimateTokens(string(raw)), 0
	}
}

func estimateTools(tools any) int {
	if tools == nil {
		return 0
	}
	raw, err := json.Marshal(tools)
	if err != nil {
		return 0
	}
	return EstimateTokens(string(raw))
}

func addRound(c *Counter, tokens int) {
	if tokens <= 0 {
		return
	}
	// user/assistant 消息都归入当前轮；新 user 开新一轮。
	if len(c.rounds) == 0 {
		c.rounds = append(c.rounds, tokens)
		return
	}
	c.rounds[len(c.rounds)-1] += tokens
}

func (c *Counter) AddChat(payload map[string]any) {
	c.tools += estimateTools(payload["tools"])
	if raw, ok := payload["messages"].([]any); ok {
		for _, m := range raw {
			msg, ok := m.(map[string]any)
			if !ok {
				continue
			}
			role, _ := msg["role"].(string)
			text, file := c.contentTokens(msg["content"])
			c.files += file
			cost := text + 4
			switch role {
			case "system", "developer":
				c.system += cost
			case "tool", "function":
				c.toolRes += cost
			case "user":
				c.rounds = append(c.rounds, cost)
				if tc, ok := msg["tool_calls"]; ok && tc != nil {
					if rawTC, err := json.Marshal(tc); err == nil {
						c.toolRes += EstimateTokens(string(rawTC))
					}
				}
			case "assistant":
				if tc, ok := msg["tool_calls"]; ok && tc != nil {
					if rawTC, err := json.Marshal(tc); err == nil {
						c.toolRes += EstimateTokens(string(rawTC))
					}
				}
				if len(c.rounds) == 0 {
					c.rounds = append(c.rounds, 0)
				}
				addRound(c, cost)
			default:
				addRound(c, cost)
			}
		}
	}
}

func (c *Counter) AddResponses(payload map[string]any) {
	c.tools += estimateTools(payload["tools"])
	if instr, ok := payload["instructions"].(string); ok {
		c.system += EstimateTokens(instr)
	}
	switch input := payload["input"].(type) {
	case string:
		c.rounds = append(c.rounds, EstimateTokens(input))
	case []any:
		for _, item := range input {
			obj, ok := item.(map[string]any)
			if !ok {
				continue
			}
			typ, _ := obj["type"].(string)
			role, _ := obj["role"].(string)
			text, file := c.contentTokens(obj["content"])
			if text == 0 && typ == "function_call_output" {
				if out, ok := obj["output"].(string); ok {
					text = EstimateTokens(out)
				}
			}
			c.files += file
			cost := text + 4
			switch {
			case role == "system" || role == "developer" || typ == "system":
				c.system += cost
			case typ == "function_call_output" || role == "tool":
				c.toolRes += cost
			case role == "user":
				c.rounds = append(c.rounds, cost)
			default:
				if len(c.rounds) == 0 {
					c.rounds = append(c.rounds, 0)
				}
				addRound(c, cost)
			}
		}
	}
}

func Analyze(path string, payload map[string]any, contextWindow int) domain.Breakdown {
	c := &Counter{}
	if strings.Contains(path, "/responses") {
		c.AddResponses(payload)
	} else {
		c.AddChat(payload)
	}
	blocks := make([]domain.BreakdownBlock, 0, 8)
	tryAdd := func(key, label, kind string, tokens int) {
		if tokens > 0 {
			blocks = append(blocks, domain.BreakdownBlock{Key: key, Label: label, Kind: kind, Tokens: tokens})
		}
	}
	tryAdd("system", "系统提示词", "system", c.system)
	tryAdd("tools", "工具定义", "tools", c.tools)
	tryAdd("files", "文件 / 图片", "files", c.files)
	tryAdd("tool_results", "工具结果", "tool_results", c.toolRes)
	for i, tokens := range c.rounds {
		if tokens <= 0 {
			continue
		}
		if i < 4 {
			tryAdd(fmt.Sprintf("round_%d", i+1), fmt.Sprintf("第 %d 轮", i+1), "rounds", tokens)
		} else {
			if i == 4 {
				rest := tokens
				for _, extra := range c.rounds[5:] {
					rest += extra
				}
				tryAdd("rounds_more", fmt.Sprintf("其余 %d 轮", len(c.rounds)-4), "rounds", rest)
			}
		}
	}
	total := 0
	for _, b := range blocks {
		total += b.Tokens
	}
	return domain.Breakdown{
		Estimated:       true,
		EstimatedPrompt: total,
		Blocks:          blocks,
		ContextWindow:   contextWindow,
		RemainingTokens: max(0, contextWindow-total),
	}
}
