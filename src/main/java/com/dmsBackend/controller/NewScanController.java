//package com.dmsBackend.controller;
//
//import com.dmsBackend.service.StorageService;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.core.io.Resource;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.MediaType;
//import org.springframework.http.ResponseEntity;
//import org.springframework.web.bind.annotation.*;
//import org.springframework.web.multipart.MultipartFile;
//import java.io.IOException;
//
//@RestController
//@RequestMapping("/api/scan")
//public class NewScanController {
//
//    @Autowired
//    private StorageService storageService;
//
//    @PostMapping("/upload")
//    public ResponseEntity<String> handleFileUpload(@RequestParam("file") MultipartFile file) {
//        try {
//            String filename = storageService.store(file);
//            return ResponseEntity.ok(filename);
//        } catch (IOException e) {
//            return ResponseEntity.internalServerError().body("Upload failed");
//        }
//    }
//
//    @GetMapping("/download/{filename:.+}")
//    public ResponseEntity<Resource> downloadFile(@PathVariable String filename) {
//        try {
//            Resource file = storageService.load(filename);
//            return ResponseEntity.ok()
//                    .header(HttpHeaders.CONTENT_DISPOSITION,
//                            "attachment; filename=\"" + file.getFilename() + "\"")
//                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
//                    .body(file);
//        } catch (IOException e) {
//            return ResponseEntity.notFound().build();
//        }
//    }
//}