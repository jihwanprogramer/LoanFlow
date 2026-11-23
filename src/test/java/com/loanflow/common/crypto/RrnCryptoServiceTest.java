package com.loanflow.common.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RrnCryptoServiceTest {

    private static final String TEST_KEY_BASE64 =
            "AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA=";
    private static final String TEST_HMAC_SECRET = "test-hmac-secret-for-loanflow-only";
    private static final String SAMPLE_RRN = "900101-1234567";

    @Test
    @DisplayName("local profile without keys: startup succeeds, crypto calls fail closed")
    void localWithoutKeys_initOk_opsThrow() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");

        RrnCryptoService service = new RrnCryptoService(new RrnCryptoProperties("", ""), env);
        service.init();

        assertThatThrownBy(() -> service.hmac(SAMPLE_RRN))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RRN crypto is not configured");
        assertThatThrownBy(() -> service.encrypt(SAMPLE_RRN))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("plaintext RRN is never stored");
        assertThatThrownBy(() -> service.decrypt("anything"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("prod profile without keys: startup fails")
    void prodWithoutKeys_initFails() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        RrnCryptoService service = new RrnCryptoService(new RrnCryptoProperties("", ""), env);

        assertThatThrownBy(service::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("required when profile 'prod'");
    }

    @Test
    @DisplayName("configured keys: encrypt/decrypt round-trip and hmac are stable")
    void withKeys_roundTripAndHmac() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");

        RrnCryptoService service = new RrnCryptoService(
                new RrnCryptoProperties(TEST_KEY_BASE64, TEST_HMAC_SECRET), env);
        service.init();

        String encrypted = service.encrypt(SAMPLE_RRN);
        assertThat(service.decrypt(encrypted)).isEqualTo(SAMPLE_RRN);

        String hmac1 = service.hmac(SAMPLE_RRN);
        String hmac2 = service.hmac(SAMPLE_RRN);
        assertThat(hmac1).isEqualTo(hmac2).hasSize(64);
        assertThat(encrypted).isNotEqualTo(SAMPLE_RRN);
    }
}
