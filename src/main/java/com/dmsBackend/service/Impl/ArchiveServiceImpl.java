package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.ArchiveRequestDTO;
import com.dmsBackend.service.ArchiveReferenceService;
import com.dmsBackend.service.ArchiveService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.io.FileOutputStream;

@Service
@Slf4j
public class ArchiveServiceImpl implements ArchiveService {

    private final DocumentHeaderRepository documentHeaderRepository;
    private final BranchMasterRepository branchRepository;
    private final DepartmentMasterRepository departmentRepository;
    private final ArchiveReferenceRepository archiveReferenceRepository;
    private final ArchiveReferenceService archiveReferenceService;
    private final DocumentDetailsRepository documentDetailsRepository;

    @Value("${document.storage.path}")
    private String baseStoragePath;

    @Value("${document.archive.path}")
    private String primaryArchiveStoragePath;

    @Value("${document.archive.secondary.path:${document.archive.path}/../DocServerFile}")
    private String secondaryArchiveStoragePath;

    @Value("${document.archive.delete.original:true}")
    private boolean deleteOriginalAfterArchive;

    @Value("${document.archive.cleanup.empty.dirs:true}")
    private boolean cleanupEmptyDirectories;

    public ArchiveServiceImpl(
            DocumentHeaderRepository documentHeaderRepository,
            BranchMasterRepository branchRepository,
            DepartmentMasterRepository departmentRepository,
            ArchiveReferenceRepository archiveReferenceRepository,
            ArchiveReferenceService archiveReferenceService,
            DocumentDetailsRepository documentDetailsRepository) {
        this.documentHeaderRepository = documentHeaderRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.archiveReferenceRepository = archiveReferenceRepository;
        this.archiveReferenceService = archiveReferenceService;
        this.documentDetailsRepository = documentDetailsRepository;
    }

