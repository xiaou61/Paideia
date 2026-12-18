package io.github.xiaou61.plugento.kernel.api.model;

import java.util.function.Consumer;

/** 模型供应商槽位契约：OpenAI 兼容适配器、厂商原生 SDK、Ollama 等都实现它。 */
public interface ModelProvider {

    void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk);
}
