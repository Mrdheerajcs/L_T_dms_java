package com.dmsBackend.controller;

import com.dmsBackend.service.Impl.ScannerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/scan")
//@CrossOrigin(origins = "*") // Configure according to your security requirements
public class ScanController {

    @Autowired
    private ScannerService scannerService;

    @PostMapping("/start")
    public ResponseEntity<?> startScan(@RequestParam int totalPages, @RequestParam String scanType) {
        try {
            if (totalPages <= 0) {
                Map<String, String> error = new HashMap<>();
                error.put("message", "Total pages must be greater than zero.");
                return ResponseEntity.badRequest().body(error);
            }

            byte[] pdfBytes = "oneByOne".equalsIgnoreCase(scanType)
                    ? scannerService.scanDocumentOneByOne(totalPages)
                    : scannerService.scanDocumentMultiple(totalPages);

            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            String filename = "scanned_document_" + timestamp + ".pdf";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDisposition(org.springframework.http.ContentDisposition.builder("attachment")
                    .filename(filename)
                    .build());
            headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(pdfBytes);

        } catch (IllegalArgumentException e) {
            Map<String, String> error = new HashMap<>();
            error.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(error);
        } catch (Exception e) {
            Map<String, String> error = new HashMap<>();
            error.put("message", "Error during scanning process: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }
}