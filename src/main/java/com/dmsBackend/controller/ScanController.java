package com.dmsBackend.controller;

import com.dmsBackend.service.ScannerService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.nio.file.Files;

@RestController
@RequestMapping("/api/scan")
public class ScanController {

    private final ScannerService scannerService;

    public ScanController(ScannerService scannerService) {
        this.scannerService = scannerService;
    }

    /**
     * Example:
     * POST http://localhost:8080/api/scan/pdf?totalPages=5&scanType=multiple&fileName=myDoc
     * scanType: oneByOne | multiple
     */
    @PostMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> scanToPdf(
            @RequestParam int totalPages,
            @RequestParam(defaultValue = "oneByOne") String scanType,
            @RequestParam(defaultValue = "scanned_output") String fileName
    ) throws Exception {

        File pdfFile = scannerService.scanToPdf(totalPages, scanType, fileName);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + pdfFile.getName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(Files.readAllBytes(pdfFile.toPath()));
    }
}
