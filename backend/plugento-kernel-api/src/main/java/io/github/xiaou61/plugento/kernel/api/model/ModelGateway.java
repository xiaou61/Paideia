package io.github.xiaou61.plugento.kernel.api.model;

import java.util.function.Consumer;

/** 内核提供给 Harness 的模型回调：选择 Profile / Provider、限流、计量都由内核完成。 */
public interface ModelGateway {

    void stream(ModelRequest request, Consumer<ModelChunk> onChunk);
}
