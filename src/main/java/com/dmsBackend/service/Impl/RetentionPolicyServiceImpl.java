package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.NewRetentionPolicyRequest;
import com.dmsBackend.response.RetentionPolicyRequest;
import com.dmsBackend.service.RetentionPolicyService;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class RetentionPolicyServiceImpl implements RetentionPolicyService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final DocumentHeaderRepository documentHeaderRepository;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final ApplicationContext applicationContext;

    @Autowired
    private ArchiveReferenceRepository archiveReferenceRepository;

    @Value("${document.storage.path}")
    private String primaryStoragePath;

    @Value("${document.archive.path}")
    private String archiveStoragePath;

    @Autowired
    private BranchMasterRepository branchMasterRepository;

    @Autowired
    private DepartmentMasterRepository departmentMasterRepository;

    public RetentionPolicyServiceImpl(
            RetentionPolicyRepository retentionPolicyRepository,
            DocumentHeaderRepository documentHeaderRepository,
            DocumentDetailsRepository documentDetailsRepository,
            ApplicationContext applicationContext) {
        this.retentionPolicyRepository = retentionPolicyRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.documentDetailsRepository = documentDetailsRepository;
        this.applicationContext = applicationContext;
        log.info("RetentionPolicyServiceImpl initialized - Automatic scheduling should be active");
    }

    @PostConstruct
    public void initScheduling() {
        log.info("=== RETENTION POLICY SERVICE INITIALIZED ===");
        log.info("Automatic retention check will run every 60 seconds");
        log.info("Next check will start in 20 seconds from now: {}",
                LocalDateTime.now().plusMinutes(1));
    }

    private final AtomicBoolean isProcessing = new AtomicBoolean(false);

    // This runs every day at 12:00 AM (midnight)
    @Scheduled(cron = "0 0 0 * * *")
    // This code runs every 60 seconds
    // @Scheduled(fixedRate = 60000)
