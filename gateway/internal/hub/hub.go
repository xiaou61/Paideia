package hub

import (
	"encoding/json"
	"sync"
	"time"
)

type Event struct {
	Type string `json:"type"`
	TS   string `json:"ts"`
	Data any    `json:"data"`
}

// Hub 管理实时事件订阅者；慢客户端直接丢弃事件，不阻塞数据面。
type Hub struct {
	mu      sync.RWMutex
	clients map[chan []byte]struct{}
	ring    [][]byte
	seq     uint64
}

const maxRing = 80

func New() *Hub {
	return &Hub{clients: make(map[chan []byte]struct{})}
}

func (h *Hub) Publish(eventType string, data any) {
	ev := Event{Type: eventType, TS: time.Now().UTC().Format(time.RFC3339Nano), Data: data}
	payload, err := json.Marshal(ev)
	if err != nil {
		return
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	h.seq++
	h.ring = append(h.ring, payload)
	if len(h.ring) > maxRing {
		h.ring = h.ring[len(h.ring)-maxRing:]
	}
	for ch := range h.clients {
		select {
		case ch <- payload:
		default:
		}
	}
}

func (h *Hub) Subscribe() (chan []byte, func()) {
	ch := make(chan []byte, 64)
	h.mu.Lock()
	h.clients[ch] = struct{}{}
	backlog := append([][]byte(nil), h.ring...)
	h.mu.Unlock()
	for _, payload := range backlog {
		select {
		case ch <- payload:
		default:
		}
	}
	return ch, func() {
		h.mu.Lock()
		delete(h.clients, ch)
		h.mu.Unlock()
	}
}
