package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.ArchiveReference;
import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.repository.ArchiveReferenceRepository;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.service.ArchiveReferenceService;
import com.dmsBackend.service.RetentionPolicyService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@Service
@Slf4j
public class ArchiveReferenceServiceImpl implements ArchiveReferenceService {

    private final ArchiveReferenceRepository archiveReferenceRepository;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final RetentionPolicyService retentionPolicyService;

    @Value("${document.storage.path}")
    private String baseStoragePath;

    @Value("${document.archive.path}")
    private String primaryArchiveStoragePath;

    @Value("${document.archive.secondary.path:${document.archive.path}/../DocServerFile}")
    private String secondaryArchiveStoragePath;

    @Value("${document.archive.debug:false}")
    private boolean debugMode;

    @Value("${document.archive.delete.original:true}")
    private boolean deleteOriginalAfterArchive;

    @Value("${document.archive.cleanup.empty.dirs:true}")
    private boolean cleanupEmptyDirectories;

    public ArchiveReferenceServiceImpl(
            ArchiveReferenceRepository archiveReferenceRepository,
            DocumentDetailsRepository documentDetailsRepository,
            RetentionPolicyService retentionPolicyService) {
        this.archiveReferenceRepository = archiveReferenceRepository;
        this.documentDetailsRepository = documentDetailsRepository;
        this.retentionPolicyService = retentionPolicyService;
    }


    @Transactional
    public ArchiveReference archiveDocument(Integer documentDetailId) {
        DocumentDetails documentDetail = documentDetailsRepository.findById(documentDetailId)
                .orElseThrow(() -> new RuntimeException("Document detail not found with ID: " + documentDetailId));

        // Check if already archived
        ArchiveReference existingReference = archiveReferenceRepository.findByDocumentDetailId(documentDetailId);
        if (existingReference != null && existingReference.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
            log.info("Document already archived: {}", documentDetailId);
            return existingReference;
        }

        ArchiveReference reference;
        if (existingReference != null) {
            reference = existingReference;
        } else {
            reference = new ArchiveReference();
            reference.setDocumentDetail(documentDetail);
            reference.setBranch(documentDetail.getDocumentHeader().getEmployee().getBranch());
            reference.setDepartment(documentDetail.getDocumentHeader().getEmployee().getDepartment());
        }

        // Set initial status
        reference.setStatus(ArchiveReference.ArchiveStatus.SCHEDULING);
        reference = archiveReferenceRepository.save(reference); // Save immediately with SCHEDULING status

        try {
            String originalPath = documentDetail.getPath().trim();
            Path sourcePath = resolveSourcePath(originalPath);

            if (!Files.exists(sourcePath)) {
                throw new RuntimeException("Source file not found: " + sourcePath);
            }

            // Create archive path structure in PRIMARY storage
            String relativePath = buildArchivePathStructure(documentDetail);
            Path primaryArchiveDir = Paths.get(primaryArchiveStoragePath).resolve(relativePath);
            Files.createDirectories(primaryArchiveDir);

            // Create ZIP file in primary archive
            String zipFileName = getFileNameWithoutExtension(documentDetail.getDocName()) + "_archived.zip";
            Path zipPath = primaryArchiveDir.resolve(zipFileName);

            // Update reference with archive details
            reference.setOriginalPath(originalPath);
            reference.setArchivePath(relativePath + "/" + zipFileName);
            reference.setFileName(zipFileName);
            reference.setArchiveDate(LocalDateTime.now());
            reference.setStorageType("PRIMARY");
            reference.setAccessCount(0);
            reference.setRetentionPolicyApplied(false);

            // Create ZIP archive
            createZipArchive(sourcePath, zipPath, documentDetail.getDocName());

            if (!verifyZipContainsFile(zipPath, documentDetail.getDocName())) {
                throw new RuntimeException("Failed to verify ZIP archive contains the expected file");
            }

            // Set file size after creation
            reference.setFileSize(Files.size(zipPath));

            // Update status to ARCHIVED
            reference.setStatus(ArchiveReference.ArchiveStatus.ARCHIVED);
            ArchiveReference savedReference = archiveReferenceRepository.save(reference);

            // Delete original file if configured
            if (deleteOriginalAfterArchive && !debugMode) {
                deleteOriginalFileAfterArchiving(sourcePath, documentDetail, savedReference);
            }

            log.info("Document archived to PRIMARY storage as ZIP successfully: {}", zipFileName);
            return savedReference;

        } catch (Exception e) {
            log.error("Error archiving document: {}", e.getMessage(), e);
            // Update status to FAILED
            reference.setStatus(ArchiveReference.ArchiveStatus.FAILED);
            archiveReferenceRepository.save(reference);
            throw new RuntimeException("Failed to archive document", e);
        }
    }
    /**
     * Safely delete the original file after successful archiving
     */
    private void deleteOriginalFileAfterArchiving(Path originalFilePath, DocumentDetails documentDetail,
                                                  ArchiveReference archiveReference) {
        try {
            log.info("Attempting to delete original file: {}", originalFilePath);

            // Double-check that the file exists before deletion
            if (!Files.exists(originalFilePath)) {
                log.warn("Original file no longer exists, skipping deletion: {}", originalFilePath);
                return;
            }

            // Verify the archive reference was saved successfully
            if (archiveReference.getId() == null) {
                log.error("Archive reference not saved properly, skipping file deletion for safety");
                return;
            }

            // Delete the original file
            boolean deleted = Files.deleteIfExists(originalFilePath);
            if (deleted) {
                log.info("✅ Successfully deleted original file: {}", originalFilePath);

                // Update document detail path to indicate it's archived
                documentDetail.setPath("ARCHIVED:" + archiveReference.getArchivePath());
                documentDetailsRepository.save(documentDetail);
                log.info("Updated document detail path to indicate archival");

                // Clean up empty directories if enabled
                if (cleanupEmptyDirectories) {
                    cleanupEmptyDirectoriesAfterDeletion(originalFilePath.getParent());
                }
            } else {
                log.warn("Failed to delete original file (file may not exist): {}", originalFilePath);
            }

        } catch (Exception e) {
            log.error("Error deleting original file: {} - Error: {}", originalFilePath, e.getMessage(), e);
            // Don't throw exception here as archiving was successful
            // Just log the error for manual cleanup if needed
        }
    }

