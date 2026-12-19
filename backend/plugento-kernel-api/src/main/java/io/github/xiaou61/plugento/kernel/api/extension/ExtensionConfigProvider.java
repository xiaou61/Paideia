package io.github.xiaou61.plugento.kernel.api.extension;

import java.util.Map;

/** 扩展配置解析契约：把扩展已保存的配置（含解密后的密钥）转换为注入插件进程的环境变量。 */
public interface ExtensionConfigProvider {

    /** 返回该扩展应注入子进程的环境变量（键已带 {@code PLUGENTO_CONFIG_} 前缀）；无配置时返回空 Map。 */
    Map<String, String> configEnv(String extensionId);
}
