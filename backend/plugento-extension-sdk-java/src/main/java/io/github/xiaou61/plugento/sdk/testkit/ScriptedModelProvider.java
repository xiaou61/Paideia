package io.github.xiaou61.plugento.sdk.testkit;

import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 供测试/扩展作者自测用的脚本化 ModelProvider：按请求返回预设的流式片段。 */
public class ScriptedModelProvider implements ModelProvider {

    private final Function<ModelRequest, List<ModelChunk>> script;

    public ScriptedModelProvider(Function<ModelRequest, List<ModelChunk>> script) {
        this.script = script;
    }

    public static ScriptedModelProvider reply(String text) {
        return new ScriptedModelProvider(request -> List.of(
                new ModelChunk(text, List.of(), false, null, null),
                new ModelChunk("", List.of(), true, 0, 0)));
    }

    @Override
    public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
        for (ModelChunk chunk : script.apply(request)) {
            onChunk.accept(chunk);
        }
    }
}
