//package com.dmsBackend.service.Impl;
//
//import com.dmsBackend.service.StorageService;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.core.io.Resource;
//import org.springframework.core.io.UrlResource;
//import org.springframework.stereotype.Service;
//import org.springframework.web.multipart.MultipartFile;
//import java.io.IOException;
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.nio.file.Paths;
//import java.util.UUID;
//
//@Service
//public class StorageServiceImpl implements StorageService {
//
//    @Value("${upload.dir}")
//    private String uploadDir;
//
//    @Override
//    public String store(MultipartFile file) throws IOException {
//        Path uploadPath = Paths.get(uploadDir);
//        if (!Files.exists(uploadPath)) {
//            Files.createDirectories(uploadPath);
//        }
//
//        String filename = UUID.randomUUID() + "_" + file.getOriginalFilename();
//        Files.copy(file.getInputStream(), uploadPath.resolve(filename));
//        return filename;
//    }
//
//    @Override
//    public Resource load(String filename) throws IOException {
//        Path file = Paths.get(uploadDir).resolve(filename);
//        return new UrlResource(file.toUri());
//    }
//}