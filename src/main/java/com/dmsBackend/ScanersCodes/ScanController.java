//package com.dmsBackend.ScanersCodes;
//
//import com.dmsBackend.exception.ScannerException;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.MediaType;
//import org.springframework.http.ResponseEntity;
//import org.springframework.web.bind.annotation.PostMapping;
//import org.springframework.web.bind.annotation.RequestMapping;
//import org.springframework.web.bind.annotation.RestController;
//
//import java.io.File;
//import java.nio.file.Files;
//
//@RestController
//@RequestMapping("/api/scanner")
//public class ScanController {
//
//    @Autowired
//    private ScannerService scannerService;
//
//    @PostMapping(produces = MediaType.IMAGE_JPEG_VALUE)
//    public ResponseEntity<byte[]> scanDocument() throws ScannerException {
//        try {
//            File scanFile = scannerService.scanDocument();
//            return ResponseEntity.ok()
//                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=scan.jpg")
//                    .body(Files.readAllBytes(scanFile.toPath()));
//        } catch (Exception e) {
//            throw new ScannerException("Failed to process scan", e);
//        }
//    }
//}