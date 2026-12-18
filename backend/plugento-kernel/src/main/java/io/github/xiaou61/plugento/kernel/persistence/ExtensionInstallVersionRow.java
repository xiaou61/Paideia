package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class ExtensionInstallVersionRow {
    public Long id;
    public Long installationId;
    public String version;
    public String manifestJson;
    public String packagePath;
    public Boolean active;
    public Instant installedAt;
}
