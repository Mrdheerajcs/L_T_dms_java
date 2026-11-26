package com.dmsBackend.license.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Stores the activated license.
 * The actual license payload is AES-encrypted in `encryptedPayload`.
 * Even if someone tampers with the DB row, decryption fails → read-only mode.
 */
@Entity
@Getter
@Setter
@Table(name = "license")
public class License {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique license key issued by your server.
     * e.g. DMS-2025-CUST42-KEY-001
     */
    @Column(name = "license_key", nullable = false, unique = true, length = 100)
    private String licenseKey;

    /**
     * Customer identifier (for your reference).
     */
    @Column(name = "customer_id", length = 50)
    private String customerId;

    /**
     * Customer display name.
     */
    @Column(name = "customer_name", length = 200)
    private String customerName;

    /**
     * Max total user accounts allowed (e.g. 50).
     */
    @Column(name = "max_users", nullable = false)
    private Integer maxUsers;

    /**
     * Max simultaneous logged-in users (e.g. 10).
     */
    @Column(name = "max_concurrent_users", nullable = false)
    private Integer maxConcurrentUsers;

    /**
     * When this license was activated on this server.
     */
    @Column(name = "activated_at", nullable = false)
    private LocalDateTime activatedAt;

    /**
     * When this license expires.
     */
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    /**
     * True = trial license (read-only after expiry, no grace period).
     */
    @Column(name = "is_trial", nullable = false)
    private Boolean isTrial = false;

    /**
     * Grace period in days after expiry (0 for trial).
     */
    @Column(name = "grace_period_days", nullable = false)
    private Integer gracePeriodDays = 0;

    /**
     * Hardware fingerprint this license is bound to.
     * Format: SHA256 hex (64 chars).
     */
    @Column(name = "hardware_id", nullable = false, length = 64)
    private String hardwareId;

    /**
     * AES-256 encrypted license payload.
     * Contains: key + customer + limits + expiry + signature.
     * If someone edits maxUsers in DB directly, this won't match → invalid.
     */
    @Lob
    @Column(name = "encrypted_payload", nullable = false, columnDefinition = "LONGTEXT")
    private String encryptedPayload;

    /**
     * SHA256 of the encryptedPayload for tamper detection.
     */
    @Column(name = "payload_checksum", nullable = false, length = 64)
    private String payloadChecksum;

    /**
     * Status: ACTIVE, EXPIRED, REVOKED, GRACE.
     */
    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    /**
     * Last time heartbeat succeeded with license server.
     */
    @Column(name = "last_heartbeat_at")
    private LocalDateTime lastHeartbeatAt;

    /**
     * Record audit fields.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Convenience
    public boolean isExpired() {
        return LocalDateTime.now().isAfter(this.expiresAt);
    }

    public boolean isInGracePeriod() {
        if (!isExpired()) return false;
        LocalDateTime graceEnd = this.expiresAt.plusDays(this.gracePeriodDays);
        return LocalDateTime.now().isBefore(graceEnd);
    }
}