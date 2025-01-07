package com.dmsBackend.controller;

import com.dmsBackend.service.Impl.ScannerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@RestController
@RequestMapping("/api/scan")
public class ScanController {

    @Autowired
    private ScannerService scannerService;

    @PostMapping("/start")
    public ResponseEntity<InputStreamResource> startScan(@RequestParam int totalPages, @RequestParam String scanType) {
        try {
            if (totalPages <= 0) {
                throw new IllegalArgumentException("Total pages must be greater than zero.");
            }

            String pdfFilePath;
            if ("oneByOne".equalsIgnoreCase(scanType)) {
                pdfFilePath = scannerService.scanDocumentOneByOne(totalPages);
            } else if ("multiple".equalsIgnoreCase(scanType)) {
                pdfFilePath = scannerService.scanDocumentMultiple(totalPages);
            } else {
                throw new IllegalArgumentException("Invalid scanType. Use 'oneByOne' or 'multiple'.");
            }

            Path path = Paths.get(pdfFilePath);
            ByteArrayInputStream bis = new ByteArrayInputStream(Files.readAllBytes(path));

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + path.getFileName().toString());

            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(new InputStreamResource(bis));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(null);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(null);
        }
    }

}
