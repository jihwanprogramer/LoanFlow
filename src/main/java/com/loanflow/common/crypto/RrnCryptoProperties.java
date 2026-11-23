package com.loanflow.common.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RrnCryptoProperties {

    private final String encryptionKeyBase64;
    private final String hmacSecret;

    public RrnCryptoProperties(
            @Value("${RRN_ENCRYPTION_KEY:}") String encryptionKeyBase64,
            @Value("${RRN_HMAC_SECRET:}") String hmacSecret) {
        this.encryptionKeyBase64 = encryptionKeyBase64;
        this.hmacSecret = hmacSecret;
    }

    public String getEncryptionKeyBase64() {
        return encryptionKeyBase64;
    }

    public String getHmacSecret() {
        return hmacSecret;
    }

    public boolean hasCredentials() {
        return encryptionKeyBase64 != null && !encryptionKeyBase64.isBlank()
                && hmacSecret != null && !hmacSecret.isBlank();
    }
}
