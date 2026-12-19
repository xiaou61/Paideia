package io.github.xiaou61.plugento.kernel.extension;

import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi.ExtensionConfigField;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionConfigProvider;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionConfigMapper;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionConfigRow;
import io.github.xiaou61.plugento.kernel.security.SecretBox;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 按扩展 id 解析插件启动环境变量：已保存配置（含解密后的密钥）优先，否则回落 manifest 的默认值。 */
@Component
public class ExtensionConfigResolver implements ExtensionConfigProvider {

    public static final String ENV_PREFIX = "PLUGENTO_CONFIG_";

    private final ExtensionManager extensionManager;
    private final ExtensionConfigMapper configMapper;
    private final SecretBox secretBox;

    public ExtensionConfigResolver(ExtensionManager extensionManager,
            ExtensionConfigMapper configMapper,
            SecretBox secretBox) {
        this.extensionManager = extensionManager;
        this.configMapper = configMapper;
        this.secretBox = secretBox;
    }

    @Override
    public Map<String, String> configEnv(String extensionId) {
        if (extensionId == null || extensionId.isBlank()) {
            return Map.of();
        }
        List<ExtensionConfigField> fields = ExtensionConfigSchema.parse(
                extensionManager.find(extensionId)
                        .map(ExtensionManifest::configSchemaJson)
                        .orElse(null));
        if (fields.isEmpty()) {
            return Map.of();
        }
        Map<String, ExtensionConfigRow> saved = new LinkedHashMap<>();
        for (ExtensionConfigRow row : configMapper.listByExtensionId(extensionId)) {
            saved.putIfAbsent(row.configKey, row);
        }
        Map<String, String> env = new LinkedHashMap<>();
        for (ExtensionConfigField field : fields) {
            String value = null;
            ExtensionConfigRow row = saved.get(field.key());
            if (row != null && row.valueEnc != null && !row.valueEnc.isBlank()) {
                try {
                    value = secretBox.decrypt(row.valueEnc);
                } catch (RuntimeException ignored) {
                    // 密钥轮换后旧密文无法解密时回落默认值
                }
            }
            if (value == null) {
                value = field.defaultValue();
            }
            if (value != null) {
                env.put(ENV_PREFIX + field.key(), value);
            }
        }
        return env;
    }
}