    /**
     * Clean up empty directories after file deletion
     */
    private void cleanupEmptyDirectoriesAfterDeletion(Path directory) {
        try {
            if (directory == null || !Files.exists(directory)) {
                return;
            }

            // Don't delete the base storage path itself
            Path baseStoragePathNormalized = Paths.get(baseStoragePath).normalize();
            if (directory.normalize().equals(baseStoragePathNormalized)) {
                log.debug("Reached base storage path, stopping directory cleanup");
                return;
            }

            // Check if directory is empty
            try (var stream = Files.list(directory)) {
                if (stream.findAny().isEmpty()) {
                    Files.delete(directory);
                    log.info("🗑️ Deleted empty directory: {}", directory);

                    // Recursively clean up parent directories
                    cleanupEmptyDirectoriesAfterDeletion(directory.getParent());
                } else {
                    log.debug("Directory not empty, keeping: {}", directory);
                }
            }
        } catch (Exception e) {
            log.warn("Could not clean up directory {}: {}", directory, e.getMessage());
        }
    }

    /**
     * Verify that the ZIP file contains the expected file
     */
    private boolean verifyZipContainsFile(Path zipPath, String expectedFileName) {
        String cleanExpectedName = new File(expectedFileName).getName().toLowerCase();

        try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = new File(entry.getName()).getName().toLowerCase();
                if (entryName.equals(cleanExpectedName)) {
                    log.debug("Verified archive contains: {} (as: {})", expectedFileName, entry.getName());
                    return true;
                }
            }
            log.warn("File '{}' not found in archive", expectedFileName);
            return false;
        } catch (Exception e) {
            log.error("Error verifying archive contents: {}", e.getMessage());
            return false;
        }
    }
    /**
     * Enhanced file matching logic
     */
    private boolean isFileMatch(String zipEntryName, String expectedFileName) {
        if (zipEntryName == null || expectedFileName == null) {
            return false;
        }

        // Normalize paths
        String normalizedEntry = zipEntryName.replace("\\", "/");
        String normalizedExpected = expectedFileName.replace("\\", "/");

        // Extract just the filename from the entry (in case it has path)
        String entryFileName = normalizedEntry.substring(normalizedEntry.lastIndexOf("/") + 1);

        // Try exact match first
        if (entryFileName.equals(normalizedExpected)) {
            return true;
        }

        // Try case-insensitive match
        if (entryFileName.equalsIgnoreCase(normalizedExpected)) {
            return true;
        }

        // Try matching the full path
        if (normalizedEntry.equals(normalizedExpected)) {
            return true;
        }

        return false;
    }

    @Override
    @Transactional
    public void moveToSecondaryArchive(ArchiveReference archiveReference) throws IOException {
        if (!"PRIMARY".equals(archiveReference.getStorageType())) {
            log.warn("Archive reference {} is not in PRIMARY storage, skipping", archiveReference.getId());
            return;
        }

        try {
            // Build the specific file path within the ZIP structure
            String specificFilePath = buildSpecificFilePathInArchive(archiveReference);

            // Extract and move only the specific file
            extractAndMoveSpecificFile(archiveReference, specificFilePath);

            // Update archive reference
            archiveReference.setStorageType("SECONDARY");
            archiveReference.setSecondaryArchivePath(specificFilePath);
            archiveReference.setMovedToSecondaryDate(LocalDateTime.now());
            archiveReference.setRetentionPolicyApplied(true);
            archiveReferenceRepository.save(archiveReference);

            log.info("Successfully moved specific file {} from PRIMARY to SECONDARY storage",
                    archiveReference.getFileName());

        } catch (IOException e) {
            log.error("Error moving document to secondary archive: {}", e.getMessage(), e);
            throw e;
        }
    }

    private String buildSpecificFilePathInArchive(ArchiveReference archiveReference) {
        DocumentDetails documentDetail = archiveReference.getDocumentDetail();

        String branchName = archiveReference.getBranch() != null ?
                archiveReference.getBranch().getName() : "Unknown_Branch";
        String deptName = archiveReference.getDepartment() != null ?
                archiveReference.getDepartment().getName() : "Unknown_Department";
        String yearName = documentDetail.getDocumentHeader().getYearMaster() != null ?
                documentDetail.getDocumentHeader().getYearMaster().getName() : "Unknown_Year";
        String categoryName = documentDetail.getDocumentHeader().getCategoryMaster() != null ?
                documentDetail.getDocumentHeader().getCategoryMaster().getName() : "Unknown_Category";
        String version = documentDetail.getVersion() != null ?
                documentDetail.getVersion() : "Unknown_Version";

        // Create timestamp for the archive
        String timestamp = LocalDateTime.now().toString().replace(":", "-").replace(".", "-");
        String archiveZipName = "archive_" + timestamp + ".zip";

        return String.format("%s/%s/%s/%s/%s/%s/%s",
                archiveZipName,
                sanitizePath(branchName),
                sanitizePath(deptName),
                sanitizePath(yearName),
                sanitizePath(categoryName),
                sanitizePath(version),
                sanitizePath(documentDetail.getDocName()));
    }

    private void extractAndMoveSpecificFile(ArchiveReference archiveReference, String targetPath) throws IOException {
        Path primaryArchivePath = Paths.get(primaryArchiveStoragePath).resolve(archiveReference.getArchivePath());
        Path secondaryArchivePath = Paths.get(secondaryArchiveStoragePath).resolve(targetPath);

        if (!Files.exists(primaryArchivePath)) {
            throw new IOException("Primary archive file not found: " + primaryArchivePath);
        }

        // Ensure secondary directory exists
        Files.createDirectories(secondaryArchivePath.getParent());

        // Extract the specific file from primary ZIP and copy to secondary location
        try (ZipInputStream zipIn = new ZipInputStream(new FileInputStream(primaryArchivePath.toFile()))) {
            ZipEntry entry;
            boolean fileFound = false;

            while ((entry = zipIn.getNextEntry()) != null) {
                // Check if this is the file we want to move using enhanced matching
                if (isFileMatch(entry.getName(), archiveReference.getDocumentDetail().getDocName())) {
                    // Copy the file content to secondary storage
                    try (FileOutputStream fos = new FileOutputStream(secondaryArchivePath.toFile())) {
                        byte[] buffer = new byte[1024];
                        int length;
                        while ((length = zipIn.read(buffer)) > 0) {
                            fos.write(buffer, 0, length);
                        }
                    }
                    fileFound = true;
                    log.info("✅ Successfully extracted file to secondary storage: {}", targetPath);
                    break;
                }
                zipIn.closeEntry();
            }

            if (!fileFound) {
                throw new IOException("File not found in archive: " + archiveReference.getDocumentDetail().getDocName());
            }
        }

        // Remove the specific file from primary archive (update the ZIP)
        if (!debugMode) {
            removeFileFromPrimaryArchive(primaryArchivePath, archiveReference.getDocumentDetail().getDocName());
        } else {
            log.info("DEBUG MODE: Skipping file removal from primary archive");
        }

        log.info("Successfully extracted and moved file {} to secondary storage",
                archiveReference.getDocumentDetail().getDocName());
    }

    private void removeFileFromPrimaryArchive(Path archivePath, String fileToRemove) throws IOException {
        Path tempArchivePath = archivePath.getParent().resolve("temp_" + archivePath.getFileName());

        try (ZipInputStream zipIn = new ZipInputStream(new FileInputStream(archivePath.toFile()));
             ZipOutputStream zipOut = new ZipOutputStream(new FileOutputStream(tempArchivePath.toFile()))) {

            ZipEntry entry;
            byte[] buffer = new byte[1024];

            while ((entry = zipIn.getNextEntry()) != null) {
                // Skip the file we want to remove using enhanced matching
                if (!isFileMatch(entry.getName(), fileToRemove)) {
                    zipOut.putNextEntry(new ZipEntry(entry.getName()));

                    int length;
                    while ((length = zipIn.read(buffer)) > 0) {
                        zipOut.write(buffer, 0, length);
                    }
                    zipOut.closeEntry();
                } else {
                    log.info("🗑️ Removing file from primary archive: {}", entry.getName());
                }
                zipIn.closeEntry();
            }
        }

        // Replace original archive with updated one
        Files.move(tempArchivePath, archivePath, StandardCopyOption.REPLACE_EXISTING);

        // Check if the archive is now empty and remove it if so
        try (ZipInputStream zipIn = new ZipInputStream(new FileInputStream(archivePath.toFile()))) {
            if (zipIn.getNextEntry() == null) {
                // Archive is empty, delete it
                Files.delete(archivePath);
                log.info("🗑️ Deleted empty archive: {}", archivePath);

                // Clean up empty directories
                cleanupEmptyDirectories(archivePath.getParent());
            }
        }
    }

    private void createZipArchive(Path sourcePath, Path zipPath, String originalFileName) throws IOException {
        // Create temp file first for safer operation
        Path tempZip = Files.createTempFile("temp_archive_", ".zip");

        try (ZipOutputStream zipOut = new ZipOutputStream(Files.newOutputStream(tempZip))) {
            // Use only the filename part (no path)
            String entryName = new File(originalFileName).getName();
            ZipEntry entry = new ZipEntry(entryName);
            zipOut.putNextEntry(entry);
            Files.copy(sourcePath, zipOut);
            zipOut.closeEntry();

            // Verify the file was properly added
            if (!verifyZipContainsFile(tempZip, originalFileName)) {
                throw new IOException("Failed to verify file was properly archived");
            }

            // Move temp file to final location
            Files.move(tempZip, zipPath, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tempZip);
        }
    }

    private String getFileNameWithoutExtension(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return "document";
        }
        int lastDotIndex = fileName.lastIndexOf('.');
        return lastDotIndex > 0 ? fileName.substring(0, lastDotIndex) : fileName;
    }

    @Override
    public ResponseEntity<InputStreamResource> retrieveArchivedDocument(String name) {
        try {
            List<ArchiveReference> references = archiveReferenceRepository.findByName(name);
            if (references.isEmpty()) {
                throw new FileNotFoundException("No archived files found with name: " + name);
            }

            File tempDir = Files.createTempDirectory("archive-retrieve").toFile();
            File zipFile = new File(tempDir, name); // already ends with .zip

            try (FileOutputStream fos = new FileOutputStream(zipFile);
                 ZipOutputStream zos = new ZipOutputStream(fos)) {

                for (ArchiveReference ref : references) {
                    // 👇 Build the source file path
                    Path sourcePath = Paths.get(primaryArchiveStoragePath, ref.getArchivePath());
                    if (!Files.exists(sourcePath)) {
                        System.out.println("File not found: " + sourcePath);
                        continue;
                    }

                    DocumentDetails detail = ref.getDocumentDetail();
                    if (detail == null || detail.getDocumentHeader() == null || detail.getDocumentHeader().getEmployee() == null) {
                        System.out.println("Missing document details for reference id: " + ref.getId());
                        continue;
                    }

                    // 👇 Extract structure components
                    String branch = sanitizePath(detail.getDocumentHeader().getEmployee().getBranch() != null ?
                            detail.getDocumentHeader().getEmployee().getBranch().getName() : "NoBranch");

                    String dept = sanitizePath(detail.getDocumentHeader().getEmployee().getDepartment() != null ?
                            detail.getDocumentHeader().getEmployee().getDepartment().getName() : "NoDept");

                    String year = ref.getArchiveDate() != null ?
                            String.valueOf(ref.getArchiveDate().getYear()) : "Year";

                    String category = sanitizePath(detail.getDocumentHeader().getCategoryMaster() != null ?
                            detail.getDocumentHeader().getCategoryMaster().getName() : "Uncategorized");

                    String version = sanitizePath(detail.getVersion() != null ? detail.getVersion() : "v1");

                    String docName = sanitizePath(detail.getDocName() != null ? detail.getDocName() : "UnnamedDoc");

                    // 👇 Build folder structure inside the ZIP
                    String zipEntryPath = String.format("%s/%s/%s/%s/%s/%s",
                            branch, dept, year, category, version, sourcePath.getFileName());

                    System.out.println("Zipping: " + zipEntryPath);

                    try (FileInputStream fis = new FileInputStream(sourcePath.toFile())) {
                        ZipEntry zipEntry = new ZipEntry(zipEntryPath);
                        zos.putNextEntry(zipEntry);

                        byte[] buffer = new byte[1024];
                        int length;
                        while ((length = fis.read(buffer)) >= 0) {
                            zos.write(buffer, 0, length);
                        }
                        zos.closeEntry();
                    }
                }
            }

            InputStreamResource resource = new InputStreamResource(new FileInputStream(zipFile));
            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + name);

            return ResponseEntity.ok()
                    .headers(headers)
                    .contentLength(zipFile.length())
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(resource);

        } catch (IOException e) {
            throw new RuntimeException("Error retrieving archive: " + e.getMessage(), e);
        }
    }


    private ZipEntry findEntryCaseInsensitive(ZipFile zipFile, String filename) {
        String targetName = filename.toLowerCase();
        Enumeration<? extends ZipEntry> entries = zipFile.entries();

        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.getName().toLowerCase().equals(targetName)) {
                return entry;
            }
        }
        return null;
    }


    private void cleanupEmptyDirectories(Path directory) {
        try {
            if (Files.exists(directory) && Files.isDirectory(directory)) {
                // Check if directory is empty
                try (var stream = Files.list(directory)) {
                    if (stream.findAny().isEmpty()) {
                        Files.delete(directory);
                        log.info("🗑️ Deleted empty directory: {}", directory);
                        // Recursively clean up parent directories
                        Path parent = directory.getParent();
                        if (parent != null && !parent.equals(Paths.get(primaryArchiveStoragePath))) {
                            cleanupEmptyDirectories(parent);
                        }
                    }
                }
            }
        } catch (IOException e) {
            log.warn("Could not clean up directory {}: {}", directory, e.getMessage());
        }
    }

