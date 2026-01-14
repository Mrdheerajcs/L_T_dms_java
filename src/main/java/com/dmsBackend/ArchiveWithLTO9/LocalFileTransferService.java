//package com.dmsBackend.ArchiveWithLTO9;
//
//import com.dmsBackend.entity.DocumentDetails;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.stereotype.Service;
//
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.nio.file.Paths;
//import java.nio.file.StandardCopyOption;
//import java.time.LocalDateTime;
//
//@Service
//@Slf4j
//public class LocalFileTransferService {
//
//    @Value("${document.storage.path}")
//    private String acStoragePath;
//
//    @Value("${document.storage.base.path}")
//    private String baseStoragePath;
//
//    private static final String LTO_ROOT = "DMS_Document_Server_Lto";
//
//    public void archive(DocumentDetails detail) {
//
//        try {
//            String dbPath = detail.getPath();
//
//            Path source = Paths.get(dbPath);
//            if (!source.isAbsolute()) {
//                source = Paths.get(acStoragePath).resolve(dbPath).normalize();
//            }
//
//            if (!Files.exists(source)) {
//                throw new RuntimeException("Source file not found: " + source);
//            }
//
//            Path basePath = Paths.get(baseStoragePath).normalize();
//            Path relativePath = basePath.relativize(source);
//
//            Path target = basePath
//                    .resolve(LTO_ROOT)
//                    .resolve(relativePath)
//                    .normalize();
//
//            Files.createDirectories(target.getParent());
//
//            // ✅ COPY ONLY (NO DELETE)
//            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
//
//            // ✅ DB FLAGS
//            detail.setArchivedPath(target.toString());
//            detail.setLtoArchived(true);
//            detail.setLtoArchivedOn(LocalDateTime.now());
//            detail.setLtoStatus("ARCHIVED");
//            detail.setLtoFailureReason(null);
//
//            log.info("✅ Archived COPY → {}", target);
//
//        } catch (Exception ex) {
//            log.error("❌ Archive failed for Detail ID={}", detail.getId(), ex);
//            detail.setLtoStatus("FAILED");
//            detail.setLtoFailureReason(ex.getMessage());
//            throw new RuntimeException(ex.getMessage());
//        }
//    }
//}
