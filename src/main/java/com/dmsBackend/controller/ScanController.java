package com.dmsBackend.controller;//package com.dmsBackend.controller;
//
//import com.dmsBackend.ScanersCodes.JacobTwainService;
//import com.dmsBackend.exception.ScannerException;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.HttpStatus;
//import org.springframework.http.MediaType;
//import org.springframework.http.ResponseEntity;
//import org.springframework.web.bind.annotation.ExceptionHandler;
//import org.springframework.web.bind.annotation.PostMapping;
//import org.springframework.web.bind.annotation.RequestMapping;
//import org.springframework.web.bind.annotation.RestController;
//
//import java.io.File;
//import java.nio.file.Files;
//import java.util.HashMap;
//import java.util.Map;
//
//@RestController
//@RequestMapping("/api/scanner")
//public class ScanController {
//
//    private final JacobTwainService scannerService;
//
//    public ScanController(JacobTwainService scannerService) {
//        this.scannerService = scannerService;
//    }
//
//    @PostMapping(produces = MediaType.IMAGE_JPEG_VALUE)
//    public ResponseEntity<byte[]> scanDocument() throws ScannerException {
//        try {
//            File scanFile = scannerService.scanDocument();
//            return ResponseEntity.ok()
//                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=scan.jpg")
//                    .body(Files.readAllBytes(scanFile.toPath()));
//        } catch (ScannerException e) {
//            throw e;
//        } catch (Exception e) {
//            throw new ScannerException("Unexpected error during scanning", e);
//        }
//    }
//
//    @ExceptionHandler(ScannerException.class)
//    public ResponseEntity<Map<String, String>> handleScannerException(ScannerException ex) {
//        Map<String, String> errorResponse = new HashMap<>();
//        errorResponse.put("error", "Scan failed");
//        errorResponse.put("message", ex.getMessage());
//        errorResponse.put("details", ex.getCause() != null ? ex.getCause().getMessage() : "");
//
//        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                .contentType(MediaType.APPLICATION_JSON)
//                .body(errorResponse);
//    }
//}


import com.dmsBackend.exception.ScannerException;
import com.dmsBackend.service.Impl.TwainScannerService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

@RestController
@RequestMapping("/api/scan")
public class ScanController {

    private final TwainScannerService scannerService;

    public ScanController(TwainScannerService scannerService) {
        this.scannerService = scannerService;
    }

    @PostMapping(produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> scanDocument() throws ScannerException, IOException {
        File scanFile = scannerService.scanDocument();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=scan.jpg")
                .body(Files.readAllBytes(scanFile.toPath()));
    }
}



