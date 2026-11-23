package com.loanflow.common.crypto;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class RrnCryptoService {

    private static final int AES_KEY_LENGTH_BYTES = 32;
    private static final int GCM_NONCE_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final String AES_ALGORITHM = "AES";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String MISSING_KEYS_MESSAGE =
            "RRN crypto is not configured. Set RRN_ENCRYPTION_KEY and RRN_HMAC_SECRET "
                    + "before using customer RRN operations (plaintext RRN is never stored).";

    private final RrnCryptoProperties properties;
    private final Environment environment;
    private final SecureRandom secureRandom = new SecureRandom();

    private SecretKey aesKey;
    private byte[] hmacSecretBytes;
    private boolean ready;

    public RrnCryptoService(RrnCryptoProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        if (!properties.hasCredentials()) {
            if (isProdProfile()) {
                throw new IllegalStateException(
                        "RRN_ENCRYPTION_KEY and RRN_HMAC_SECRET are required when profile 'prod' is active");
            }
            // local/dev (non-prod): allow startup; crypto methods fail closed at call time
            this.ready = false;
            return;
        }

        byte[] keyBytes = Base64.getDecoder().decode(properties.getEncryptionKeyBase64());
        if (keyBytes.length != AES_KEY_LENGTH_BYTES) {
            throw new IllegalStateException(
                    "RRN_ENCRYPTION_KEY must decode to exactly " + AES_KEY_LENGTH_BYTES + " bytes");
        }
        String hmacSecret = properties.getHmacSecret();
        this.aesKey = new SecretKeySpec(keyBytes, AES_ALGORITHM);
        this.hmacSecretBytes = hmacSecret.getBytes(StandardCharsets.UTF_8);
        this.ready = true;
    }

    public String hmac(String plainRrn) {
        requireReady();
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hmacSecretBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(plainRrn.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute RRN HMAC", ex);
        }
    }

    /**
     * AES-256-GCM encrypt. Stored format: Base64(nonce || ciphertext+tag).
     */
    public String encrypt(String plainRrn) {
        requireReady();
        try {
            byte[] nonce = new byte[GCM_NONCE_LENGTH_BYTES];
            secureRandom.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce));
            byte[] cipherText = cipher.doFinal(plainRrn.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(nonce.length + cipherText.length);
            buffer.put(nonce);
            buffer.put(cipherText);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt RRN", ex);
        }
    }

    public String decrypt(String storedEncrypted) {
        requireReady();
        try {
            byte[] combined = Base64.getDecoder().decode(storedEncrypted);
            if (combined.length <= GCM_NONCE_LENGTH_BYTES) {
                throw new IllegalArgumentException("Encrypted RRN payload is too short");
            }

            byte[] nonce = new byte[GCM_NONCE_LENGTH_BYTES];
            byte[] cipherText = new byte[combined.length - GCM_NONCE_LENGTH_BYTES];
            System.arraycopy(combined, 0, nonce, 0, GCM_NONCE_LENGTH_BYTES);
            System.arraycopy(combined, GCM_NONCE_LENGTH_BYTES, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce));
            byte[] plain = cipher.doFinal(cipherText);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Failed to decrypt RRN", ex);
        }
    }

    private void requireReady() {
        if (!ready) {
            throw new IllegalStateException(MISSING_KEYS_MESSAGE);
        }
    }

    private boolean isProdProfile() {
        return environment.matchesProfiles("prod");
    }
}
