package com.dmsBackend.controller;

import com.dmsBackend.response.ScanRequest;
import com.dmsBackend.response.ScanResponse;
import com.dmsBackend.service.Impl.ScannerService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scanner")
class ScanController {

    private final ScannerService scannerService;

    ScanController(ScannerService scannerService) {
        this.scannerService = scannerService;
    }

//    public void ScannerController(ScannerService scannerService) {
//        this.scannerService = scannerService;
//    }

    @PostMapping("/scan")
    public ResponseEntity<?> scanDocument(@RequestBody ScanRequest request) {
        try {
            // Validate request
            if (request.getTotalPages() <= 0 || request.getTotalPages() > 50) {
                return ResponseEntity.badRequest()
                        .body(new ScanResponse(false, "Invalid page count. Must be between 1-50", null));
            }

            if (!("multiple".equals(request.getScanType()) || "oneByOne".equals(request.getScanType()))) {
                return ResponseEntity.badRequest()
                        .body(new ScanResponse(false, "Invalid scan type. Use 'multiple' or 'oneByOne'", null));
            }

            // Check if scanner is available
            if (!scannerService.isScannerAvailable()) {
                return ResponseEntity.badRequest()
                        .body(new ScanResponse(false, "No scanner device found", null));
            }

            // Perform scanning
            byte[] pdfBytes = scannerService.scanToPdf(request.getTotalPages(), request.getScanType());

            if (pdfBytes == null || pdfBytes.length == 0) {
                return ResponseEntity.internalServerError()
                        .body(new ScanResponse(false, "Failed to generate PDF", null));
            }

            // Return PDF as response
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "scanned_document.pdf");
            headers.setContentLength(pdfBytes.length);

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(pdfBytes);

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(new ScanResponse(false, "Scanning failed: " + e.getMessage(), null));
        }
    }

    @GetMapping("/status")
    public ResponseEntity<ScanResponse> getScannerStatus() {
        boolean available = scannerService.isScannerAvailable();
        String message = available ? "Scanner ready" : "No scanner found";
        return ResponseEntity.ok(new ScanResponse(available, message, null));
    }
}