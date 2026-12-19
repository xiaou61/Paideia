package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * 模块边界的构建期门槛：
 *
 * <ol>
 *   <li>Maven POM 声明的内部依赖必须落在模块划分允许的方向内（内核不依赖任何 builtin 模块）</li>
 *   <li>模块间源码只能 import 对方的 {@code .api.} 包，不能碰内部实现包（{@code plugento-app} 只做装配豁免）</li>
 *   <li>模块依赖图不得有环</li>
 * </ol>
 */
class ModularityTest {

    private static final List<String> MODULES = List.of(
            "plugento-common",
            "plugento-kernel-api",
            "plugento-kernel",
            "plugento-account",
            "plugento-builtin-harness",
            "plugento-builtin-mcp",
            "plugento-builtin-llm",
            "plugento-builtin-files",
            "plugento-web",
            "plugento-extension-sdk-java",
            "plugento-external-agent",
            "plugento-app");

    private static final Map<String, Set<String>> ALLOWED = Map.ofEntries(
            Map.entry("plugento-common", Set.of()),
            Map.entry("plugento-kernel-api", Set.of("plugento-common")),
            Map.entry("plugento-kernel", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-account", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-builtin-harness", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-builtin-mcp", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-builtin-llm", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-builtin-files", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-web", Set.of("plugento-common", "plugento-kernel-api", "plugento-kernel", "plugento-account")),
            Map.entry("plugento-extension-sdk-java", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-external-agent", Set.of("plugento-common", "plugento-kernel-api")),
            Map.entry("plugento-app", Set.of(
                    "plugento-common",
                    "plugento-kernel-api",
                    "plugento-kernel",
                    "plugento-account",
                    "plugento-builtin-harness",
                    "plugento-builtin-mcp",
                    "plugento-builtin-llm",
                    "plugento-builtin-files",
                    "plugento-web",
                    "plugento-extension-sdk-java",
                    "plugento-external-agent")));

    private static final Map<String, String> PACKAGE_ROOT_TO_MODULE = Map.ofEntries(
            Map.entry("common", "plugento-common"),
            Map.entry("kernel.api", "plugento-kernel-api"),
            Map.entry("kernel", "plugento-kernel"),
            Map.entry("account", "plugento-account"),
            Map.entry("builtin.harness", "plugento-builtin-harness"),
            Map.entry("builtin.mcp", "plugento-builtin-mcp"),
            Map.entry("builtin.llm", "plugento-builtin-llm"),
            Map.entry("builtin.files", "plugento-builtin-files"),
            Map.entry("web", "plugento-web"),
            Map.entry("sdk", "plugento-extension-sdk-java"),
            Map.entry("external", "plugento-external-agent"));

    private static final Pattern IMPORT = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?io\\.github\\.xiaou61\\.plugento\\.([A-Za-z0-9_.]+)\\s*;");

    @Test
    @DisplayName("POM 声明的模块依赖落在允许方向内，且依赖图无环")
    void declaredDependenciesFollowModuleRules() throws Exception {
        Map<String, Set<String>> declared = new LinkedHashMap<>();
        for (String module : MODULES) {
            declared.put(module, declaredInternalDependencies(
                    backendDir().resolve(module).resolve("pom.xml"), module));
        }

        for (String module : MODULES) {
            assertThat(declared.get(module))
                    .as(module + " 的依赖必须落在模块划分允许的方向内")
                    .isSubsetOf(ALLOWED.get(module));
        }
        assertThat(declared.get("plugento-kernel"))
                .as("内核不得依赖任何 builtin 模块")
                .doesNotContain("plugento-builtin-harness", "plugento-builtin-mcp",
                        "plugento-builtin-llm", "plugento-builtin-files");
        assertThat(declared.get("plugento-app"))
                .as("app 负责装配全部模块")
                .containsExactlyInAnyOrderElementsOf(
                        MODULES.stream().filter(m -> !m.equals("plugento-app")).toList());

        List<String> cycles = findCycles(declared);
        assertThat(cycles).as("模块依赖图不得有环").isEmpty();
    }

    @Test
    @DisplayName("模块间源码只能 import 对方的 .api. 包")
    void crossModuleImportsOnlyThroughApiPackages() throws IOException {
        Map<String, Set<String>> declared = new LinkedHashMap<>();
        for (String module : MODULES) {
            try {
                declared.put(module, declaredInternalDependencies(
                        backendDir().resolve(module).resolve("pom.xml"), module));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        List<String> violations = new ArrayList<>();
        for (String module : MODULES) {
            if (module.equals("plugento-app")) {
                continue;
            }
            Path src = backendDir().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(src)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        Matcher m = IMPORT.matcher(line);
                        if (!m.find()) {
                            continue;
                        }
                        String imported = m.group(1);
                        String owner = ownerOf(imported);
                        if (owner == null || owner.equals(module)) {
                            continue;
                        }
                        boolean isApi = isApiImport(owner, imported);
                        boolean declaredDep = declared.get(module).contains(owner);
                        if (!isApi || !declaredDep) {
                            violations.add(module + " -> " + imported + "（owner=" + owner
                                    + ", api=" + isApi + ", declared=" + declaredDep + "）");
                        }
                    }
                }
            }
        }
        assertThat(violations).as("跨模块 import 必须走 .api. 包且 POM 已声明依赖").isEmpty();
    }