    @Override
    @Transactional
    public String createAndStoreArchive(ArchiveRequestDTO filterDTO) throws IOException {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy_HH-mm-ss"));

        String branchName = filterDTO.getBranchId() != null ?
                branchRepository.findById(filterDTO.getBranchId()).map(BranchMaster::getName).orElse("Branch") :
                "All_Branch";

        String deptName = filterDTO.getDepartmentId() != null ?
                departmentRepository.findById(filterDTO.getDepartmentId()).map(DepartmentMaster::getName).orElse("Department") :
                "All_Department";

        String zipName = branchName + "_" + deptName + "_" + timestamp + ".zip";

        Path archiveDir = Paths.get(primaryArchiveStoragePath);
        if (!Files.exists(archiveDir)) {
            Files.createDirectories(archiveDir);
            log.info("Created archive directory: {}", archiveDir.toAbsolutePath());
        }

        Path archiveFilePath = archiveDir.resolve(zipName);
        List<ArchiveReference> createdReferences = new ArrayList<>();
        List<Path> processedFiles = new ArrayList<>();

        try (FileOutputStream fos = new FileOutputStream(archiveFilePath.toFile());
             ZipOutputStream zipOut = new ZipOutputStream(fos)) {

            if (filterDTO.isAllDataRequest()) {
                log.info("Starting to create archive for all data with date range: {} to {}",
                        filterDTO.getFromDate(), filterDTO.getToDate());

                List<BranchMaster> branches = branchRepository.findAll();
                log.info("Found {} branches to process", branches.size());

                for (BranchMaster branch : branches) {
                    List<DepartmentMaster> departments = departmentRepository.findByBranchId(branch.getId());
                    log.info("Processing branch: {} with {} departments", branch.getName(), departments.size());

                    for (DepartmentMaster department : departments) {
                        List<DocumentHeader> deptDocuments;
                        if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                            deptDocuments = documentHeaderRepository.findByDepartmentAndDateRange(
                                    department.getId(),
                                    filterDTO.getFromDate(),
                                    filterDTO.getToDate()
                            );
                        } else {
                            deptDocuments = documentHeaderRepository.findByDepartment(department.getId());
                        }
                        log.info("Department {} has {} documents", department.getName(), deptDocuments.size());

                        List<DocumentHeader> newDocs = deptDocuments;

                        if (!newDocs.isEmpty()) {
                            List<ArchiveReference> docReferences = streamDocumentsAndCreateReferences(
                                    zipOut, newDocs, branch.getName(), filterDTO.getFileTypes(), zipName, filterDTO, processedFiles);
                            createdReferences.addAll(docReferences);
                        }
                    }
                }
            } else {
                List<DocumentHeader> documents = new ArrayList<>();
                handleDepartmentRequest(filterDTO, documents);
                log.info("Non-all-data request found {} documents", documents.size());

                String branchNameLocal = filterDTO.getBranchId() != null ?
                        branchRepository.findById(filterDTO.getBranchId())
                                .map(BranchMaster::getName)
                                .orElse("Unknown Branch") :
                        "Unknown Branch";

                List<DocumentHeader> newDocs = documents;

                if (!newDocs.isEmpty()) {
                    List<ArchiveReference> docReferences = streamDocumentsAndCreateReferences(
                            zipOut, newDocs, branchNameLocal, filterDTO.getFileTypes(), zipName, filterDTO, processedFiles);
                    createdReferences.addAll(docReferences);
                } else {
                    log.info("No new documents to archive.");
                    return null;
                }
            }

            zipOut.finish();

            if (createdReferences.isEmpty()) {
                log.info("No new archive references created. Deleting empty ZIP file: {}", archiveFilePath.toAbsolutePath());
                Files.deleteIfExists(archiveFilePath);
                return null;
            }

            log.info("Archive successfully created and stored at: {}", archiveFilePath.toAbsolutePath());
            log.info("Created {} archive reference records in database", createdReferences.size());

            if (deleteOriginalAfterArchive) {
                deleteOriginalFilesAfterArchiving(processedFiles, createdReferences);
            }

            return archiveFilePath.toString();

        } catch (IOException e) {
            log.error("Error creating archive file: ", e);
            try {
                Files.deleteIfExists(archiveFilePath);
            } catch (IOException deleteEx) {
                log.warn("Failed to delete incomplete archive file: {}", archiveFilePath, deleteEx);
            }

            for (ArchiveReference ref : createdReferences) {
                try {
                    archiveReferenceRepository.delete(ref);
                } catch (Exception dbEx) {
                    log.warn("Failed to clean up archive reference record: {}", ref.getId(), dbEx);
                }
            }

            throw new IOException("Failed to create archive file", e);
        }
    }

    private void deleteOriginalFilesAfterArchiving(List<Path> processedFiles, List<ArchiveReference> createdReferences) {
        log.info("Starting deletion of {} original files after successful archiving", processedFiles.size());

        int deletedCount = 0;
        int failedCount = 0;

        for (int i = 0; i < processedFiles.size() && i < createdReferences.size(); i++) {
            Path originalFile = processedFiles.get(i);
            ArchiveReference archiveRef = createdReferences.get(i);

            try {
                if (Files.exists(originalFile) && !originalFile.toString().endsWith(".zip")) {
                    boolean deleted = Files.deleteIfExists(originalFile);
                    if (deleted) {
                        deletedCount++;
                        log.info("✅ Deleted original file: {}", originalFile);

                        DocumentDetails documentDetail = archiveRef.getDocumentDetail();
                        if (documentDetail != null) {
                            documentDetail.setPath("ARCHIVED:" + archiveRef.getArchivePath());
                            documentDetailsRepository.save(documentDetail);
                        }

                        if (cleanupEmptyDirectories) {
                            cleanupEmptyDirectoriesAfterDeletion(originalFile.getParent());
                        }
                    } else {
                        failedCount++;
                        log.warn("❌ Failed to delete original file: {}", originalFile);
                    }
                } else if (originalFile.toString().endsWith(".zip")) {
                    log.warn("Skipping deletion of archive ZIP file: {}", originalFile);
                } else {
                    log.warn("⚠️ Original file no longer exists: {}", originalFile);
                }
            } catch (Exception e) {
                failedCount++;
                log.error("❌ Error deleting original file: {} - Error: {}", originalFile, e.getMessage(), e);
            }
        }

        log.info("File deletion summary - Deleted: {}, Failed: {}, Total: {}",
                deletedCount, failedCount, processedFiles.size());
    }
    private void cleanupEmptyDirectoriesAfterDeletion(Path directory) {
        try {
            if (directory == null || !Files.exists(directory)) {
                return;
            }

            Path baseStoragePathNormalized = Paths.get(baseStoragePath).normalize();
            if (directory.normalize().equals(baseStoragePathNormalized)) {
                log.debug("Reached base storage path, stopping directory cleanup");
                return;
            }

            try (var stream = Files.list(directory)) {
                if (stream.findAny().isEmpty()) {
                    Files.delete(directory);
                    log.info("🗑️ Deleted empty directory: {}", directory);
                    cleanupEmptyDirectoriesAfterDeletion(directory.getParent());
                } else {
                    log.debug("Directory not empty, keeping: {}", directory);
                }
            }
        } catch (Exception e) {
            log.warn("Could not clean up directory {}: {}", directory, e.getMessage());
        }
    }

    // ENHANCED: streamDocumentsAndCreateReferences with proper replacement handling
    private List<ArchiveReference> streamDocumentsAndCreateReferences(ZipOutputStream zipOut,
                                                                      List<DocumentHeader> documents, String branchName,
                                                                      Set<String> fileTypes, String archiveFileName,
                                                                      ArchiveRequestDTO filterDTO,
                                                                      List<Path> processedFiles) throws IOException {

        List<ArchiveReference> createdReferences = new ArrayList<>();
        log.info("Processing {} documents for archive creation", documents.size());
        log.info("File types filter: {}", fileTypes);
        log.info("Base storage path: {}", baseStoragePath);

        int processedCount = 0;
        int skippedCount = 0;
        int updatedExistingCount = 0;
        int newArchiveCount = 0;
        int fileNotFoundCount = 0;

        for (DocumentHeader doc : documents) {
            log.info("Processing document header ID: {}", doc.getId());

            if (doc.getDocumentDetails() == null || doc.getDocumentDetails().isEmpty()) {
                log.warn("Document header {} has no document details", doc.getId());
                continue;
            }

            log.info("Document header {} has {} document details", doc.getId(), doc.getDocumentDetails().size());

            for (DocumentDetails detail : doc.getDocumentDetails()) {

                if (archiveReferenceRepository.existsByDocumentDetailId(detail.getId())) {
                    log.info("Document detail ID {} already archived. Skipping.", detail.getId());
                    skippedCount++;
                    continue;
                }

                try {
                    log.info("Processing document detail: '{}' (ID: {}, Path: '{}')",
                            detail.getDocName(), detail.getId(), detail.getPath());

                    boolean fileTypeMatch = isFileTypeMatched(detail.getDocName(), fileTypes);
                    log.info("File type match for '{}': {}", detail.getDocName(), fileTypeMatch);

                    if (!fileTypeMatch) {
                        log.warn("SKIPPING document '{}' - File type doesn't match filter: {}",
                                detail.getDocName(), fileTypes);
                        skippedCount++;
                        continue;
                    }

                    Path originalFilePath = addDocumentToZipForStore(zipOut, doc, detail, branchName, null);

                    if (originalFilePath != null) {
                        processedFiles.add(originalFilePath);
                        processedCount++;

                        ArchiveReference archiveRef = createOrUpdateArchiveReference(detail, doc, archiveFileName, filterDTO);
                        ArchiveReference savedRef = archiveReferenceRepository.save(archiveRef);
                        createdReferences.add(savedRef);

                        if (archiveRef.getId() != null && !archiveRef.getId().equals(savedRef.getId())) {
                            updatedExistingCount++;
                            log.info("✅ Updated existing archive reference for document: {} (ID: {})",
                                    detail.getDocName(), savedRef.getId());
                        } else {
                            newArchiveCount++;
                            log.info("✅ Created new archive reference for document: {} (ID: {})",
                                    detail.getDocName(), savedRef.getId());
                        }
                    } else {
                        fileNotFoundCount++;
                        log.warn("❌ Could not process document: {} - file not found or empty", detail.getDocName());
                    }

                } catch (Exception e) {
                    log.error("Error processing document {}: {}", detail.getDocName(), e.getMessage(), e);
                }
            }
        }

        log.info("Document processing summary: Processed={}, Skipped={}, UpdatedExisting={}, NewArchives={}, FileNotFound={}",
                processedCount, skippedCount, updatedExistingCount, newArchiveCount, fileNotFoundCount);

        return createdReferences;
    }

    private ArchiveReference createOrUpdateArchiveReference(
            DocumentDetails detail,
            DocumentHeader doc,
            String archiveFileName,
            ArchiveRequestDTO filterDTO
    ) {
        ArchiveReference existingRef = archiveReferenceRepository.findByDocumentDetailId(detail.getId());

        // Prepare name components for ZIP
        String branchName = (doc.getEmployee() != null && doc.getEmployee().getBranch() != null)
                ? doc.getEmployee().getBranch().getName()
                : "Unknown_Branch";

        String deptName = (doc.getEmployee() != null && doc.getEmployee().getDepartment() != null)
                ? doc.getEmployee().getDepartment().getName()
                : "Unknown_Department";

        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy_hh-mm-a");

        String branch = sanitizePath(branchName);
        String dept = sanitizePath(deptName);
        String dateRange = "UnknownDateRange";

        // ✅ Convert and format timestamps
        try {
            if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                dateRange = filterDTO.getFromDate().toLocalDateTime().format(dateFormatter)
                        + "_to_" +
                        filterDTO.getToDate().toLocalDateTime().format(dateFormatter);
            }
        } catch (Exception e) {
            log.warn("Could not parse date range from ArchiveRequestDTO: {}", e.getMessage());
        }

        String timeStamp = LocalDateTime.now().format(timeFormatter);
        String namePath = String.format("%s_%s_%s_%s.zip", branch, dept, dateRange, timeStamp);

        // Shared setup logic
        Path filePath = resolveFilePath(detail.getPath().trim());
        long fileSize = 0;
        try {
            if (Files.exists(filePath)) {
                fileSize = Files.size(filePath);
            }
        } catch (Exception e) {
            log.warn("Could not determine file size for {}: {}", detail.getDocName(), e.getMessage());
        }

        if (existingRef != null) {
            // UPDATE
            existingRef.setArchivePath(archiveFileName);
            existingRef.setArchiveDate(LocalDateTime.now());
            existingRef.setLastAccessed(LocalDateTime.now());
            existingRef.setStorageType("PRIMARY");
            existingRef.setRetentionPolicyApplied(false);
            existingRef.setName(namePath);
            existingRef.setFileSize(fileSize);
            return existingRef;
        } else {
            // CREATE
            ArchiveReference archiveRef = new ArchiveReference();
            String originalPath = detail.getPath().trim();
            archiveRef.setOriginalPath(originalPath.startsWith("ARCHIVED:") ? originalPath.substring(9) : originalPath);
            archiveRef.setArchivePath(archiveFileName);
            archiveRef.setFileName(detail.getDocName());
            archiveRef.setArchiveDate(LocalDateTime.now());
            archiveRef.setStorageType("PRIMARY");
            archiveRef.setDocumentDetail(detail);
            archiveRef.setAccessCount(0);
            archiveRef.setRetentionPolicyApplied(false);
            archiveRef.setLastAccessed(LocalDateTime.now());
            archiveRef.setName(namePath);
            archiveRef.setFileSize(fileSize);

            if (doc.getEmployee() != null) {
                archiveRef.setBranch(doc.getEmployee().getBranch());
                archiveRef.setDepartment(doc.getEmployee().getDepartment());
            }

            return archiveRef;
        }
    }

    // Method for store operations - returns the original file path for tracking
    private Path addDocumentToZipForStore(ZipOutputStream zipOut, DocumentHeader doc, DocumentDetails detail,
                                          String branchName, ArchiveReference existingRef) throws IOException {
        String storedPath;
        Path filePath;

        if (existingRef != null) {
            if ("SECONDARY".equals(existingRef.getStorageType())) {
                storedPath = existingRef.getSecondaryArchivePath().trim();
                filePath = Paths.get(secondaryArchiveStoragePath).resolve(storedPath.replace("\\", "/"));
            } else {
                storedPath = existingRef.getArchivePath().trim();
                filePath = Paths.get(primaryArchiveStoragePath).resolve(storedPath.replace("\\", "/"));
            }
        } else {
            storedPath = detail.getPath().trim();

            if (storedPath.startsWith("ARCHIVED:")) {
                String archiveFileName = storedPath.substring(9); // Remove "ARCHIVED:"
                filePath = Paths.get(primaryArchiveStoragePath).resolve(archiveFileName.replace("\\", "/"));
            } else if (storedPath.matches("^[A-Za-z]:\\\\.*") || storedPath.startsWith("/")) {
                filePath = Paths.get(storedPath.replace("\\", "/"));
            } else {
                filePath = Paths.get(baseStoragePath).resolve(storedPath.replace("\\", "/"));
            }
        }

        log.info("Checking if file exists at: {}", filePath.toAbsolutePath());

        if (Files.exists(filePath)) {
            log.info("✅ File exists, processing...");
            try {
                String deptName = doc.getEmployee() != null && doc.getEmployee().getDepartment() != null
                        ? doc.getEmployee().getDepartment().getName()
                        : "Unknown_Department";
                String yearName = doc.getYearMaster() != null
                        ? doc.getYearMaster().getName()
                        : "Unknown_Year";
                String categoryName = doc.getCategoryMaster() != null
                        ? doc.getCategoryMaster().getName()
                        : "Unknown_Category";
                String version = detail.getVersion() != null
                        ? detail.getVersion()
                        : "Unknown_Version";

                String zipPath = String.format("%s/%s/%s/%s/%s/%s",
                        sanitizePath(branchName),
                        sanitizePath(deptName),
                        sanitizePath(yearName),
                        sanitizePath(categoryName),
                        sanitizePath(version),
                        sanitizePath(detail.getDocName())
                );

                byte[] fileContent = Files.readAllBytes(filePath);
                if (fileContent.length > 0) {
                    addToZip(zipOut, zipPath, fileContent);
                    log.debug("Successfully added file to zip: {} (size: {} bytes)", zipPath, fileContent.length);

                    return existingRef == null ? filePath : null;
                } else {
                    log.warn("File is empty: {}", filePath);
                    return null;
                }
            } catch (Exception e) {
                log.error("Error processing document {}: {}", detail.getDocName(), e.getMessage(), e);
                return null;
            }
        } else {
            log.warn("File not found at path: {}", filePath.toAbsolutePath());
            try {
                Path parentDir = filePath.getParent();
                if (parentDir != null && Files.exists(parentDir)) {
                    log.warn("Parent directory exists, listing contents:");
                    Files.list(parentDir).limit(10).forEach(p -> log.warn("  Found: {}", p.getFileName()));
                } else {
                    log.warn("Parent directory does not exist: {}", parentDir);
                }
            } catch (Exception e) {
                log.warn("Could not list parent directory: {}", e.getMessage());
            }
            return null;
        }
    }

    @Override
    public void streamArchive(ArchiveRequestDTO filterDTO, HttpServletResponse response) throws IOException {
        String timestamp = LocalDateTime.now().toString().replace(":", "-");
        String fileName = "archive_" + timestamp + ".zip";

        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        try (ZipOutputStream zipOut = new ZipOutputStream(response.getOutputStream())) {
            if (filterDTO.isAllDataRequest()) {
                log.info("Starting to stream all archives for date range: {} to {}", filterDTO.getFromDate(), filterDTO.getToDate());

                List<BranchMaster> branches = branchRepository.findAll();

                for (BranchMaster branch : branches) {
                    List<DocumentHeader> branchDocuments = new ArrayList<>();
                    List<DepartmentMaster> departments = departmentRepository.findByBranchId(branch.getId());

                    for (DepartmentMaster department : departments) {
                        if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                            branchDocuments.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                                    department.getId(),
                                    filterDTO.getFromDate(),
                                    filterDTO.getToDate()
                            ));
                        } else {
                            branchDocuments.addAll(documentHeaderRepository.findByDepartment(department.getId()));
                        }
                    }

                    if (!branchDocuments.isEmpty()) {
                        streamDocumentsWithinBranch(zipOut, branchDocuments, branch.getName(), filterDTO.getFileTypes());
                        branchDocuments.clear();
                    }
                }
            } else {
                List<DocumentHeader> documents = new ArrayList<>();
                handleDepartmentRequest(filterDTO, documents);

                String branchName = filterDTO.getBranchId() != null ?
                        branchRepository.findById(filterDTO.getBranchId())
                                .map(BranchMaster::getName)
                                .orElse("Unknown Branch") :
                        "Unknown Branch";

                if (!documents.isEmpty()) {
                    streamDocumentsWithinBranch(zipOut, documents, branchName, filterDTO.getFileTypes());
                }
            }

            zipOut.finish();
            log.info("Archive successfully generated and streamed to the client.");

        } catch (IOException e) {
            log.error("Error creating archive: ", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            throw new IOException("Failed to create archive", e);
        }
    }

    private void handleDepartmentRequest(ArchiveRequestDTO filterDTO, List<DocumentHeader> documents) {
        if (filterDTO.getDepartmentId() != null) {
            log.info("Processing request for departmentId: {}", filterDTO.getDepartmentId());

            DepartmentMaster department = departmentRepository.findById(filterDTO.getDepartmentId())
                    .orElseThrow(() -> new RuntimeException("Department not found with ID: " + filterDTO.getDepartmentId()));

            if (filterDTO.getBranchId() != null && !department.getBranch().getId().equals(filterDTO.getBranchId())) {
                throw new RuntimeException("Department does not belong to the specified branch");
            }

            if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                        department.getId(),
                        filterDTO.getFromDate(),
                        filterDTO.getToDate()
                ));
            } else {
                documents.addAll(documentHeaderRepository.findByDepartment(department.getId()));
            }
        } else if (filterDTO.getBranchId() != null) {
            List<DepartmentMaster> departments = departmentRepository.findByBranchId(filterDTO.getBranchId());
            for (DepartmentMaster department : departments) {
                if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                    documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                            department.getId(),
                            filterDTO.getFromDate(),
                            filterDTO.getToDate()
                    ));
                } else {
                    documents.addAll(documentHeaderRepository.findByDepartment(department.getId()));
                }
            }
        }
    }

    private boolean isFileTypeMatched(String fileName, Set<String> fileTypes) {
        if (fileTypes == null || fileTypes.isEmpty()) {
            log.debug("No file types filter specified, including all files");
            return true;
        }

        if (fileName == null || fileName.trim().isEmpty()) {
            log.warn("Empty filename provided for file type matching");
            return false;
        }

        String lowerFileName = fileName.toLowerCase().trim();
        log.debug("Checking file '{}' against file types: {}", fileName, fileTypes);

        boolean matches = fileTypes.stream()
                .filter(type -> type != null && !type.trim().isEmpty())
                .anyMatch(type -> {
                    String cleanType = type.toLowerCase().trim();

                    if (cleanType.startsWith(".")) {
                        cleanType = cleanType.substring(1);
                    }

                    cleanType = "." + cleanType;

                    boolean match = lowerFileName.endsWith(cleanType);
                    log.debug("  Checking '{}' ends with '{}': {}", lowerFileName, cleanType, match);
                    return match;
                });

        log.debug("Final file type match result for '{}': {}", fileName, matches);
        return matches;
    }

    private void streamDocumentsWithinBranch(ZipOutputStream zipOut, List<DocumentHeader> documents, String branchName, Set<String> fileTypes) throws IOException {
        for (DocumentHeader doc : documents) {
            for (DocumentDetails detail : doc.getDocumentDetails()) {
                try {
                    if (!isFileTypeMatched(detail.getDocName(), fileTypes)) {
                        continue;
                    }

                    // ENHANCED: Check if this document is archived with a reference pointer and update access stats
                    ArchiveReference archiveRef = archiveReferenceRepository.findByDocumentDetailId(detail.getId());

                    String storedPath;
                    Path filePath;

                    if (archiveRef != null) {
                        log.info("Found archived reference for document: {} in {} storage",
                                detail.getDocName(), archiveRef.getStorageType())
                        ;

                        // ENHANCED: Update access statistics with proper timestamp
                        archiveRef.setLastAccessed(LocalDateTime.now());
                        archiveRef.setAccessCount(archiveRef.getAccessCount() + 1);
                        archiveReferenceRepository.save(archiveRef);

                        if ("SECONDARY".equals(archiveRef.getStorageType())) {
                            storedPath = archiveRef.getSecondaryArchivePath().trim();
                            filePath = Paths.get(secondaryArchiveStoragePath).resolve(storedPath.replace("\\", "/"));
                        } else {
                            storedPath = archiveRef.getArchivePath().trim();
                            filePath = Paths.get(primaryArchiveStoragePath).resolve(storedPath.replace("\\", "/"));
                        }
                    } else {
                        storedPath = detail.getPath().trim();

                        if (storedPath.matches("^[A-Za-z]:\\\\.*") || storedPath.startsWith("/")) {
                            filePath = Paths.get(storedPath.replace("\\", "/"));
                        } else {
                            filePath = Paths.get(baseStoragePath).resolve(storedPath.replace("\\", "/"));
                        }
                    }

                    log.debug("Attempting to access file at: {}", filePath.toAbsolutePath());

                    if (Files.exists(filePath)) {
                        try {
                            String deptName = doc.getEmployee() != null && doc.getEmployee().getDepartment() != null
                                    ? doc.getEmployee().getDepartment().getName()
                                    : "Unknown_Department";
                            String yearName = doc.getYearMaster() != null
                                    ? doc.getYearMaster().getName()
                                    : "Unknown_Year";
                            String categoryName = doc.getCategoryMaster() != null
                                    ? doc.getCategoryMaster().getName()
                                    : "Unknown_Category";
                            String version = detail.getVersion() != null
                                    ? detail.getVersion()
                                    : "Unknown_Version";

                            String zipPath = String.format("%s/%s/%s/%s/%s/%s",
                                    sanitizePath(branchName),
                                    sanitizePath(deptName),
                                    sanitizePath(yearName),
                                    sanitizePath(categoryName),
                                    sanitizePath(version),
                                    sanitizePath(detail.getDocName())
                            );

                            byte[] fileContent = Files.readAllBytes(filePath);
                            if (fileContent.length > 0) {
                                addToZip(zipOut, zipPath, fileContent);
                                log.info("Successfully added file to zip: {} (size: {} bytes)", zipPath, fileContent.length);
                            } else {
                                log.warn("File is empty: {}", filePath);
                            }
                        } catch (Exception e) {
                            log.error("Error processing document {}: {}", detail.getDocName(), e.getMessage(), e);
                        }
                    } else {
                        log.warn("File not found at path: {}", filePath.toAbsolutePath());
                    }
                } catch (InvalidPathException e) {
                    log.error("Invalid path for document {}: {}", detail.getDocName(), e.getMessage());
                }
            }
        }
    }

    private String sanitizePath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "Unknown";
        }
        String normalized = path.trim().replace("\\", "/");
        String sanitized = normalized
                .replaceAll("[^a-zA-Z0-9./\\-_]", "_")
                .replaceAll("\\s+", "_");
        return sanitized;
    }

    private void addToZip(ZipOutputStream zipOut, String entryPath, byte[] content) throws IOException {
        try {
            String normalizedPath = entryPath.replace("\\", "/");
            ZipEntry entry = new ZipEntry(normalizedPath);
            zipOut.putNextEntry(entry);
            zipOut.write(content);
            zipOut.closeEntry();
            log.debug("Successfully added entry to zip: {}", normalizedPath);
        } catch (IOException e) {
            log.error("Error adding entry to zip {}: {}", entryPath, e.getMessage(), e);
            throw e;
        }
    }

    public List<ArchiveReference> archiveDocuments(List<Integer> documentDetailIds) {
        List<ArchiveReference> archivedReferences = new ArrayList<>();

        for (Integer documentDetailId : documentDetailIds) {
            try {
                ArchiveReference reference = archiveReferenceService.archiveDocument(documentDetailId);
                archivedReferences.add(reference);
                log.info("Successfully archived document detail ID: {}", documentDetailId);
            } catch (Exception e) {
                log.error("Failed to archive document detail ID {}: {}", documentDetailId, e.getMessage(), e);
            }
        }

        return archivedReferences;
    }

    public ArchiveReference archiveDocument(Integer documentDetailId) {
        try {
            ArchiveReference reference = archiveReferenceService.archiveDocument(documentDetailId);
            log.info("Successfully archived document detail ID: {}", documentDetailId);
            return reference;
        } catch (Exception e) {
            log.error("Failed to archive document detail ID {}: {}", documentDetailId, e.getMessage(), e);
            throw new RuntimeException("Failed to archive document", e);
        }
    }



    private Path resolveFilePath(String storedPath) {
        storedPath = storedPath.trim();
        if (storedPath.startsWith("ARCHIVED:")) {
            storedPath = storedPath.substring(9);
            return Paths.get(primaryArchiveStoragePath).resolve(storedPath.replace("\\", "/"));
        } else if (storedPath.matches("^[A-Za-z]:\\\\.*") || storedPath.startsWith("/")) {
            return Paths.get(storedPath.replace("\\", "/"));
        } else {
            return Paths.get(baseStoragePath).resolve(storedPath.replace("\\", "/"));
        }
    }

}
