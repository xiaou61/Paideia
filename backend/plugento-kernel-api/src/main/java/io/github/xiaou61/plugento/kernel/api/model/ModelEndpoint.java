package io.github.xiaou61.plugento.kernel.api.model;

/**
 * 内核解析后的模型连接信息，只传给 ModelProvider，不落日志、不透出接口。
 * {@code apiKey} 可能是空串（本地无鉴权模型）。
 */
public record ModelEndpoint(String providerKind, String baseUrl, String model, String apiKey) {

    @Override
    public String toString() {
        return "ModelEndpoint{kind=" + providerKind + ", baseUrl=" + baseUrl + ", model=" + model + "}";
    }
}
