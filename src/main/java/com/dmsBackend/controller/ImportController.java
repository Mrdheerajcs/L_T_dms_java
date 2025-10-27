package com.dmsBackend.controller;



import com.dmsBackend.response.ImportResponse;
import com.dmsBackend.service.ImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/import")
@RequiredArgsConstructor

public class ImportController {

    private final ImportService importService;

    @PostMapping("/validate")
    public ResponseEntity<ImportResponse> validateImportFile(@RequestParam("file") MultipartFile file) {
        log.info("Validating import file: {}", file.getOriginalFilename());

        try {
            ImportResponse response = importService.validateImportFile(file);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("File validation failed: {}", e.getMessage());
            ImportResponse errorResponse = new ImportResponse();
            errorResponse.setSuccess(false);
            errorResponse.setMessage("Validation error: " + e.getMessage());
            return ResponseEntity.badRequest().body(errorResponse);
        }
    }

    @PostMapping("/restore")
    public ResponseEntity<ImportResponse> importDMSExport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "importDatabase", defaultValue = "true") boolean importDatabase,
            @RequestParam(value = "importFiles", defaultValue = "true") boolean importFiles,
            @RequestParam(value = "overwriteExisting", defaultValue = "false") boolean overwriteExisting) {

        String importId = UUID.randomUUID().toString();
        log.info("Starting DMS import [ID: {}] - Database: {}, Files: {}, Overwrite: {}",
                importId, importDatabase, importFiles, overwriteExisting);

        try {
            // Validate file first
            ImportResponse validation = importService.validateImportFile(file);
            if (!validation.isSuccess()) {
                return ResponseEntity.badRequest().body(validation);
            }

            // Perform import
            ImportResponse response = importService.importDMSExport(file, importDatabase, importFiles, overwriteExisting);

            if (response.isSuccess()) {
                log.info("DMS import completed successfully [ID: {}]", importId);
                return ResponseEntity.ok(response);
            } else {
                log.error("DMS import failed [ID: {}]: {}", importId, response.getMessage());
                return ResponseEntity.badRequest().body(response);
            }

        } catch (Exception e) {
            log.error("DMS import failed [ID: {}]: {}", importId, e.getMessage(), e);
            ImportResponse errorResponse = new ImportResponse();
            errorResponse.setImportId(importId);
            errorResponse.setSuccess(false);
            errorResponse.setMessage("Import failed: " + e.getMessage());
            errorResponse.setError(e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }

    @PostMapping("/database-only")
    public ResponseEntity<ImportResponse> importDatabaseOnly(@RequestParam("file") MultipartFile file) {
        return importDMSExport(file, true, false, false);
    }

    @PostMapping("/files-only")
    public ResponseEntity<ImportResponse> importFilesOnly(@RequestParam("file") MultipartFile file) {
        return importDMSExport(file, false, true, false);
    }

    @GetMapping("/status/{importId}")
    public ResponseEntity<ImportResponse> getImportStatus(@PathVariable String importId) {
        // In a real implementation, you might store import status and retrieve it here
        // For now, return a simple response
        ImportResponse response = new ImportResponse();
        response.setImportId(importId);
        response.setSuccess(true);
        response.setMessage("Import status check - implementation pending");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("DMS Import Service is running");
    }
}
