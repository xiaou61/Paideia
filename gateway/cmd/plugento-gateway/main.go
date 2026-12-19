package main

import (
	"context"
	"errors"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/xiaou61/plugento/gateway/internal/config"
	"github.com/xiaou61/plugento/gateway/internal/crypto"
	"github.com/xiaou61/plugento/gateway/internal/gateway"
	"github.com/xiaou61/plugento/gateway/internal/hub"
	"github.com/xiaou61/plugento/gateway/internal/store"
)

func main() {
	cfg := config.Load()
	if os.Getenv("PLUGENTO_GATEWAY_SECRET_KEY") == "" {
		log.Printf("[warn] PLUGENTO_GATEWAY_SECRET_KEY 未设置，正在使用开发默认密钥；生产环境必须显式配置")
	}
	if cfg.AdminToken == "" {
		log.Printf("[warn] PLUGENTO_GATEWAY_ADMIN_TOKEN 未设置，管理 API 当前无鉴权")
	}
	box, err := crypto.NewBox(cfg.SecretKey)
	if err != nil {
		log.Fatalf("初始化加密器失败: %v", err)
	}
	st, err := store.Open(cfg.DBPath)
	if err != nil {
		log.Fatalf("打开数据库失败: %v", err)
	}
	defer st.Close()
	h := hub.New()
	gw, err := gateway.New(cfg, st, box, h)
	if err != nil {
		log.Fatalf("初始化网关失败: %v", err)
	}
	srv := &http.Server{
		Addr:              cfg.Addr,
		Handler:           gw.Handler(),
		ReadHeaderTimeout: 10 * time.Second,
		IdleTimeout:       120 * time.Second,
		// 不设置 WriteTimeout，避免截断 SSE 长流
	}
	go func() {
		log.Printf("plugento-gateway listening on %s (data=/v1, admin=/admin/api, ui=/)", cfg.Addr)
		if err := srv.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			log.Fatalf("HTTP 服务异常: %v", err)
		}
	}()
	stop := make(chan os.Signal, 1)
	signal.Notify(stop, syscall.SIGINT, syscall.SIGTERM)
	<-stop
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	_ = srv.Shutdown(ctx)
}
