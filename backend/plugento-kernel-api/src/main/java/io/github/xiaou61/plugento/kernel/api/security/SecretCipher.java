package io.github.xiaou61.plugento.kernel.api.security;

/** 敏感字段加解密端口：内核 SecretBox 实现，供扩展/外部 Agent 等模块加密保存密钥。 */
public interface SecretCipher {

    boolean isConfigured();

    String encrypt(String plaintext);

    String decrypt(String encrypted);
}
