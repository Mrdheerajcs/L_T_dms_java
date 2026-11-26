package com.dmsBackend.license.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * HMAC-SHA256 helper for signing API requests to the License Server.
 * Prevents MITM tampering and replay attacks.
 */
@Service
public class HmacUtil {

    private static final Logger log = LoggerFactory.getLogger(HmacUtil.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Compute HMAC-SHA256 hex of given string. */
    public String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            log.error("HMAC computation failed: {}", e.getMessage());
            throw new RuntimeException(e);
        }
    }

    /** Constant-time signature comparison (prevents timing attacks). */
    public boolean verifyHmac(String data, String expectedSig, String secret) {
        String actual = hmacSha256(data, secret);
        return MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.UTF_8),
                expectedSig.getBytes(StandardCharsets.UTF_8));
    }

    /** Generate random nonce for replay protection. */
    public String generateNonce() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Current timestamp in milliseconds. */
    public long now() {
        return System.currentTimeMillis();
    }
}