//    @Override
//    @Scheduled(cron = "0 0 2 * * ?")
//    @Transactional
//    public void processRetentionPolicyForArchives() {
//        log.info("Starting scheduled retention policy processing for archives");
//
//        List<ArchiveReference> primaryArchives = archiveReferenceRepository
//                .findAllPrimaryArchivesForRetentionCheck();
//
//        int processedCount = 0;
//        int movedCount = 0;
//
//        for (ArchiveReference archiveRef : primaryArchives) {
//            try {
//                if (shouldMoveToSecondaryArchive(archiveRef)) {
//                    moveToSecondaryArchive(archiveRef);
//                    movedCount++;
//                }
//                processedCount++;
//            } catch (Exception e) {
//                log.error("Error processing retention policy for archive {}: {}",
//                        archiveRef.getId(), e.getMessage(), e);
//            }
//        }
//
//        log.info("Scheduled retention policy processing completed. Processed: {}, Moved to secondary: {}",
//                processedCount, movedCount);
//    }

    @Override
    public List<ArchiveReference> getArchiveReferencesByBranch(Integer branchId) {
        return archiveReferenceRepository.findByBranchId(branchId);
    }

    @Override
    public List<ArchiveReference> getArchiveReferencesByDepartment(Integer departmentId) {
        return archiveReferenceRepository.findByDepartmentId(departmentId);
    }

    @Override
    public List<ArchiveReference> getArchiveReferencesByDepartmentAndDateRange(
            Integer departmentId, LocalDateTime fromDate, LocalDateTime toDate) {
        return archiveReferenceRepository.findByDepartmentAndDateRange(departmentId, fromDate, toDate);
    }

    @Override
    public List<ArchiveReference> getAllArchiveReferences() {
        return archiveReferenceRepository.findAll();
    }

    @Override
    public List<ArchiveReference> getPrimaryArchiveReferences() {
        return archiveReferenceRepository.findByStorageType("PRIMARY");
    }

    @Override
    public List<ArchiveReference> getSecondaryArchiveReferences() {
        return archiveReferenceRepository.findByStorageType("SECONDARY");
    }

