package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 迁移版本号守卫：所有迁移必须是 {@code V<14位时间戳>__描述.sql}，且不能有同秒重复。 */
class MigrationVersionFormatTest {

    private static final Pattern TIMESTAMP = Pattern.compile("^V(\\d{14})__[a-z0-9_]+\\.sql$");

    @Test
    @DisplayName("迁移文件名使用 14 位时间戳且不重复")
    void migrationsUseTimestampVersions() throws IOException {
        Path dir = migrationDir();
        List<String> violations = new ArrayList<>();
        Set<String> versions = new HashSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> migrations = files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().toLowerCase().endsWith(".sql"))
                    .sorted()
                    .toList();
            assertThat(migrations).as("迁移目录不应为空").isNotEmpty();
            for (Path file : migrations) {
                String name = file.getFileName().toString();
                Matcher m = TIMESTAMP.matcher(name);
                if (!m.matches()) {
                    violations.add(name + " → 必须是 V<14位时间戳>__小写描述.sql（例如 V20261218161000__init_schema.sql）");
                } else if (!versions.add(m.group(1))) {
                    violations.add(name + " → 与另一个迁移使用了同一秒的时间戳");
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    private static Path migrationDir() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            Path direct = dir.resolve("src/main/resources/db/migration");
            if (Files.isDirectory(direct) && dir.getFileName() != null
                    && dir.getFileName().toString().equals("plugento-app")) {
                return direct;
            }
            Path underBackend = dir.resolve("plugento-app/src/main/resources/db/migration");
            if (Files.isDirectory(underBackend)) {
                return underBackend;
            }
            Path underRoot = dir.resolve("backend/plugento-app/src/main/resources/db/migration");
            if (Files.isDirectory(underRoot)) {
                return underRoot;
            }
        }
        throw new IllegalStateException("找不到 plugento-app 迁移目录（user.dir=" + Path.of("").toAbsolutePath() + "）");
    }
}