//     @Scheduled(fixedRate = 20000) // Runs every 20 seconds
    @Transactional
    public void automaticRetentionCheck() {
        if (isProcessing.get()) {
            log.debug("Retention check already in progress, skipping this cycle");
            return;
        }

        try {
            isProcessing.set(true);
            log.info("Starting automatic retention policy check...");

            List<DocumentDetails> documentsToProcess = documentDetailsRepository
                    .findDocumentsNotArchivedAndApproved("ARCHIVED:");
            List<RetentionPolicy> activePolicies = retentionPolicyRepository.findByIsActiveTrue();

            log.info("Found {} eligible documents and {} active policies",
                    documentsToProcess.size(), activePolicies.size());

            int scheduledCount = 0;
            int archivedCount = 0;
            int skippedCount = 0;

            for (DocumentDetails document : documentsToProcess) {
                try {
                    // ✅ Skip if document path already indicates it's archived
                    if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                        log.info("⏭️ Document {} already archived (path check). Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Skip if there's already an archived reference
                    Optional<ArchiveReference> existingArchived = archiveReferenceRepository
                            .findTopByDocumentDetailOrderByArchiveDateDesc(document);
                    if (existingArchived.isPresent() &&
                            existingArchived.get().getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                        log.info("⏭️ Document {} already has archived reference. Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 1: Check if document has a matching retention policy
                    RetentionPolicy policy = findApplicableRetentionPolicy(document, activePolicies);
                    if (policy == null) {
                        log.warn("❌ No applicable policy found for document {}. Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 2: Create or get ArchiveReference with SCHEDULING status
                    ArchiveReference archiveRef = createOrGetArchiveReference(document, policy);

                    // ✅ Step 3: Check if retention datetime is defined and has passed
                    LocalDateTime retentionDateTime = policy.getRetentionDateTime();
                    if (retentionDateTime == null || LocalDateTime.now().isBefore(retentionDateTime)) {
                        log.info("⏳ Document {} scheduled but not yet eligible for archival. Retention time: {}",
                                document.getId(), retentionDateTime);
                        scheduledCount++;
                        continue;
                    }

                    // ✅ Step 4: Try to archive the document
                    try {
                        ArchiveReference archivedRef = performArchival(document, policy, archiveRef);
                        if (archivedRef != null && archivedRef.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                            archivedCount++;
                            log.info("✅ Document {} successfully archived", document.getId());
                        } else {
                            skippedCount++;
                            log.warn("⚠️ Document {} archival failed", document.getId());
                        }
                    } catch (Exception e) {
                        // Update status to FAILED
                        archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
                        archiveRef.setLastAccessed(LocalDateTime.now());
                        archiveReferenceRepository.save(archiveRef);

                        log.error("❌ Failed to archive document {}: {}", document.getId(), e.getMessage());
                        skippedCount++;
                    }

                } catch (Exception e) {
                    log.error("Error processing document {} automatically: {}", document.getDocName(), e.getMessage());
                    skippedCount++;
                }
            }

            log.info("✅ Automatic retention check completed - Scheduled: {}, Archived: {}, Skipped: {}",
                    scheduledCount, archivedCount, skippedCount);

        } catch (Exception e) {
            log.error("Error in automatic retention check", e);
        } finally {
            isProcessing.set(false);
        }
    }

    /**
     * Manually triggered retention policy check via API
     * Creates ArchiveReference with SCHEDULING status when policy matches
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Map<String, Object> runManualRetentionCheck() {
        log.info("Starting manual retention policy check via API...");

        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> processedDocuments = new ArrayList<>();
        List<Map<String, Object>> waitingDocuments = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Map<String, Map<String, Object>> policyResults = new HashMap<>();

        try {
            List<DocumentDetails> documentsToProcess = documentDetailsRepository
                    .findDocumentsNotArchivedAndApproved("ARCHIVED:");
            List<RetentionPolicy> activePolicies = retentionPolicyRepository.findByIsActiveTrue();

            log.info("Manual check - Found {} eligible documents and {} active policies",
                    documentsToProcess.size(), activePolicies.size());

            int scheduledCount = 0;
            int archivedCount = 0;
            int skippedCount = 0;

            for (DocumentDetails document : documentsToProcess) {
                try {
                    // ✅ Skip if document path already indicates it's archived
                    if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                        log.info("⏭️ Document {} already archived (path check). Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Skip if there's already an archived reference
                    Optional<ArchiveReference> existingArchived = archiveReferenceRepository
                            .findTopByDocumentDetailOrderByArchiveDateDesc(document);
                    if (existingArchived.isPresent() &&
                            existingArchived.get().getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                        log.info("⏭️ Document {} already has archived reference. Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 1: Check if document has a matching retention policy
                    RetentionPolicy policy = findApplicableRetentionPolicy(document, activePolicies);
                    if (policy == null) {
                        log.warn("❌ No applicable policy found for document {}. Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 2: Create or get ArchiveReference with SCHEDULING status
                    ArchiveReference archiveRef = createOrGetArchiveReference(document, policy);

                    // ✅ Step 3: Check if retention datetime is defined and has passed
                    LocalDateTime retentionDateTime = policy.getRetentionDateTime();
                    if (retentionDateTime == null || LocalDateTime.now().isBefore(retentionDateTime)) {
                        log.info("⏳ Document {} scheduled but not yet eligible for archival. Retention time: {}",
                                document.getId(), retentionDateTime);

                        // Add to waiting documents for response
                        String policyKey = policy.getId().toString();
                        Map<String, Object> policyData = policyResults.computeIfAbsent(policyKey, k -> {
                            Map<String, Object> data = new HashMap<>();
                            data.put("policyType", policy.getPolicyType());
                            data.put("branch", policy.getBranch() != null ? policy.getBranch().getName() : "N/A");
                            data.put("department", policy.getDepartment() != null ? policy.getDepartment().getName() : "All");
                            data.put("retentionDate", policy.getRetentionDate());
                            data.put("retentionTime", policy.getRetentionTime());
                            data.put("retentionDateTime", policy.getRetentionDateTime());
                            data.put("movedDocuments", new ArrayList<>());
                            data.put("notEligibleYet", new ArrayList<>());
                            return data;
                        });

                        Map<String, Object> docMap = createDocumentMapForWaiting(document, policy, archiveRef);
                        waitingDocuments.add(docMap);
                        ((List<Map<String, Object>>) policyData.get("notEligibleYet")).add(docMap);

                        scheduledCount++;
                        continue;
                    }

                    // ✅ Step 4: Try to archive the document
                    try {
                        ArchiveReference archivedRef = performArchival(document, policy, archiveRef);
                        if (archivedRef != null && archivedRef.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                            String policyKey = policy.getId().toString();
                            Map<String, Object> policyData = policyResults.computeIfAbsent(policyKey, k -> {
                                Map<String, Object> data = new HashMap<>();
                                data.put("policyType", policy.getPolicyType());
                                data.put("branch", policy.getBranch() != null ? policy.getBranch().getName() : "N/A");
                                data.put("department", policy.getDepartment() != null ? policy.getDepartment().getName() : "All");
                                data.put("retentionDate", policy.getRetentionDate());
                                data.put("retentionTime", policy.getRetentionTime());
                                data.put("retentionDateTime", policy.getRetentionDateTime());
                                data.put("movedDocuments", new ArrayList<>());
                                data.put("notEligibleYet", new ArrayList<>());
                                return data;
                            });

                            Map<String, Object> docMap = createDocumentMap(document, archivedRef);
                            processedDocuments.add(docMap);
                            ((List<Map<String, Object>>) policyData.get("movedDocuments")).add(docMap);
                            archivedCount++;
                            log.info("✅ Document {} successfully archived", document.getId());
                        } else {
                            skippedCount++;
                            log.warn("⚠️ Document {} archival failed", document.getId());
                        }
                    } catch (Exception e) {
                        // Update status to FAILED
                        archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
                        archiveRef.setLastAccessed(LocalDateTime.now());
                        archiveReferenceRepository.save(archiveRef);

                        errors.add("Failed to archive document " + document.getId() + ": " + e.getMessage());
                        log.error("❌ Failed to archive document {}: {}", document.getId(), e.getMessage());
                        skippedCount++;
                    }

                } catch (Exception e) {
                    errors.add("Failed to process document " + document.getId() + ": " + e.getMessage());
                    log.error("Error processing document {}: {}", document.getId(), e.getMessage());
                    skippedCount++;
                }
            }

            result.put("policyResults", policyResults);
            result.put("processedCount", processedDocuments.size());
            result.put("processedDocuments", processedDocuments);
            result.put("documentsWithPolicies", waitingDocuments.size());
            result.put("documentsWithoutPolicies", skippedCount);
            result.put("errors", errors);
            result.put("success", true);
            result.put("triggerType", "manual");
            result.put("summary", String.format("Manual check completed - Archived: %d, Scheduled: %d, Skipped: %d",
                    archivedCount, scheduledCount, skippedCount));

            log.info("✅ Manual retention check completed - Archived: {}, Scheduled: {}, Skipped: {}",
                    archivedCount, scheduledCount, skippedCount);

        } catch (Exception e) {
            log.error("Global retention check error", e);
            result.put("success", false);
            result.put("error", "Global failure: " + e.getMessage());
        }

        return result;
    }

    /**
     * Creates or gets existing ArchiveReference with SCHEDULING status
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    private ArchiveReference createOrGetArchiveReference(DocumentDetails document, RetentionPolicy policy) {
        // Check if there's already an ArchiveReference for this document
        Optional<ArchiveReference> existingRef = archiveReferenceRepository
                .findTopByDocumentDetailOrderByArchiveDateDesc(document);

        if (existingRef.isPresent()) {
            ArchiveReference ref = existingRef.get();
            // If it's already archived, return it
            if (ref.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                return ref;
            }
            // If it's failed or scheduling, update the policy and return
            if (ref.getStatus() == ArchiveReference.ArchiveStatus.FAILED ||
                    ref.getStatus() == ArchiveReference.ArchiveStatus.SCHEDULING) {
                ref.setRetentionPolicyId(policy.getId());
                ref.setLastAccessed(LocalDateTime.now());
                return archiveReferenceRepository.save(ref);
            }
        }

        // Create new ArchiveReference with SCHEDULING status
        ArchiveReference newRef = new ArchiveReference();
        newRef.setDocumentDetail(document);
        newRef.setOriginalPath(document.getPath());
        newRef.setFileName(document.getDocName());
        newRef.setStatus(ArchiveReference.ArchiveStatus.SCHEDULING);
        newRef.setRetentionPolicyId(policy.getId());
        newRef.setStorageType("PRIMARY");
        newRef.setName(generateArchiveReferenceName(document));
        newRef.setArchivePath("PENDING_ARCHIVE_PATH");
        newRef.setFileSize(0L);
        newRef.setAccessCount(0);
        newRef.setLastAccessed(LocalDateTime.now());

        if (document.getDocumentHeader().getEmployee() != null) {
            newRef.setBranch(document.getDocumentHeader().getEmployee().getBranch());
            newRef.setDepartment(document.getDocumentHeader().getEmployee().getDepartment());
        }

        log.info("📅 Created ArchiveReference with SCHEDULING status for document {}", document.getId());
        return archiveReferenceRepository.save(newRef);
    }

    /**
     * Performs the actual archival process and updates status to ARCHIVED or FAILED
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    private ArchiveReference performArchival(DocumentDetails document, RetentionPolicy policy, ArchiveReference archiveRef) throws Exception {
        if (document.getDocumentHeader() == null ||
                document.getDocumentHeader().getApprovalStatus() != DocApprovalStatus.APPROVED) {
            log.warn("Document {} skipped due to missing or unapproved header.", document.getId());
            return null;
        }

        LocalDateTime retentionDateTime = policy.getRetentionDateTime();
        if (retentionDateTime == null) {
            log.warn("❌ Retention datetime is null for policy {}. Skipping document {}", policy.getId(), document.getId());
            return null;
        }

        // ✅ Check archival cutoff logic
        Timestamp approvalTimestamp = document.getDocumentHeader().getApprovalStatusOn();
        LocalDateTime approvalTime = approvalTimestamp != null ? approvalTimestamp.toLocalDateTime() : null;

        if (approvalTime == null) {
            log.warn("⚠️ Document {} has no approval time. Skipping.", document.getId());
            return null;
        }

        if (approvalTime.isAfter(retentionDateTime)) {
            log.info("🛑 Document {} approved at {} which is after policy time {}. Skipping.",
                    document.getId(), approvalTime, retentionDateTime);
            return null;
        }

        try {
            Path sourcePath = tryAlternativePathResolution(document);
            String archivePath = buildArchivePathStructure(document);
            String originalFilename = document.getDocName();
            Path targetPath = Paths.get(archiveStoragePath)
                    .resolve(archivePath)
                    .resolve(originalFilename);

            Files.createDirectories(targetPath.getParent());
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

            // Update document path
            document.setPath("ARCHIVED:" + archivePath + "/" + originalFilename);
            documentDetailsRepository.save(document);

            // Update ArchiveReference to ARCHIVED status
            archiveRef.setStatus(ArchiveReference.ArchiveStatus.ARCHIVED);
            archiveRef.setArchiveDate(LocalDateTime.now());
            archiveRef.setArchivePath(archivePath + "/" + originalFilename);
            archiveRef.setName(generateArchiveReferenceName(document));
            archiveRef.setFileSize(Files.size(targetPath));
            archiveRef.setFileName(originalFilename);

            log.info("✅ Document {} successfully archived and status updated to ARCHIVED", document.getId());
            return archiveReferenceRepository.save(archiveRef);

        } catch (Exception e) {
            log.error("❌ Failed to archive document {}: {}", document.getDocName(), e.getMessage());

            // Update status to FAILED
            archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
            archiveRef.setLastAccessed(LocalDateTime.now());
            archiveReferenceRepository.save(archiveRef);

            throw e;
        }
    }

    /**
     * Creates document map for documents that are waiting (not eligible yet)
     */
    private Map<String, Object> createDocumentMapForWaiting(DocumentDetails document, RetentionPolicy policy, ArchiveReference archiveRef) {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("id", document.getId());
        docMap.put("fileName", document.getDocName());

        if (document.getDocumentHeader() != null && document.getDocumentHeader().getApprovalStatusOn() != null) {
            docMap.put("approvalDate", document.getDocumentHeader().getApprovalStatusOn().toString());
        } else {
            docMap.put("approvalDate", "N/A");
        }

        docMap.put("archiveDate", "Not eligible yet");
        docMap.put("retentionDateTime", policy.getRetentionDateTime() != null ? policy.getRetentionDateTime().toString() : "N/A");

        if (document.getDocumentHeader() != null && document.getDocumentHeader().getEmployee() != null) {
            docMap.put("branch", document.getDocumentHeader().getEmployee().getBranch() != null ?
                    document.getDocumentHeader().getEmployee().getBranch().getName() : "N/A");
            docMap.put("department", document.getDocumentHeader().getEmployee().getDepartment() != null ?
                    document.getDocumentHeader().getEmployee().getDepartment().getName() : "N/A");
        } else {
            docMap.put("branch", "N/A");
            docMap.put("department", "N/A");
        }

        docMap.put("status", "SCHEDULING");
        docMap.put("reason", "Retention datetime not yet reached");
        docMap.put("archiveReferenceId", archiveRef.getId());

        return docMap;
    }

    private List<DocumentDetails> findEligibleDocumentsForProcessing() {
        List<DocumentDetails> allDocuments = documentDetailsRepository.findDocumentsNotArchivedAndApproved("ARCHIVED:");
        List<DocumentDetails> eligibleDocuments = new ArrayList<>();

        for (DocumentDetails document : allDocuments) {
            // ✅ Skip if document path already indicates it's archived
            if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                log.debug("Document {} already archived (path check). Skipping.", document.getId());
                continue;
            }

            // ✅ Check archive reference status
            Optional<ArchiveReference> existingRef = archiveReferenceRepository
                    .findTopByDocumentDetailOrderByArchiveDateDesc(document);

            if (existingRef.isPresent()) {
                ArchiveReference ref = existingRef.get();

                // ✅ Skip if already archived
                if (ref.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                    log.debug("Document {} already archived (reference check). Skipping.", document.getId());
                    continue;
                }

                // ✅ Handle failed attempts with retry logic
                if (ref.getStatus() == ArchiveReference.ArchiveStatus.FAILED) {
                    List<ArchiveReference> allRefsForDoc = archiveReferenceRepository
                            .findByDocumentDetailOrderByArchiveDateDesc(document);
                    long failedCount = allRefsForDoc.stream()
                            .filter(ar -> ar.getStatus() == ArchiveReference.ArchiveStatus.FAILED)
                            .count();

                    // Skip if too many failed attempts
                    if (failedCount >= 3) {
                        log.debug("Document {} has {} failed attempts. Skipping.", document.getId(), failedCount);
                        continue;
                    }

                    // Skip if recently failed (within 24 hours)
                    if (ref.getLastAccessed() != null &&
                            ChronoUnit.HOURS.between(ref.getLastAccessed(), LocalDateTime.now()) < 24) {
                        log.debug("Document {} failed recently. Skipping.", document.getId());
                        continue;
                    }
                }
            }

            // ✅ Only add documents that are truly eligible
            eligibleDocuments.add(document);
            log.debug("Document {} added to eligible list", document.getId());
        }

        log.info("Filtered {} eligible documents from {} total documents",
                eligibleDocuments.size(), allDocuments.size());
        return eligibleDocuments;
    }

    private Map<String, Object> createDocumentMap(DocumentDetails document, ArchiveReference archiveRef) {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("id", document.getId());
        docMap.put("fileName", document.getDocName());
        if (document.getDocumentHeader() != null && document.getDocumentHeader().getApprovalStatusOn() != null) {
            docMap.put("approvalDate", document.getDocumentHeader().getApprovalStatusOn().toString());
        } else {
            docMap.put("approvalDate", "N/A");
        }
        if (archiveRef.getArchiveDate() != null) {
            docMap.put("archiveDate", archiveRef.getArchiveDate().toString());
        } else {
            docMap.put("archiveDate", "N/A");
        }
        if (document.getDocumentHeader() != null && document.getDocumentHeader().getEmployee() != null) {
            docMap.put("branch", document.getDocumentHeader().getEmployee().getBranch() != null ?
                    document.getDocumentHeader().getEmployee().getBranch().getName() : "N/A");
            docMap.put("department", document.getDocumentHeader().getEmployee().getDepartment() != null ?
                    document.getDocumentHeader().getEmployee().getDepartment().getName() : "N/A");
        } else {
            docMap.put("branch", "N/A");
            docMap.put("department", "N/A");
        }
        docMap.put("status", archiveRef.getStatus().toString());
        docMap.put("archiveReferenceId", archiveRef.getId());
        return docMap;
    }

    private Path tryAlternativePathResolution(DocumentDetails document) throws IOException {
        String originalPath = document.getPath() != null ? document.getPath().trim() : "";
        if (!originalPath.isEmpty()) {
            try {
                if (originalPath.matches("^[A-Za-z]:\\\\.*") || originalPath.startsWith("/")) {
                    Path absolutePath = Paths.get(originalPath.replace("\\", "/"));
                    if (Files.exists(absolutePath)) {
                        return absolutePath;
                    }
                }
                Path relativePath = Paths.get(primaryStoragePath).resolve(originalPath.replace("\\", "/"));
                if (Files.exists(relativePath)) {
                    return relativePath;
                }
            } catch (Exception e) {
                log.warn("Error with original path resolution for {}: {}", document.getDocName(), e.getMessage());
            }
        }

        try {
            String branchName = document.getDocumentHeader().getEmployee().getBranch().getName();
            String deptName = document.getDocumentHeader().getEmployee().getDepartment().getName();
            String yearName = document.getDocumentHeader().getYearMaster().getName();
            String categoryName = document.getDocumentHeader().getCategoryMaster().getName();
            String version = document.getVersion();
            String fileName = document.getDocName();

            String[] pathVariations = {
                    String.format("%s/%s/%s/%s/%s/%s", branchName, deptName, yearName, categoryName, version, fileName),
                    String.format("%s\\%s\\%s\\%s\\%s\\%s", branchName, deptName, yearName, categoryName, version, fileName),
                    String.format("%s/%s/%s/%s/%s", sanitizePath(branchName), sanitizePath(deptName),
                            sanitizePath(yearName), sanitizePath(categoryName), fileName),
                    fileName
            };

            for (String pathVariation : pathVariations) {
                Path testPath = Paths.get(primaryStoragePath).resolve(pathVariation);
                if (Files.exists(testPath)) {
                    log.info("Found file using alternative path resolution: {}", testPath);
                    return testPath;
                }
            }
        } catch (Exception e) {
            log.error("Error in metadata-based path resolution for document {}: {}", document.getId(), e.getMessage());
        }

        throw new IOException("File not found using any path resolution strategy for document: " + document.getDocName());
    }

    /**
     * Builds the directory structure: Branch/Department/Year/Category/Version/
     */
    private String buildArchivePathStructure(DocumentDetails document) {
        try {
            DocumentHeader header = document.getDocumentHeader();
            Employee emp = header.getEmployee();
            return String.format("%s/%s/%s/%s/%s",
                    sanitizePath(emp.getBranch().getName()),
                    sanitizePath(emp.getDepartment().getName()),
                    sanitizePath(header.getYearMaster().getName()),
                    sanitizePath(header.getCategoryMaster().getName()),
                    sanitizePath(document.getVersion()));
        } catch (Exception e) {
            log.error("Error building archive path structure: {}", e.getMessage());
            return "Unknown/Unknown/Unknown/Unknown/Unknown";
        }
    }

    /**
     * Sanitizes path components (different from name sanitization)
     */
    private String sanitizePath(String input) {
        if (input == null) return "Unknown";
        return input.trim()
                .replaceAll("[^a-zA-Z0-9.-]", "_")
                .replaceAll("\\.\\.", "_") // Prevent path traversal
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
    }

    private boolean shouldArchiveDocument(DocumentDetails document, RetentionPolicy policy) {
        if (document.getDocumentHeader() == null ||
                document.getDocumentHeader().getApprovalStatus() != DocApprovalStatus.APPROVED) {
            return false;
        }

        LocalDateTime retentionDateTime = policy.getRetentionDateTime();
        if (retentionDateTime == null) {
            log.warn("Policy {} has no retention date/time set", policy.getId());
            return false;
        }

        LocalDateTime approvalDate = convertTimestampToLocalDateTime(
                document.getDocumentHeader().getApprovalStatusOn());
        if (approvalDate == null) {
            log.warn("Document {} has no approval date, skipping", document.getDocName());
            return false;
        }

        boolean shouldArchive = LocalDateTime.now().isAfter(retentionDateTime);
        log.debug("Document {} - Approved: {}, Retention DateTime: {}. Should archive: {}",
                document.getDocName(),
                approvalDate,
                retentionDateTime,
                shouldArchive);
        return shouldArchive;
    }

    private LocalDateTime convertTimestampToLocalDateTime(java.sql.Timestamp timestamp) {
        return timestamp != null ? timestamp.toLocalDateTime() : null;
    }

    private RetentionPolicy findApplicableRetentionPolicy(DocumentDetails document, List<RetentionPolicy> activePolicies) {
        if (document.getDocumentHeader() == null ||
                document.getDocumentHeader().getEmployee() == null ||
                document.getDocumentHeader().getEmployee().getBranch() == null ||
                document.getDocumentHeader().getEmployee().getDepartment() == null) {
            log.warn("❌ Document {} missing branch or department info. Skipping policy match.", document.getId());
            return null;
        }

        Integer branchId = document.getDocumentHeader().getEmployee().getBranch().getId();
        Integer departmentId = document.getDocumentHeader().getEmployee().getDepartment().getId();

        // 1️⃣ Strict match: branch + department
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getBranch() != null &&
                    policy.getDepartment() != null &&
                    policy.getBranch().getId().equals(branchId) &&
                    policy.getDepartment().getId().equals(departmentId)) {
                log.info("✅ Policy {} matched by branch + department", policy.getId());
                return policy;
            }
        }

        // 2️⃣ Fallback: policy applies to all departments under the branch
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getBranch() != null &&
                    policy.getDepartment() == null &&
                    policy.getBranch().getId().equals(branchId)) {
                log.info("✅ Policy {} matched by branch only (all departments)", policy.getId());
                return policy;
            }
        }

        log.warn("❌ No policy matched for branch={} and department={}", branchId, departmentId);
        return null;
    }

    @Override
    @Transactional
    public RetentionPolicy createPolicy(RetentionPolicyRequest request) {
        RetentionPolicy policy = mapToEntity(new RetentionPolicy(), request);
        return retentionPolicyRepository.save(policy);
    }

    @Override
    @Transactional
    public RetentionPolicy NewCreatePolicy(NewRetentionPolicyRequest newRequest) {
        validatePolicyPeriod(newRequest, null);
        RetentionPolicy policy = mapToNewEntity(new RetentionPolicy(), newRequest);
        return retentionPolicyRepository.save(policy);
    }

    @Override
    public RetentionPolicy updatePolicy(Long id, RetentionPolicyRequest request) {
        RetentionPolicy existing = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Policy not found"));
        return retentionPolicyRepository.save(mapToEntity(existing, request));
    }


    @Override
    @Transactional
    public RetentionPolicy updateNewPolicy(Long id, NewRetentionPolicyRequest req) {
        validatePolicyPeriod(req, id);
        RetentionPolicy existing = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Policy not found with id: " + id));

        // normalize and set fields
        existing.setDescription(req.getDescription());
        if (req.getFromdate() != null) {
            existing.setFromdate(req.getFromdate().withHour(0).withMinute(0).withSecond(0).withNano(0));
        }
        if (req.getTodate() != null) {
            existing.setTodate(req.getTodate().withHour(23).withMinute(59).withSecond(59).withNano(0));
        }
        existing.setRetentionDate(req.getRetentionDate());
        existing.setRetentionTime(req.getRetentionTime());
        existing.setIsActive(req.getIsActive());
        existing.setPolicyType(req.getPolicyType());

        // set branch/department (null = global)
        existing.setBranch(req.getBranchId() == null ? null :
                branchMasterRepository.findById(Math.toIntExact(req.getBranchId())).orElse(null));
        existing.setDepartment(req.getDepartmentId() == null ? null :
                departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId())).orElse(null));

        existing.setUpdatedOn(LocalDateTime.now());
        return retentionPolicyRepository.save(existing);
    }

    @Override
    public RetentionPolicy getRetentionPolicyById(Long id) {
        return retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Retention policy not found with ID: " + id));
    }

    @Override
    public List<RetentionPolicy> findAll() {
        return retentionPolicyRepository.findAll();
    }

    @Override
    public List<RetentionPolicy> getAllActiveRetentionPolicies() {
        return retentionPolicyRepository.findByIsActiveTrue();
    }

    @Override
    public List<RetentionPolicy> getRetentionPoliciesByDepartment(Integer departmentId) {
        return retentionPolicyRepository.findByDepartmentIdAndActive(departmentId);
    }

    @Override
    public List<RetentionPolicy> getRetentionPoliciesByCategory(Integer categoryId) {
        return retentionPolicyRepository.findByCategoryIdAndActive(categoryId);
    }

    @Override
    public RetentionPolicy getRetentionPolicyByDepartmentAndCategory(Integer departmentId, Integer categoryId) {
        return retentionPolicyRepository.findByDepartmentIdAndCategoryIdAndActive(departmentId, categoryId)
                .orElse(null);
    }

    @Override
    @Transactional
    public RetentionPolicy deactivateRetentionPolicy(Long id) {
        RetentionPolicy policy = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Retention policy not found with ID: " + id));
        policy.setIsActive(false);
        return retentionPolicyRepository.save(policy);
    }

    @Override
    public List<RetentionPolicy> getAllRetentionPolicies() {
        return retentionPolicyRepository.findAll();
    }

    public List<RetentionPolicy> getPoliciesForBranchAndDepartment(Integer branchId, Integer departmentId) {
        return retentionPolicyRepository.findByBranchIdAndDepartmentIdOrAll(branchId, departmentId);
    }

    @Override
    public RetentionPolicy updateStatus(Long id, Boolean isActive) {
        RetentionPolicy existingPolicy = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Retention Policy not found with id: " + id));
        existingPolicy.setIsActive(isActive);
        return retentionPolicyRepository.save(existingPolicy);
    }

    public List<DocumentDetails> runRetentionPolicyCheck(Set<String> fileTypes) {
        Map<String, Object> result = runManualRetentionCheck();
        return (List<DocumentDetails>) result.getOrDefault("processedDocuments", new ArrayList<>());
    }

    private RetentionPolicy mapToEntity(RetentionPolicy policy, RetentionPolicyRequest req) {
        if (req.getBranchId() == null) {
            throw new IllegalArgumentException("Branch ID is required for retention policy");
        }

        policy.setDescription(req.getDescription());
        policy.setRetentionDate(req.getRetentionDate());
        policy.setRetentionTime(req.getRetentionTime());
        policy.setIsActive(req.getIsActive());
        policy.setPolicyType(req.getPolicyType());

        BranchMaster branch = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                .orElseThrow(() -> new EntityNotFoundException("Branch not found with ID: " + req.getBranchId()));
        policy.setBranch(branch);

        if (req.getDepartmentId() != null) {
            DepartmentMaster department = departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId()))
                    .orElse(null);
            policy.setDepartment(department);
        } else {
            policy.setDepartment(null);
        }

        policy.setCategory(null);
        return policy;
    }


    private RetentionPolicy mapToNewEntity(RetentionPolicy policy, NewRetentionPolicyRequest req) {
        policy.setDescription(req.getDescription());

        if (req.getFromdate() != null) {
            LocalDateTime from = req.getFromdate()
                    .withHour(0).withMinute(0).withSecond(0).withNano(0);
            policy.setFromdate(from);
        }

        if (req.getTodate() != null) {
            LocalDateTime to = req.getTodate()
                    .withHour(23).withMinute(59).withSecond(59).withNano(0);
            policy.setTodate(to);
        }

        policy.setRetentionDate(req.getRetentionDate());
        policy.setRetentionTime(req.getRetentionTime());
        policy.setIsActive(req.getIsActive());
        policy.setPolicyType(req.getPolicyType());

        if (req.getBranchId() != null) {
            BranchMaster branchObj = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                    .orElse(null);
            policy.setBranch(branchObj);
        } else {
            policy.setBranch(null);
        }

        if (req.getDepartmentId() != null) {
            DepartmentMaster department = departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId()))
                    .orElse(null);
            policy.setDepartment(department);
        } else {
            policy.setDepartment(null);
        }

        policy.setCategory(null);
        return policy;
    }


    private static final DateTimeFormatter PERIOD_FMT =
            DateTimeFormatter.ofPattern("dd MMMM yyyy 'at' HH:mm");

    private void validatePolicyPeriod(NewRetentionPolicyRequest req, Long excludeId) {
        // Normalize to day start/end
        LocalDateTime from = req.getFromdate()
                .withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime to = req.getTodate()
                .withHour(23).withMinute(59).withSecond(59).withNano(0);

        List<RetentionPolicy> conflicts = retentionPolicyRepository.findOverlappingPolicies(
                req.getPolicyType(),
                from, to,
                req.getBranchId(),
                req.getDepartmentId(),
                excludeId
        );

        if (!conflicts.isEmpty()) {
            RetentionPolicy existing = conflicts.get(0); // show first conflict
            String newPeriod = from.format(PERIOD_FMT) + " TO " + to.format(PERIOD_FMT);
            String existingPeriod = existing.getFromdate().format(PERIOD_FMT)
                    + " TO " + existing.getTodate().format(PERIOD_FMT);

            String statusMsg = Boolean.TRUE.equals(existing.getIsActive())
                    ? "when already archive is on waiting stage"
                    : "when already archived completed";

            // Example final message:
            // Something went wrong: In "24 August 2025 at 00:00 TO 10 October 2025 at 23:59"
            // overlaps with existing "01 September 2025 at 00:00 TO 31 October 2025 at 23:59" period when already archive is on waiting stage
            throw new IllegalArgumentException(
                    "Something went wrong: In \"" + newPeriod + "\" overlaps with existing \"" +
                            existingPeriod + "\" period " + statusMsg
            );
        }
    }


    /**
     * Generates archive reference name in format: Branch_Department_Date_Date_Time
     * Example: Main_Branch_IT_26-07-2025_26-07-2025_01-05-am
     */
    private String generateArchiveReferenceName(DocumentDetails document) {
        // Create formatters for date and time
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("hh-mm-a");

        LocalDateTime now = LocalDateTime.now();
        String dateStr = now.format(dateFormatter);
        String timeStr = now.format(timeFormatter).toLowerCase(); // Ensure lowercase am/pm

        // Get branch and department names with fallbacks
        String branchName = "Unknown";
        String deptName = "Unknown";

        if (document.getDocumentHeader() != null &&
                document.getDocumentHeader().getEmployee() != null) {
            Employee emp = document.getDocumentHeader().getEmployee();
            branchName = emp.getBranch() != null ? emp.getBranch().getName() : "Unknown";
            deptName = emp.getDepartment() != null ? emp.getDepartment().getName() : "Unknown";
        }

        // Sanitize and build the name
        return String.format("%s_%s_%s_%s",
                sanitizeForName(branchName),
                sanitizeForName(deptName),
                dateStr, // Repeated date as per requirement
                timeStr);
    }

    /**
     * Sanitizes strings for use in the archive reference name
     */
    private String sanitizeForName(String input) {
        if (input == null) return "Unknown";
        return input.trim()
                .replaceAll("[^a-zA-Z0-9-]", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
    }
}
