package domain

import "time"

type Provider struct {
	ID             int64     `json:"id"`
	Name           string    `json:"name"`
	Kind           string    `json:"kind"`
	BaseURL        string    `json:"baseUrl"`
	TimeoutSeconds int       `json:"timeoutSeconds"`
	Enabled        bool      `json:"enabled"`
	CreatedAt      time.Time `json:"createdAt"`
	UpdatedAt      time.Time `json:"updatedAt"`
}

type ProviderKey struct {
	ID            int64      `json:"id"`
	ProviderID    int64      `json:"providerId"`
	Name          string     `json:"name"`
	APIKeyEnc     string     `json:"-"`
	KeyPrefix     string     `json:"keyPrefix"`
	Weight        int        `json:"weight"`
	Enabled       bool       `json:"enabled"`
	CooldownUntil *time.Time `json:"cooldownUntil,omitempty"`
	LastError     string     `json:"lastError,omitempty"`
	CreatedAt     time.Time  `json:"createdAt"`
	UpdatedAt     time.Time  `json:"updatedAt"`
}

type Route struct {
	ID            int64  `json:"id"`
	ModelID       int64  `json:"modelId"`
	ProviderID    int64  `json:"providerId"`
	ProviderName  string `json:"providerName"`
	UpstreamModel string `json:"upstreamModel"`
	Priority      int    `json:"priority"`
	Weight        int    `json:"weight"`
	Enabled       bool   `json:"enabled"`
}

type Model struct {
	ID            int64     `json:"id"`
	Alias         string    `json:"alias"`
	ContextWindow int       `json:"contextWindow"`
	Enabled       bool      `json:"enabled"`
	Routes        []Route   `json:"routes"`
	CreatedAt     time.Time `json:"createdAt"`
	UpdatedAt     time.Time `json:"updatedAt"`
}

type ClientKey struct {
	ID              int64     `json:"id"`
	Name            string    `json:"name"`
	KeyHash         string    `json:"-"`
	KeyPrefix       string    `json:"keyPrefix"`
	AllowedModels   []string  `json:"allowedModels"`
	AllowedJSON     string    `json:"-"`
	Enabled         bool      `json:"enabled"`
	CreatedAt       time.Time `json:"createdAt"`
	UpdatedAt       time.Time `json:"updatedAt"`
	PlainKey        string    `json:"key,omitempty"`
}

type BreakdownBlock struct {
	Key    string `json:"key"`
	Label  string `json:"label"`
	Kind   string `json:"kind"`
	Tokens int    `json:"tokens"`
}

type Breakdown struct {
	Estimated          bool             `json:"estimated"`
	EstimatedPrompt    int              `json:"estimatedPromptTokens"`
	Blocks             []BreakdownBlock `json:"blocks"`
	PromptTokens       int              `json:"promptTokens"`
	CompletionTokens   int              `json:"completionTokens"`
	CachedTokens       int              `json:"cachedTokens"`
	ContextWindow      int              `json:"contextWindow"`
	RemainingTokens    int              `json:"remainingTokens"`
}

type RouteAttempt struct {
	TS            time.Time `json:"ts"`
	ProviderID    int64     `json:"providerId"`
	ProviderName  string    `json:"providerName"`
	KeyID         int64     `json:"keyId"`
	KeyName       string    `json:"keyName"`
	UpstreamModel string    `json:"upstreamModel"`
	Priority      int       `json:"priority"`
	Outcome       string    `json:"outcome"`
	HTTPStatus    int       `json:"httpStatus"`
	Error         string    `json:"error,omitempty"`
	DurationMs    int64     `json:"durationMs"`
}

type RequestLog struct {
	ID               string          `json:"id"`
	TS               time.Time       `json:"ts"`
	Path             string          `json:"path"`
	ClientName       string          `json:"clientName"`
	ClientKeyID      *int64          `json:"clientKeyId,omitempty"`
	RequestedModel   string          `json:"requestedModel"`
	ProviderID       *int64          `json:"providerId,omitempty"`
	ProviderName     string          `json:"providerName"`
	KeyID            *int64          `json:"keyId,omitempty"`
	KeyName          string          `json:"keyName"`
	UpstreamModel    string          `json:"upstreamModel"`
	Status           string          `json:"status"`
	HTTPStatus       int             `json:"httpStatus"`
	Error            string          `json:"error,omitempty"`
	PromptTokens     int             `json:"promptTokens"`
	CompletionTokens int             `json:"completionTokens"`
	CachedTokens     int             `json:"cachedTokens"`
	TTFTMs           int64           `json:"ttftMs"`
	DurationMs       int64           `json:"durationMs"`
	SpeedTPS         float64         `json:"speedTps"`
	Reroutes         int             `json:"reroutes"`
	Stream           bool            `json:"stream"`
	Breakdown        *Breakdown      `json:"breakdown,omitempty"`
	RouteTrace       []RouteAttempt  `json:"routeTrace,omitempty"`
}
