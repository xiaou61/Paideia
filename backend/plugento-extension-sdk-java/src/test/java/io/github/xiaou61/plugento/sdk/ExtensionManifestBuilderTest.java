package io.github.xiaou61.plugento.sdk;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.policy.PolicyProvider;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import org.junit.jupiter.api.Test;

class ExtensionManifestBuilderTest {

    @Test
    void buildsManifestWithConfigSchemaAndSlots() {
        ExtensionManifest manifest = ExtensionManifestBuilder.create("my-policy", "自定义策略")
                .version("1.2.0")
                .kind(ExtensionKind.POLICY)
                .contractVersion("policy/v1")
                .description("按企业规则决定是否需要确认")
                .minHostVersion("0.0.1")
                .config(ConfigField.text("department", "适用部门").asRequired())
                .config(ConfigField.secret("webhookToken", "回调密钥"))
                .build();
        assertThat(manifest.id()).isEqualTo("my-policy");
        assertThat(manifest.kind()).isEqualTo(ExtensionKind.POLICY);
        assertThat(manifest.configSchemaJson()).contains("\"key\":\"department\"")
                .contains("\"type\":\"secret\"")
                .contains("\"required\":true");
        assertThat(manifest.minHostVersion()).isEqualTo("0.0.1");

        PolicyProvider policy = (trustLevel, descriptor) -> true;
        SlotRegistration slot = SlotRegistration.of(SlotType.POLICY, "my-policy", PolicyProvider.class, policy);
        assertThat(slot.slot()).isEqualTo(SlotType.POLICY);
        assertThat(slot.provider()).isSameAs(policy);
    }
}