    private static boolean isApiImport(String owner, String imported) {
        if (owner.equals("plugento-common")) {
            return imported.startsWith("common.");
        }
        if (owner.equals("plugento-kernel-api")) {
            return imported.equals("kernel.api") || imported.startsWith("kernel.api.");
        }
        for (Map.Entry<String, String> e : PACKAGE_ROOT_TO_MODULE.entrySet()) {
            if (e.getValue().equals(owner)) {
                String prefix = e.getKey() + ".api.";
                return imported.startsWith(prefix);
            }
        }
        return false;
    }

    private static String ownerOf(String imported) {
        String bestMatch = null;
        String bestOwner = null;
        for (Map.Entry<String, String> e : PACKAGE_ROOT_TO_MODULE.entrySet()) {
            String root = e.getKey();
            boolean matches = imported.equals(root) || imported.startsWith(root + ".");
            if (matches && (bestMatch == null || root.length() > bestMatch.length())) {
                bestMatch = root;
                bestOwner = e.getValue();
            }
        }
        return bestOwner;
    }

    private static Set<String> declaredInternalDependencies(Path pom, String self) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(pom.toFile());
        NodeList deps = doc.getElementsByTagName("dependency");
        Set<String> out = new TreeSet<>();
        for (int i = 0; i < deps.getLength(); i++) {
            Element dep = (Element) deps.item(i);
            String artifact = childText(dep, "artifactId");
            if (artifact.startsWith("plugento-") && !artifact.equals(self)) {
                out.add(artifact);
            }
        }
        return out;
    }

    private static String childText(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        return nl.getLength() == 0 ? "" : nl.item(0).getTextContent().trim();
    }

    private static List<String> findCycles(Map<String, Set<String>> graph) {
        List<String> cycles = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        for (String node : graph.keySet()) {
            dfs(node, graph, new LinkedHashSet<>(), visited, cycles);
        }
        return cycles;
    }

    private static void dfs(String node, Map<String, Set<String>> graph, Set<String> path,
            Set<String> visited, List<String> cycles) {
        if (path.contains(node)) {
            cycles.add(String.join(" -> ", path) + " -> " + node);
            return;
        }
        if (!visited.add(node)) {
            return;
        }
        path.add(node);
        for (String next : graph.getOrDefault(node, Set.of())) {
            dfs(next, graph, path, visited, cycles);
        }
        path.remove(node);
    }

    private static Path backendDir() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("pom.xml")) && Files.isDirectory(dir.resolve("plugento-app"))) {
                return dir;
            }
            if (Files.isRegularFile(dir.resolve("backend/pom.xml"))) {
                return dir.resolve("backend");
            }
        }
        throw new IllegalStateException("找不到 backend 目录（user.dir=" + Path.of("").toAbsolutePath() + "）");
    }
}
