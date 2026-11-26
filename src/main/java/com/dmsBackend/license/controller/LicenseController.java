package com.dmsBackend.license.controller;

import com.dmsBackend.license.entity.LicenseStatus;
import com.dmsBackend.license.service.LicenseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/license")
public class LicenseController {

    private static final Logger log = LoggerFactory.getLogger(LicenseController.class);

    private final LicenseService licenseService;

    public LicenseController(LicenseService licenseService) {
        this.licenseService = licenseService;
    }

    /** Frontend calls this BEFORE login to know if activation is needed. */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        LicenseService.CachedLicense c = licenseService.getCached();
        Map<String, Object> body = new HashMap<>();
        body.put("status", c.status.name());
        body.put("licenseKey", c.licenseKey);
        body.put("customerName", c.customerName);
        body.put("maxUsers", c.maxUsers);
        body.put("maxConcurrent", c.maxConcurrent);
        body.put("expiresAt", c.expiresAt);
        body.put("daysUntilExpiry", c.daysUntilExpiry());
        body.put("isTrial", c.isTrial);
        body.put("readOnly", licenseService.isReadOnly());
        body.put("currentUsers", licenseService.getUserCount());
        body.put("activeSessions", licenseService.getActiveSessionCount());
        return ResponseEntity.ok(body);
    }

    /** Public — frontend displays this during activation wizard. */
    @GetMapping("/hardware-id")
    public ResponseEntity<Map<String, String>> hardwareId() {
        String id = licenseService.getHardwareId();
        return ResponseEntity.ok(Map.of(
                "hardwareId", id,
                "note", "Share this with your vendor to obtain a license key."
        ));
    }

    /** Public — submit the key on activation page. */
    @PostMapping("/activate")
    public ResponseEntity<Map<String, Object>> activate(@RequestBody Map<String, String> req) {
        String key = req.get("licenseKey");
        if (key == null || key.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "License key is required"));
        }
        try {
            var lic = licenseService.activate(key);
            log.info("Activation success: {}", lic.getLicenseKey());
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "licenseKey", lic.getLicenseKey(),
                    "customerName", lic.getCustomerName() == null ? "" : lic.getCustomerName(),
                    "maxUsers", lic.getMaxUsers(),
                    "maxConcurrent", lic.getMaxConcurrentUsers(),
                    "expiresAt", lic.getExpiresAt().toString()
            ));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Activation failed: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Invalid license: " + e.getMessage()));
        }
    }
}