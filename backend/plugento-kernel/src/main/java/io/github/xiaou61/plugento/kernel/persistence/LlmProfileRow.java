package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class LlmProfileRow {
    public Long id;
    public Long workspaceId;
    public String name;
    public String providerKind;
    public String baseUrl;
    public String model;
    public Integer contextWindow;
    public String apiKeyEnc;
    public String extraJson;
    public Boolean isDefault;
    public Boolean enabled;
    public Instant createdAt;
    public Instant updatedAt;
}
