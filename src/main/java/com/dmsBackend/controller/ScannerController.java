package com.dmsBackend.controller;

import com.dmsBackend.service.ScannerService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.nio.file.Files;

@RestController
public class ScannerController {

    private final ScannerService scannerService;

    public ScannerController(ScannerService scannerService) {
        this.scannerService = scannerService;
    }

    @PostMapping(value = "/scan", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> scanDocument() throws Exception {
        File scanFile = scannerService.scanDocument();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + scanFile.getName())
                .body(Files.readAllBytes(scanFile.toPath()));
    }

}
