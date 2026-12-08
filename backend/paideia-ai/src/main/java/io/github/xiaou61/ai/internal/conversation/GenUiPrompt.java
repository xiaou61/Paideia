package io.github.xiaou61.ai.internal.conversation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 生成式界面（OpenUI）的系统提示词。
 *
 * <p>这份提示词**不是手写在 Java 里**：它由组件库（前端 {@code @paideia/genui}）生成，
 * 落到 {@code classpath:/prompts/openui-system.md}。原因是提示词必须与组件库逐字对齐——
 * 组件增删、参数改名都要同步，手写两份必然漂移。改组件库后跑
 * {@code pnpm --filter @paideia/genui prompt} 重新生成即可，后端无需改代码。
 *
 * <p>读取失败（资源没打进包）时退回一段最小可用说明，并显式标注，避免线上"静默变成闲聊"。
 */
final class GenUiPrompt {

    private static final String VERSION = "genui-openui-v1";
    private static final String RESOURCE = "/prompts/openui-system.md";

    private static final String FALLBACK = String.join("\n",
            "你是 Paideia 学习平台里的界面生成器。用户提出需求后，用 OpenUI Lang 直接生成界面。",
            "只输出 OpenUI Lang 语句（每行 `标识符 = 表达式`），第一行为 `root = Stack(...)`。",
            "（提示词资源缺失：classpath:/prompts/openui-system.md 未找到，请检查构建资源。）");

    private static volatile String cached;

    private GenUiPrompt() {
    }

    static String system() {
        String value = cached;
        if (value == null) {
            value = load();
            cached = value;
        }
        return value;
    }

    static String version() {
        return VERSION;
    }

    private static String load() {
        try (InputStream in = GenUiPrompt.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return FALLBACK;
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
            return text.isEmpty() ? FALLBACK : text;
        } catch (IOException e) {
            return FALLBACK;
        }
    }
}
