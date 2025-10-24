package com.dmsBackend.controller;

import com.dmsBackend.service.ExportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/export")
@RequiredArgsConstructor
//@CrossOrigin(origins = "*")
public class ExportController {

    private final ExportService exportService;

    @GetMapping("/database")
    public ResponseEntity<byte[]> exportDatabase() {
        String exportId = UUID.randomUUID().toString();
        log.info("Starting database export [ID: {}]", exportId);

        try {
            File exportFile = exportService.exportDatabaseToCSV();

            byte[] fileContent = Files.readAllBytes(exportFile.toPath());

            log.info("Database export completed [ID: {}]: {} bytes",
                    exportId, fileContent.length);

            // Cleanup file after sending
            boolean deleted = exportFile.delete();
            if (!deleted) {
                log.warn("Could not delete temporary export file: {}", exportFile.getAbsolutePath());
            }

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + exportFile.getName() + "\"")
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_OCTET_STREAM_VALUE)
                    .header("X-Export-ID", exportId)
                    .header("X-Export-Time", LocalDateTime.now().toString())
                    .body(fileContent);

        } catch (Exception e) {
            log.error("Database export failed [ID: {}]: {}", exportId, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .header("X-Export-Error", e.getMessage())
                    .build();
        }
    }

    @GetMapping("/files")
    public ResponseEntity<byte[]> exportFiles() {
        String exportId = UUID.randomUUID().toString();
        log.info("Starting files export [ID: {}]", exportId);

        try {
            File exportFile = exportService.exportFilesToZip();

            byte[] fileContent = Files.readAllBytes(exportFile.toPath());

            log.info("Files export completed [ID: {}]: {} bytes",
                    exportId, fileContent.length);

            // Cleanup file after sending
            boolean deleted = exportFile.delete();
            if (!deleted) {
                log.warn("Could not delete temporary export file: {}", exportFile.getAbsolutePath());
            }

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + exportFile.getName() + "\"")
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_OCTET_STREAM_VALUE)
                    .header("X-Export-ID", exportId)
                    .header("X-Export-Time", LocalDateTime.now().toString())
                    .body(fileContent);

        } catch (Exception e) {
            log.error("Files export failed [ID: {}]: {}", exportId, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .header("X-Export-Error", e.getMessage())
                    .build();
        }
    }

    @GetMapping("/complete")
    public ResponseEntity<byte[]> exportComplete() {
        String exportId = UUID.randomUUID().toString();
        log.info("Starting complete system export [ID: {}]", exportId);

        try {
            File exportFile = exportService.exportCompleteSystem();

            byte[] fileContent = Files.readAllBytes(exportFile.toPath());

            log.info("Complete system export completed [ID: {}]: {} bytes",
                    exportId, fileContent.length);

            // Cleanup file after sending
            boolean deleted = exportFile.delete();
            if (!deleted) {
                log.warn("Could not delete temporary export file: {}", exportFile.getAbsolutePath());
            }

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + exportFile.getName() + "\"")
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_OCTET_STREAM_VALUE)
                    .header("X-Export-ID", exportId)
                    .header("X-Export-Time", LocalDateTime.now().toString())
                    .body(fileContent);

        } catch (Exception e) {
            log.error("Complete system export failed [ID: {}]: {}", exportId, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .header("X-Export-Error", e.getMessage())
                    .build();
        }
    }

    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("DMS Export Service is running - " + LocalDateTime.now());
    }
}