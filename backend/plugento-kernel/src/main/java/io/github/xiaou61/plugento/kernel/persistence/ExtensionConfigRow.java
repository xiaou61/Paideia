package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class ExtensionConfigRow {
    public Long id;
    public Long installationId;
    public String configKey;
    public String valueEnc;
    public Boolean isSecret;
    public Instant updatedAt;
}
