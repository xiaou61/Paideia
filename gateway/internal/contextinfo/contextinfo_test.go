package contextinfo

import "testing"

func TestEstimateTokens(t *testing.T) {
	if got := EstimateTokens(""); got != 0 {
		t.Fatalf("empty = %d", got)
	}
	if got := EstimateTokens("你好世界"); got != 4 {
		t.Fatalf("cjk = %d", got)
	}
	if got := EstimateTokens("abcdefgh"); got != 2 {
		t.Fatalf("ascii = %d", got)
	}
}

func TestAnalyzeChatBreakdown(t *testing.T) {
	payload := map[string]any{
		"messages": []any{
			map[string]any{"role": "system", "content": "你是企业助手"},
			map[string]any{"role": "user", "content": "请对账"},
			map[string]any{"role": "assistant", "content": "好的"},
			map[string]any{"role": "tool", "content": "{\"rows\":10}"},
			map[string]any{"role": "user", "content": "继续"},
		},
		"tools": []any{map[string]any{"type": "function", "function": map[string]any{"name": "excel"}}},
	}
	b := Analyze("/v1/chat/completions", payload, 128000)
	if !b.Estimated || b.EstimatedPrompt <= 0 || b.ContextWindow != 128000 {
		t.Fatalf("unexpected breakdown: %+v", b)
	}
	kinds := map[string]bool{}
	for _, block := range b.Blocks {
		kinds[block.Kind] = true
	}
	for _, want := range []string{"system", "tools", "tool_results", "rounds"} {
		if !kinds[want] {
			t.Errorf("missing kind %s in %+v", want, b.Blocks)
		}
	}
	if b.RemainingTokens != 128000-b.EstimatedPrompt {
		t.Errorf("remaining mismatch: %+v", b)
	}
}

func TestAnalyzeResponsesWithFiles(t *testing.T) {
	payload := map[string]any{
		"instructions": "系统指令",
		"input": []any{
			map[string]any{"role": "user", "content": []any{
				map[string]any{"type": "input_text", "text": "分析附件"},
				map[string]any{"type": "input_file", "file_id": "f1"},
			}},
		},
	}
	b := Analyze("/v1/responses", payload, 100000)
	foundFile := false
	for _, block := range b.Blocks {
		if block.Kind == "files" && block.Tokens == 1000 {
			foundFile = true
		}
	}
	if !foundFile {
		t.Fatalf("expected file block: %+v", b.Blocks)
	}
}
