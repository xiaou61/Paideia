# Plugento Plugin SDK (Java)

零依赖 Java 插件 SDK（仅使用 JDK，自带极简 JSON 读写），用于把 Java 逻辑封装成 Plugento 的 MCP stdio 插件。

```java
import io.github.xiaou61.plugento.pluginsdk.Plugin;
import java.util.Map;

public class Main {
    public static void main(String[] args) throws Exception {
        Plugin plugin = new Plugin("hello-plugin", "0.1.0");
        plugin.tool("hello", "向某人问好",
                Map.of("type", "object", "properties", Map.of("name", Map.of("type", "string"))),
                args -> "你好，" + args.getOrDefault("name", "世界"),
                true, false);
        plugin.serve();
    }
}
```

编译与使用：

```bash
javac -d out sdk/plugin-sdk-java/src/main/java/io/github/xiaou61/plugento/pluginsdk/*.java
```

插件目录 `plugin.json`：

```json
{
  "apiVersion": "plugento/v1",
  "id": "hello-java",
  "name": "Java 示例插件",
  "version": "0.1.0",
  "kind": "tool-plugin",
  "trustLevel": "community",
  "runtime": { "type": "stdio", "command": ["java", "-cp", "out", "Main"], "cwd": "." }
}
```

`ToolResult` 支持返回结构化产物：

```java
new Plugin.ToolResult("已生成结果", Map.of("artifacts", List.of(Map.of("file", "/path/out.xlsx", "name", "结果.xlsx"))), false)
```
