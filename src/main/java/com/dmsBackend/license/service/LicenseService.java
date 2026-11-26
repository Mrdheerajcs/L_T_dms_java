package com.dmsBackend.license.service;

import com.dmsBackend.license.config.LicenseProperties;
import com.dmsBackend.license.entity.License;
import com.dmsBackend.license.entity.LicenseStatus;
import com.dmsBackend.license.repository.LicenseRepository;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.UserSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Optional;

@Service
public class LicenseService {

    private static final Logger log = LoggerFactory.getLogger(LicenseService.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_DATE_TIME;

    private final LicenseRepository licenseRepository;
    private final LicenseProperties props;
    private final CryptoService cryptoService;
    private final HardwareFingerprintService hardwareService;
    private final LicenseValidator validator;
    private final EmployeeRepository employeeRepository;
    private final UserSessionRepository userSessionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile CachedLicense cached;

    public LicenseService(LicenseRepository licenseRepository,
                          LicenseProperties props,
                          CryptoService cryptoService,
                          HardwareFingerprintService hardwareService,
                          LicenseValidator validator,
                          EmployeeRepository employeeRepository,
                          UserSessionRepository userSessionRepository) {
        this.licenseRepository = licenseRepository;
        this.props = props;
        this.cryptoService = cryptoService;
        this.hardwareService = hardwareService;
        this.validator = validator;
        this.employeeRepository = employeeRepository;
        this.userSessionRepository = userSessionRepository;
    }

    @PostConstruct
    public void init() {
        try {
            refreshCache();
            log.info("License cache initialized | status={}", cached != null ? cached.status : "NOT_ACTIVATED");
        } catch (Exception e) {
            log.error("License init failed: {}", e.getMessage(), e);
            cached = CachedLicense.notActivated();
        }
    }

    @Scheduled(fixedDelay = 5 * 60 * 1000)
    public void refreshCache() {
        try {
            Optional<License> opt = licenseRepository.findActiveLicense();
            if (opt.isEmpty()) {
                cached = CachedLicense.notActivated();
                return;
            }
            License lic = opt.get();
            cached = buildCached(lic);
        } catch (Exception e) {
            log.error("License cache refresh error: {}", e.getMessage(), e);
        }
    }

    // ═══════════════════════════════════════════════════
    //              PUBLIC APIS
    // ═══════════════════════════════════════════════════

    public String getHardwareId() {
        return hardwareService.getHardwareId();
    }

    @Transactional
    public License activate(String rawLicense) throws Exception {
        String hwId = hardwareService.getHardwareId();
        LicenseValidator.ParsedLicense parsed = validator.verify(rawLicense, hwId);

        Optional<License> existing = licenseRepository.findActiveLicense();
        if (existing.isPresent()) {
            License ex = existing.get();
            if (ex.getStatus().equals("ACTIVE") && !ex.isExpired()) {
                throw new IllegalStateException(
                        "An active license already exists. Contact support to change limits.");
            }
            ex.setStatus("REVOKED");
            licenseRepository.save(ex);
        }

        SecretKeySpec aesKey = cryptoService.deriveAesKey(hwId);
        String encrypted = cryptoService.aesEncrypt(rawLicense, aesKey);
        String checksum = cryptoService.sha256Hex(encrypted);

        License lic = new License();
        lic.setLicenseKey(parsed.licenseKey);
        lic.setCustomerId(parsed.customerId);
        lic.setCustomerName(parsed.customerName);
        lic.setMaxUsers(parsed.maxUsers);
        lic.setMaxConcurrentUsers(parsed.maxConcurrent);
        lic.setActivatedAt(LocalDateTime.now());
        lic.setExpiresAt(parsed.expiresAt);
        lic.setIsTrial(parsed.isTrial);
        lic.setGracePeriodDays(parsed.gracePeriodDays);
        lic.setHardwareId(hwId);
        lic.setEncryptedPayload(encrypted);
        lic.setPayloadChecksum(checksum);
        lic.setStatus("ACTIVE");
        lic.setLastHeartbeatAt(LocalDateTime.now());

        licenseRepository.save(lic);
        writeDiskBackup(rawLicense);
        refreshCache();

        log.info("License ACTIVATED | key={} customer={} maxUsers={} maxConcurrent={}",
                parsed.licenseKey, parsed.customerName, parsed.maxUsers, parsed.maxConcurrent);

        return lic;
    }

    public CachedLicense getCached() {
        if (cached == null) refreshCache();
        return cached;
    }

    public boolean isReadOnly() {
        CachedLicense c = getCached();
        return c.status == LicenseStatus.EXPIRED
                || c.status == LicenseStatus.REVOKED
                || c.status == LicenseStatus.INVALID
                || c.status == LicenseStatus.NOT_ACTIVATED;
    }

    public boolean canCreateUser() {
        if (isReadOnly()) return false;
        CachedLicense c = getCached();
        if (c.maxUsers <= 0) return false;
        long count = employeeRepository.count();
        return count < c.maxUsers;
    }

    public boolean canLogin(Integer employeeId) {
        if (isReadOnly()) return false;
        CachedLicense c = getCached();
        if (c.maxConcurrent <= 0) return false;

        // 🔥 CHECK 1: Kya yeh same user pehle se logged in hai?
        if (employeeId != null) {
            boolean isSameUserActive = userSessionRepository.isEmployeeActive(employeeId);
            if (isSameUserActive) {
                // Same user hai, isko allow karo (count nahi badhega)
                return true;
            }
        }

        // 🔥 CHECK 2: Agar naya user hai, toh unique active users count karo
        long activeUniqueUsers = userSessionRepository.countDistinctActiveUsers();
        return activeUniqueUsers < c.maxConcurrent;
    }


    public long getActiveSessionCount() {
        return userSessionRepository.countDistinctActiveUsers();
    }

    public long getUserCount() {
        return employeeRepository.count();
    }

    // ═══════════════════════════════════════════════════
    //     🔥 CRITICAL: TAMPER-PROOF CACHE BUILDER
    // ═══════════════════════════════════════════════════

    private CachedLicense buildCached(License lic) {
        CachedLicense c = new CachedLicense();

        // ── Step 1: Checksum verify ──
        try {
            String actual = cryptoService.sha256Hex(lic.getEncryptedPayload());
            if (!actual.equals(lic.getPayloadChecksum())) {
                log.error("❌ TAMPERING: payload checksum mismatch | key={}", lic.getLicenseKey());
                c.status = LicenseStatus.INVALID;
                return c;
            }
        } catch (Exception e) {
            log.error("❌ Checksum compute failed: {}", e.getMessage());
            c.status = LicenseStatus.INVALID;
            return c;
        }

        // ── Step 2: Decrypt payload ──
        String payloadJson;
        String signatureB64;
        try {
            SecretKeySpec aesKey = cryptoService.deriveAesKey(lic.getHardwareId());
            String decryptedRaw = cryptoService.aesDecrypt(lic.getEncryptedPayload(), aesKey);
            String[] parts = decryptedRaw.split("\\.");
            if (parts.length != 2) {
                log.error("❌ TAMPERING: decrypted payload malformed");
                c.status = LicenseStatus.INVALID;
                return c;
            }
            payloadJson = new String(Base64.getDecoder().decode(parts[0]));
            signatureB64 = parts[1];
        } catch (Exception e) {
            log.error("❌ Payload decryption failed (wrong hardware?): {}", e.getMessage());
            c.status = LicenseStatus.INVALID;
            return c;
        }

        // ── Step 3: Verify RSA signature ──
        try {
            boolean validSig = cryptoService.verifyRsaSignature(
                    payloadJson, signatureB64, props.getPublicKey());
            if (!validSig) {
                log.error("❌ TAMPERING: RSA signature invalid | key={}", lic.getLicenseKey());
                c.status = LicenseStatus.INVALID;
                return c;
            }
        } catch (Exception e) {
            log.error("❌ Signature verify error: {}", e.getMessage());
            c.status = LicenseStatus.INVALID;
            return c;
        }

        // ── Step 4: Parse payload JSON ──
        JsonNode node;
        try {
            node = objectMapper.readTree(payloadJson);
        } catch (Exception e) {
            log.error("❌ Payload JSON parse failed: {}", e.getMessage());
            c.status = LicenseStatus.INVALID;
            return c;
        }

        // ── Step 5: 🚨 DB vs Payload mismatch detection ──
        if (node.path("maxUsers").asInt() != lic.getMaxUsers()) {
            log.error("❌ TAMPERING: max_users DB={} payload={}",
                    lic.getMaxUsers(), node.path("maxUsers").asInt());
            c.status = LicenseStatus.INVALID;
            return c;
        }
        if (node.path("maxConcurrent").asInt() != lic.getMaxConcurrentUsers()) {
            log.error("❌ TAMPERING: max_concurrent DB={} payload={}",
                    lic.getMaxConcurrentUsers(), node.path("maxConcurrent").asInt());
            c.status = LicenseStatus.INVALID;
            return c;
        }
        LocalDateTime payloadExpiry;
        try {
            payloadExpiry = LocalDateTime.parse(node.path("expiresAt").asText(), ISO);
        } catch (Exception e) {
            log.error("❌ Payload expiresAt parse failed: {}", e.getMessage());
            c.status = LicenseStatus.INVALID;
            return c;
        }
        // DB time aur payload time ko seconds tak truncate karke compare karo
        if (payloadExpiry == null || lic.getExpiresAt() == null ||
                Math.abs(payloadExpiry.toEpochSecond(java.time.ZoneOffset.UTC) -
                        lic.getExpiresAt().toEpochSecond(java.time.ZoneOffset.UTC)) > 5) {
            // Agar 5 second se zyada ka difference hai, tabhi tampering maano
            log.error("❌ TAMPERING: expires_at DB={} payload={}", lic.getExpiresAt(), payloadExpiry);
            c.status = LicenseStatus.INVALID;
            return c;
        }
        String payloadHw = node.path("hardwareId").asText(null);
        if (payloadHw != null && !payloadHw.equals(lic.getHardwareId())) {
            log.error("❌ TAMPERING: hardware_id DB={} payload={}",
                    lic.getHardwareId(), payloadHw);
            c.status = LicenseStatus.INVALID;
            return c;
        }
        String payloadKey = node.path("licenseKey").asText(null);
        if (payloadKey != null && !payloadKey.equals(lic.getLicenseKey())) {
            log.error("❌ TAMPERING: license_key DB={} payload={}",
                    lic.getLicenseKey(), payloadKey);
            c.status = LicenseStatus.INVALID;
            return c;
        }

        // ── Step 6: Trust payload, not DB ──
        c.licenseKey = payloadKey;
        c.customerName = node.path("customerName").asText(null);
        c.maxUsers = node.path("maxUsers").asInt();
        c.maxConcurrent = node.path("maxConcurrent").asInt();
        c.expiresAt = payloadExpiry;
        c.isTrial = node.path("isTrial").asBoolean(false);
        c.gracePeriodDays = node.path("gracePeriodDays").asInt(0);

        log.info("✅ License verified from encrypted payload | key={} | expires={}",
                c.licenseKey, c.expiresAt);

        // ── Step 7: Expiry evaluation ──
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(c.expiresAt)) {
            c.status = LicenseStatus.ACTIVE;
        } else if (c.gracePeriodDays > 0 &&
                now.isBefore(c.expiresAt.plusDays(c.gracePeriodDays))) {
            c.status = LicenseStatus.GRACE;
        } else {
            c.status = LicenseStatus.EXPIRED;
        }

        // DB revocation override
        if ("REVOKED".equalsIgnoreCase(lic.getStatus())) {
            c.status = LicenseStatus.REVOKED;
        }

        return c;
    }

    private void writeDiskBackup(String rawLicense) {
        try {
            Path p = Paths.get(props.getDiskPath());
            Files.createDirectories(p.getParent());
            Files.writeString(p, rawLicense,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            log.info("License backup written to {}", p);
        } catch (Exception e) {
            log.warn("Could not write disk backup: {}", e.getMessage());
        }
    }

    public static class CachedLicense {
        public String licenseKey;
        public String customerName;
        public int maxUsers;
        public int maxConcurrent;
        public LocalDateTime expiresAt;
        public boolean isTrial;
        public int gracePeriodDays;
        public LicenseStatus status = LicenseStatus.NOT_ACTIVATED;

        public static CachedLicense notActivated() {
            CachedLicense c = new CachedLicense();
            c.status = LicenseStatus.NOT_ACTIVATED;
            return c;
        }

        public long daysUntilExpiry() {
            if (expiresAt == null) return 0;
            return java.time.Duration.between(LocalDateTime.now(), expiresAt).toDays();
        }
    }
}