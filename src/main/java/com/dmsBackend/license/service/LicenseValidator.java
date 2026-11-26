package com.dmsBackend.license.service;

import com.dmsBackend.license.config.LicenseProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

/**
 * Validates a raw license string (offline signature check).
 * Format expected from license server:
 *
 *   <BASE64_PAYLOAD>.<BASE64_RSA_SIGNATURE>
 *
 * PAYLOAD = Base64( JSON ) :
 * {
 *   "licenseKey":   "DMS-2025-CUST42-KEY-001",
 *   "customerId":   "CUST42",
 *   "customerName": "ACME Power Ltd",
 *   "maxUsers":     50,
 *   "maxConcurrent":10,
 *   "issuedAt":     "2025-01-15T00:00:00Z",
 *   "expiresAt":    "2026-01-15T00:00:00Z",
 *   "isTrial":      false,
 *   "gracePeriodDays": 30,
 *   "hardwareId":   "a8f5c3...9d2e"  (null = floating)
 * }
 */
@Service
public class LicenseValidator {

    private static final Logger log = LoggerFactory.getLogger(LicenseValidator.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_DATE_TIME;

    private final LicenseProperties props;
    private final CryptoService cryptoService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LicenseValidator(LicenseProperties props, CryptoService cryptoService) {
        this.props = props;
        this.cryptoService = cryptoService;
    }

    /**
     * @return parsed payload if valid; throws exception otherwise.
     */
    public ParsedLicense verify(String rawLicense, String currentHardwareId) throws Exception {
        if (rawLicense == null || rawLicense.isBlank()) {
            throw new IllegalArgumentException("Empty license");
        }

        String trimmed = rawLicense.trim().replaceAll("\\s+", "");
        String[] parts = trimmed.split("\\.");
        if (parts.length != 2) {
            throw new IllegalArgumentException("License must be in format PAYLOAD.SIGNATURE");
        }

        String payloadB64 = parts[0];
        String signatureB64 = parts[1];

        // 1) Signature check (RSA-2048 SHA256)
        String payloadJson = new String(Base64.getDecoder().decode(payloadB64));
        boolean validSig = cryptoService.verifyRsaSignature(
                payloadJson,
                signatureB64,
                props.getPublicKey()
        );
        if (!validSig) {
            log.error("License signature verification FAILED");
            throw new SecurityException("Invalid license signature");
        }

        // 2) Parse payload
        JsonNode node = objectMapper.readTree(payloadJson);

        ParsedLicense parsed = new ParsedLicense();
        parsed.licenseKey       = node.path("licenseKey").asText();
        parsed.customerId       = node.path("customerId").asText(null);
        parsed.customerName     = node.path("customerName").asText(null);
        parsed.maxUsers         = node.path("maxUsers").asInt(0);
        parsed.maxConcurrent    = node.path("maxConcurrent").asInt(0);
        parsed.issuedAt         = LocalDateTime.parse(node.path("issuedAt").asText(), ISO);
        parsed.expiresAt        = LocalDateTime.parse(node.path("expiresAt").asText(), ISO);
        parsed.isTrial          = node.path("isTrial").asBoolean(false);
        parsed.gracePeriodDays  = node.path("gracePeriodDays").asInt(0);
        String hw = node.path("hardwareId").asText(null);
        parsed.hardwareId       = (hw == null || hw.isBlank()) ? null : hw;

        // 3) Hardware check
        if (parsed.hardwareId != null && !parsed.hardwareId.equalsIgnoreCase(currentHardwareId)) {
            log.error("License hardware mismatch | expected={} actual={}",
                    mask(parsed.hardwareId), mask(currentHardwareId));
            throw new SecurityException("License is bound to a different server");
        }

        // 4) Sanity
        if (parsed.maxUsers <= 0 || parsed.maxConcurrent <= 0) {
            throw new IllegalArgumentException("Invalid limits in license");
        }
        if (parsed.maxConcurrent > parsed.maxUsers) {
            throw new IllegalArgumentException("Concurrent > total users is invalid");
        }

        log.info("License verified successfully | key={} customer={} expiresAt={}",
                parsed.licenseKey, parsed.customerName, parsed.expiresAt);

        return parsed;
    }

    private String mask(String s) {
        if (s == null || s.length() < 8) return "***";
        return s.substring(0, 4) + "***" + s.substring(s.length() - 4);
    }

    // ───── DTO ─────
    public static class ParsedLicense {
        public String licenseKey;
        public String customerId;
        public String customerName;
        public int maxUsers;
        public int maxConcurrent;
        public LocalDateTime issuedAt;
        public LocalDateTime expiresAt;
        public boolean isTrial;
        public int gracePeriodDays;
        public String hardwareId;
    }
}