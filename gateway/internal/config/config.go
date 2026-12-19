package config

import (
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

type Config struct {
	Addr             string
	DataDir          string
	DBPath           string
	SecretKey        string
	AdminToken       string
	RequireClientKey bool
	WebDir           string
}

func Load() Config {
	// shortcut: 未配置 secret 时用固定开发密钥并告警，生产部署必须设置 PLUGENTO_GATEWAY_SECRET_KEY。
	secret := strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_SECRET_KEY"))
	if secret == "" {
		secret = "plugento-gateway-dev-secret-change-me"
	}
	dataDir := strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_DATA_DIR"))
	if dataDir == "" {
		dataDir = "./data"
	}
	addr := strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_ADDR"))
	if addr == "" {
		addr = ":9000"
	}
	requireClient, _ := strconv.ParseBool(strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY")))
	return Config{
		Addr:             addr,
		DataDir:          dataDir,
		DBPath:           filepath.Join(dataDir, "gateway.db"),
		SecretKey:        secret,
		AdminToken:       strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_ADMIN_TOKEN")),
		RequireClientKey: requireClient,
		WebDir:           strings.TrimSpace(os.Getenv("PLUGENTO_GATEWAY_WEB_DIR")),
	}
}
