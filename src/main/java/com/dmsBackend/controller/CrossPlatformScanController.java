package com.dmsBackend.controller;

import com.dmsBackend.service.Impl.CrossPlatformScannerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/scan")
@CrossOrigin(origins = "http://52.66.126.151/") // Configure according to your security requirements
public class CrossPlatformScanController {

    @Autowired
    private CrossPlatformScannerService scannerService;

    @PostMapping("/start")
    public ResponseEntity<?> startScan(
            @RequestParam int totalPages,
            @RequestParam(defaultValue = "sane") String scanMethod,
            @RequestParam(required = false) String device,
            @RequestParam(defaultValue = "300") int resolution,
            @RequestParam(defaultValue = "Color") String mode,
            @RequestParam(defaultValue = "jpeg") String format,
            @RequestParam(required = false) String scannerUrl) {

        try {
            if (totalPages <= 0) {
                return ResponseEntity.badRequest()
                        .body(Collections.singletonMap("message", "Total pages must be greater than zero."));
            }

            // Build scan options
            Map<String, Object> scanOptions = new HashMap<>();
            scanOptions.put("resolution", resolution);
            scanOptions.put("mode", mode);
            scanOptions.put("format", format);
            if (device != null && !device.trim().isEmpty()) {
                scanOptions.put("device", device.trim());
            }

            byte[] pdfBytes;

            // Choose scanning method
            switch (scanMethod.toLowerCase()) {
                case "sane":
                    pdfBytes = scannerService.scanDocumentWithSane(totalPages, scanOptions);
                    break;
                case "network":
                    if (scannerUrl == null || scannerUrl.trim().isEmpty()) {
                        return ResponseEntity.badRequest()
                                .body(Collections.singletonMap("message", "Scanner URL is required for network scanning."));
                    }
                    pdfBytes = scannerService.scanDocumentWithNetworkScanner(totalPages, scannerUrl, scanOptions);
                    break;
                case "external":
                    pdfBytes = scannerService.scanDocumentWithExternalService(totalPages, scanOptions);
                    break;
                default:
                    return ResponseEntity.badRequest()
                            .body(Collections.singletonMap("message", "Invalid scan method. Use: sane, network, or external"));
            }

            // Generate filename with timestamp
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            String filename = "scanned_document_" + timestamp + ".pdf";

            // Set response headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDisposition(
                    org.springframework.http.ContentDisposition.builder("attachment")
                            .filename(filename)
                            .build()
            );
            headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(pdfBytes);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Collections.singletonMap("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Collections.singletonMap("message", "Error during scanning process: " + e.getMessage()));
        }
    }

    @GetMapping("/devices")
    public ResponseEntity<?> getAvailableDevices() {
        try {
            List<Map<String, String>> devices = scannerService.getAvailableScanners();

            Map<String, Object> response = new HashMap<>();
            response.put("devices", devices);
            response.put("count", devices.size());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Collections.singletonMap("message", "Failed to detect scanners: " + e.getMessage()));
        }
    }

    @GetMapping("/test")
    public ResponseEntity<?> testScannerConnection(@RequestParam(required = false) String device) {
        try {
            Map<String, Object> scanOptions = new HashMap<>();
            scanOptions.put("resolution", 150); // Low resolution for testing
            scanOptions.put("mode", "Color");
            scanOptions.put("format", "jpeg");

            if (device != null && !device.trim().isEmpty()) {
                scanOptions.put("device", device.trim());
            }

            // Try to scan a single page for testing
            byte[] testScan = scannerService.scanDocumentWithSane(1, scanOptions);

            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Scanner test successful");
            response.put("scannedBytes", testScan.length);

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Collections.singletonMap("message", "Scanner test failed: " + e.getMessage()));
        }
    }
}