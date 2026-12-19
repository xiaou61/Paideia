package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 架构守卫（固定检查）：
 * 1. kernel-api 保持框架无关（不 import Spring/MyBatis）；
 * 2. Controller 不直接依赖持久化层；
 * 3. /api/v1 写接口必须标注 @AuditAction（认证接口手动写审计，白名单放行）；
 * 4. 前端业务应用不直接依赖 antd / Ant Design X / ProComponents，只通过 @plugento/ui。
 */
class ArchitectureGuardTest {

    private static final Pattern WRITE_MAPPING = Pattern.compile(
            "^\\s*@(Post|Put|Patch|Delete)Mapping\\b(.*)$");
    private static final Pattern MAPPING_PATH = Pattern.compile("@\\w+Mapping\\s*\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern CLASS_MAPPING = Pattern.compile("@RequestMapping\\s*\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern FRONTEND_FORBIDDEN_IMPORT = Pattern.compile(
            "from\\s+['\"](antd|@ant-design/x|@ant-design/pro-components)['\"]|import\\s+['\"](antd|@ant-design/x|@ant-design/pro-components)['\"]");

    @Test
    @DisplayName("kernel-api 不依赖 Spring / MyBatis")
    void kernelApiStaysFrameworkFree() throws IOException {
        Path src = backendDir().resolve("plugento-kernel-api/src/main/java");
        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles(src)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.matches("^\\s*import\\s+(static\\s+)?(org\\.springframework|org\\.apache\\.ibatis|org\\.mybatis)\\..*")) {
                    violations.add(rel(file) + ": " + line.trim());
                }
            }
        }
        assertThat(violations).as("kernel-api 必须保持不依赖 Spring / MyBatis").isEmpty();
    }

    @Test
    @DisplayName("Controller 不直接依赖持久化层")
    void controllersDoNotTouchPersistenceDirectly() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles(backendDir())) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.contains("@RestController")) {
                continue;
            }
            for (String line : text.split("\\R")) {
                if (line.matches("^\\s*import\\s+.*\\.(persistence|mapper)\\..*")) {
                    violations.add(rel(file) + ": " + line.trim());
                }
            }
        }
        assertThat(violations).as("Controller 只能调用 kernel-api/account-api 端口，不能直接 import Mapper/Row").isEmpty();
    }

    @Test
    @DisplayName("/api/v1 写接口必须标注 @AuditAction（认证接口手动写审计除外）")
    void writeEndpointsAreAudited() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles(backendDir())) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.contains("@RestController")) {
                continue;
            }
            String fileName = file.getFileName().toString();
            if ("AuthController.java".equals(fileName)) {
                continue; // 登录/刷新/退出在 AuthController 内显式写审计
            }
            String[] lines = text.split("\\R", -1);
            String classBase = "";
            Matcher classMatcher = CLASS_MAPPING.matcher(text);
            if (classMatcher.find()) {
                classBase = classMatcher.group(1);
            }
            for (int i = 0; i < lines.length; i++) {
                Matcher matcher = WRITE_MAPPING.matcher(lines[i]);
                if (!matcher.find()) {
                    continue;
                }
                String annotation = "@" + matcher.group(1) + "Mapping";
                String path = "";
                Matcher pathMatcher = MAPPING_PATH.matcher(lines[i]);
                if (pathMatcher.find()) {
                    path = pathMatcher.group(1);
                }
                String fullPath = path.startsWith("/") ? path : (classBase + (path.isEmpty() ? "" : "/" + path));
                if (!fullPath.startsWith("/api/v1")) {
                    continue; // 非管理 API（如 OTLP /v1/traces）
                }
                boolean audited = false;
                int from = Math.max(0, i - 3);
                int to = Math.min(lines.length - 1, i + 2);
                for (int j = from; j <= to; j++) {
                    if (lines[j].contains("@AuditAction")) {
                        audited = true;
                        break;
                    }
                }
                if (!audited) {
                    violations.add(rel(file) + ":" + (i + 1) + " " + annotation + " " + fullPath);
                }
            }
        }
        assertThat(violations).as("所有 /api/v1 写接口都必须加 @AuditAction，避免遗漏操作审计").isEmpty();
    }

    @Test
    @DisplayName("前端业务应用只从 @plugento/ui 引入组件库，不直接依赖 antd 系列")
    void frontendAppsUsePlugentoUiOnly() throws IOException {
        Path repo = repoRoot();
        List<Path> roots = new ArrayList<>();
        Path appsDir = repo.resolve("frontend/apps");
        if (Files.isDirectory(appsDir)) {
            try (Stream<Path> apps = Files.list(appsDir)) {
                apps.filter(Files::isDirectory).forEach(app -> roots.add(app.resolve("src")));
            }
        }
        roots.add(repo.resolve("frontend/packages/core/src"));
        roots.add(repo.resolve("frontend/packages/plugin-ui/src"));
        List<String> violations = new ArrayList<>();
        for (Path root : roots) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".ts") || p.toString().endsWith(".tsx")).toList()) {
                    String text = Files.readString(file, StandardCharsets.UTF_8);
                    if (FRONTEND_FORBIDDEN_IMPORT.matcher(text).find()) {
                        violations.add(rel(file));
                    }
                }
            }
        }
        assertThat(violations).as("业务应用只能从 @plugento/ui 导入组件，组件库二开集中在 packages/ui").isEmpty();
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.toString().contains("/target/") && !p.toString().contains("\\target\\"))
                    .toList();
        }
    }

    private static String rel(Path file) {
        return repoRoot().relativize(file).toString().replace('\\', '/');
    }

    private static Path backendDir() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("pom.xml")) && Files.isDirectory(dir.resolve("plugento-app"))) {
                return dir;
            }
            if (Files.isRegularFile(dir.resolve("backend/pom.xml"))) {
                return dir.resolve("backend");
            }
        }
        throw new IllegalStateException("找不到 backend 目录（user.dir=" + Path.of("").toAbsolutePath() + "）");
    }

    private static Path repoRoot() {
        return backendDir().getParent();
    }
}