//    private boolean shouldMoveToSecondaryArchive(ArchiveReference archiveRef) {
//        RetentionPolicy policy = getApplicableRetentionPolicy(archiveRef);
//        if (policy == null || !policy.getIsActive()) {
//            return false;
//        }
//
//        LocalDateTime archiveDate = archiveRef.getArchiveDate();
//        long daysSinceArchival = ChronoUnit.DAYS.between(archiveDate, LocalDateTime.now());
//
//        boolean shouldMove = daysSinceArchival >= policy.getRetentionPeriodDays();
//
//        if (shouldMove) {
//            archiveRef.setRetentionPolicyId(policy.getId());
//            log.info("Document {} should be moved to secondary archive after {} days (policy: {} days)",
//                    archiveRef.getFileName(), daysSinceArchival, policy.getRetentionPeriodDays());
//        }
//
//        return shouldMove;
//    }

    private RetentionPolicy getApplicableRetentionPolicy(ArchiveReference archiveRef) {
        Integer departmentId = archiveRef.getDepartment() != null ?
                archiveRef.getDepartment().getId() : null;
        Integer categoryId = null;

        if (archiveRef.getDocumentDetail() != null &&
                archiveRef.getDocumentDetail().getDocumentHeader() != null &&
                archiveRef.getDocumentDetail().getDocumentHeader().getCategoryMaster() != null) {
            categoryId = archiveRef.getDocumentDetail().getDocumentHeader().getCategoryMaster().getId();
        }

        if (departmentId != null && categoryId != null) {
            RetentionPolicy policy = retentionPolicyService
                    .getRetentionPolicyByDepartmentAndCategory(departmentId, categoryId);
            if (policy != null && policy.getIsActive()) {
                return policy;
            }
        }

        if (departmentId != null) {
            List<RetentionPolicy> policies = retentionPolicyService
                    .getRetentionPoliciesByDepartment(departmentId);
            return policies.stream()
                    .filter(RetentionPolicy::getIsActive)
                    .findFirst()
                    .orElse(null);
        }

        if (categoryId != null) {
            List<RetentionPolicy> policies = retentionPolicyService
                    .getRetentionPoliciesByCategory(categoryId);
            return policies.stream()
                    .filter(RetentionPolicy::getIsActive)
                    .findFirst()
                    .orElse(null);
        }

        return null;
    }

    private Path resolveSourcePath(String originalPath) {
        if (originalPath == null) {
            throw new RuntimeException("Original path is null");
        }

        // Handle archived paths
        if (originalPath.startsWith("ARCHIVED:")) {
            String archivePath = originalPath.substring(9); // Remove "ARCHIVED:"
            return Paths.get(primaryArchiveStoragePath).resolve(archivePath.replace("\\", "/"));
        }

        // Handle absolute paths
        if (originalPath.matches("^[A-Za-z]:\\\\.*") || originalPath.startsWith("/")) {
            return Paths.get(originalPath.replace("\\", "/"));
        }

        // Handle relative paths
        return Paths.get(baseStoragePath).resolve(originalPath.replace("\\", "/"));
    }

    private String buildArchivePathStructure(DocumentDetails documentDetail) {
        String branchName = documentDetail.getDocumentHeader().getEmployee().getBranch().getName();
        String deptName = documentDetail.getDocumentHeader().getEmployee().getDepartment().getName();
        String yearName = documentDetail.getDocumentHeader().getYearMaster().getName();
        String categoryName = documentDetail.getDocumentHeader().getCategoryMaster().getName();
        String version = documentDetail.getVersion();

        return String.format("%s/%s/%s/%s/%s",
                sanitizePath(branchName),
                sanitizePath(deptName),
                sanitizePath(yearName),
                sanitizePath(categoryName),
                sanitizePath(version));
    }

    private String sanitizePath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "Unknown";
        }
        String normalized = path.trim().replace("\\", "/");
        return normalized
                .replaceAll("[^a-zA-Z0-9./\\-_]", "_")
                .replaceAll("\\s+", "_");
    }
}
