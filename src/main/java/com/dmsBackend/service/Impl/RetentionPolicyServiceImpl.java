package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.*;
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
import java.util.stream.Collectors;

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

    // This runs every day at 12:00 AM (midnight) - AUTOMATIC ARCHIVING (WORKS NORMALLY)
//    @Scheduled(cron = "0 0 0 * * *")
// This code runs every 60 seconds
//    @Scheduled(fixedRate = 60000)
@Scheduled(fixedRate = 20000) // Runs every 20 seconds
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
                    // ✅ Step 1: Check if document has a matching retention policy
                    RetentionPolicy policy = findApplicableRetentionPolicy(document, activePolicies);
                    if (policy == null) {
                        log.warn("❌ No applicable policy found for document {}. Skipping.", document.getId());
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 2: Check if retention datetime is defined and has passed
                    LocalDateTime retentionDateTime = policy.getRetentionDateTime();
                    if (retentionDateTime == null || LocalDateTime.now().isBefore(retentionDateTime)) {
                        log.info("⏳ Document {} not yet eligible for archival. Retention time: {}", document.getId(), retentionDateTime);
                        skippedCount++;
                        continue;
                    }

                    // ✅ Step 3: Process document (pass only matched policy) - AUTOMATIC = TRUE ARCHIVING
                    ArchiveReference result = processDocument(document, List.of(policy), true);

                    if (result != null) {
                        switch (result.getStatus()) {
                            case SCHEDULING:
                                scheduledCount++;
                                break;
                            case ARCHIVED:
                                archivedCount++;
                                break;
                            default:
                                skippedCount++;
                                break;
                        }
                    } else {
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
     * Manually triggered retention policy check via API - SHOW DATA ONLY
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Map<String, Object> runManualRetentionCheck() {
        log.info("Starting manual retention policy check via API...");
        return processDocuments(true); // true = manual trigger (DATA ONLY)
    }

    /**
     * Core logic to process retention check
     */
    private Map<String, Object> processDocuments(boolean isManual) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> processedDocuments = new ArrayList<>();
        List<Map<String, Object>> waitingDocuments = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Map<String, Map<String, Object>> policyResults = new HashMap<>();

        try {
            List<DocumentDetails> documentsToProcess = documentDetailsRepository
                    .findDocumentsNotArchivedAndApproved("ARCHIVED:");

            Map<Integer, List<DocumentDetails>> documentsByBranch = documentsToProcess.stream()
                    .filter(doc -> doc.getDocumentHeader() != null &&
                            doc.getDocumentHeader().getEmployee() != null &&
                            doc.getDocumentHeader().getEmployee().getBranch() != null &&
                            doc.getDocumentHeader().getApprovalStatus() == DocApprovalStatus.APPROVED)
                    .collect(Collectors.groupingBy(
                            doc -> doc.getDocumentHeader().getEmployee().getBranch().getId()));

            for (Map.Entry<Integer, List<DocumentDetails>> entry : documentsByBranch.entrySet()) {
                Integer branchId = entry.getKey();
                List<DocumentDetails> branchDocuments = entry.getValue();

                // 🟡 Load active policies for the branch
                List<RetentionPolicy> activePolicies = retentionPolicyRepository
                        .findByBranchIdAndIsActiveTrue(branchId);

                for (DocumentDetails document : branchDocuments) {
                    try {
                        // MANUAL = FALSE (DATA ONLY), AUTOMATIC = TRUE (ACTUAL ARCHIVING)
                        ArchiveReference archiveRef = processDocument(document, activePolicies, !isManual);

                        if (archiveRef != null) {
                            RetentionPolicy policy = activePolicies.stream()
                                    .filter(p -> p.getId().equals(archiveRef.getRetentionPolicyId()))
                                    .findFirst()
                                    .orElse(null);

                            String policyKey = policy != null ? policy.getId().toString() : "unknown";
                            Map<String, Object> policyData = policyResults.computeIfAbsent(policyKey, k -> {
                                Map<String, Object> data = new HashMap<>();
                                if (policy != null) {
                                    data.put("policyType", policy.getPolicyType());
                                    data.put("description", policy.getDescription());
                                    data.put("branch", policy.getBranch() != null ? policy.getBranch().getName() : "N/A");
                                    data.put("department", policy.getDepartment() != null ? policy.getDepartment().getName() : "All");
                                    data.put("retentionDate", policy.getRetentionDate());
                                    data.put("retentionTime", policy.getRetentionTime());
                                    data.put("retentionDateTime", policy.getRetentionDateTime());
                                }
                                data.put("movedDocuments", new ArrayList<>());
                                data.put("notEligibleYet", new ArrayList<>());
                                return data;
                            });

                            Map<String, Object> docMap = createDocumentMap(document, archiveRef);

                            if (archiveRef.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                                processedDocuments.add(docMap);
                                ((List<Map<String, Object>>) policyData.get("movedDocuments")).add(docMap);
                            } else {
                                waitingDocuments.add(docMap);
                                ((List<Map<String, Object>>) policyData.get("notEligibleYet")).add(docMap);
                            }
                        }
                    } catch (Exception e) {
                        errors.add("Failed to process document " + document.getId() + ": " + e.getMessage());
                        log.error("Error processing document {}: {}", document.getId(), e.getMessage());
                    }
                }
            }

            result.put("policyResults", policyResults);
            result.put("processedCount", processedDocuments.size());
            result.put("processedDocuments", processedDocuments);
            result.put("documentsWithPolicies", waitingDocuments.size());
            result.put("documentsWithoutPolicies",
                    documentsToProcess.size() - processedDocuments.size() - waitingDocuments.size());
            result.put("errors", errors);
            result.put("success", true);
            result.put("triggerType", isManual ? "manual" : "automatic");

        } catch (Exception e) {
            log.error("Global retention check error", e);
            result.put("success", false);
            result.put("error", "Global failure: " + e.getMessage());
        }

        return result;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    private ArchiveReference processDocument(DocumentDetails document, List<RetentionPolicy> activePolicies, boolean shouldActuallyArchive) throws Exception {
        if (document.getDocumentHeader() == null ||
                document.getDocumentHeader().getApprovalStatus() != DocApprovalStatus.APPROVED) {
            log.warn("Document {} skipped due to missing or unapproved header.", document.getId());
            return null;
        }

        Optional<ArchiveReference> existingRef = archiveReferenceRepository
                .findTopByDocumentDetailOrderByArchiveDateDesc(document);

        if (existingRef.isPresent() && existingRef.get().getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
            log.info("Document {} already archived. Skipping.", document.getId());
            return existingRef.get();
        }

        // 🔍 Match a valid retention policy
        RetentionPolicy policy = findApplicableRetentionPolicy(document, activePolicies);
        if (policy == null) {
            log.warn("❌ No matching retention policy found for document {}. Skipping archival.", document.getId());
            return null;
        }

        LocalDateTime retentionDateTime = policy.getRetentionDateTime();
        if (retentionDateTime == null) {
            log.warn("❌ Retention datetime is null for policy {}. Skipping document {}", policy.getId(), document.getId());
            return null;
        }

        // ✅ This is the correct archival cutoff logic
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

        // ✅ Create or get archive reference
        ArchiveReference archiveRef = existingRef.orElseGet(() -> {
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

            return archiveReferenceRepository.save(newRef);
        });

        // ===== CONDITIONAL ARCHIVING LOGIC =====
        if (shouldActuallyArchive) {
            // 🟢 AUTOMATIC ARCHIVING - ACTUALLY MOVE FILES
            try {
                Path sourcePath = tryAlternativePathResolution(document);
                String archivePath = buildArchivePathStructure(document);
                String originalFilename = document.getDocName();

                Path targetPath = Paths.get(archiveStoragePath)
                        .resolve(archivePath)
                        .resolve(originalFilename);

                Files.createDirectories(targetPath.getParent());
                Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

                String archiveReferenceName = generateArchiveReferenceName(document);
                document.setPath("ARCHIVED:" + archivePath + "/" + originalFilename);
                documentDetailsRepository.save(document);

                archiveRef.setStatus(ArchiveReference.ArchiveStatus.ARCHIVED);
                archiveRef.setArchiveDate(LocalDateTime.now());
                archiveRef.setArchivePath(archivePath + "/" + originalFilename);
                archiveRef.setName(archiveReferenceName);
                archiveRef.setFileSize(Files.size(targetPath));
                archiveRef.setFileName(originalFilename);

                log.info("✅ Document {} successfully archived automatically", document.getDocName());
                return archiveReferenceRepository.save(archiveRef);

            } catch (Exception e) {
                log.error("❌ Failed to archive document {}: {}", document.getDocName(), e.getMessage());
                if (archiveRef.getArchivePath() != null && !"PENDING_ARCHIVE_PATH".equals(archiveRef.getArchivePath())) {
                    archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
                    archiveReferenceRepository.save(archiveRef);
                }
                throw e;
            }
        } else {
            // 🟡 MANUAL CHECK - SHOW DATA ONLY, DON'T ACTUALLY ARCHIVE
            try {
                // Just validate that the file exists without moving it
                Path sourcePath = tryAlternativePathResolution(document);
                String archivePath = buildArchivePathStructure(document);
                String originalFilename = document.getDocName();

                // Create the archive reference name for display
                String archiveReferenceName = generateArchiveReferenceName(document);

                // Update archive reference with simulated data (not actually archiving)
                archiveRef.setStatus(ArchiveReference.ArchiveStatus.SCHEDULING); // Keep as SCHEDULING to show it would be archived
                archiveRef.setArchivePath(archivePath + "/" + originalFilename);
                archiveRef.setName(archiveReferenceName);
                archiveRef.setFileName(originalFilename);

                // Get file size for display without moving the file
                if (Files.exists(sourcePath)) {
                    archiveRef.setFileSize(Files.size(sourcePath));
                } else {
                    archiveRef.setFileSize(0L);
                }

                log.info("✅ Document {} would be eligible for archiving (showing data only - not actually archived)", document.getDocName());
                return archiveReferenceRepository.save(archiveRef);

            } catch (Exception e) {
                log.error("❌ Error validating document {}: {}", document.getDocName(), e.getMessage());
                archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
                archiveReferenceRepository.save(archiveRef);
                throw e;
            }
        }
    }

    private List<DocumentDetails> findEligibleDocumentsForProcessing() {
        List<DocumentDetails> allDocuments = documentDetailsRepository.findDocumentsNotArchivedAndApproved("ARCHIVED:");
        List<DocumentDetails> eligibleDocuments = new ArrayList<>();

        for (DocumentDetails document : allDocuments) {
            if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                continue;
            }

            Optional<ArchiveReference> existingRef = archiveReferenceRepository
                    .findTopByDocumentDetailOrderByArchiveDateDesc(document);

            if (existingRef.isPresent()) {
                ArchiveReference ref = existingRef.get();

                if (ref.getStatus() == ArchiveReference.ArchiveStatus.FAILED) {
                    List<ArchiveReference> allRefsForDoc = archiveReferenceRepository
                            .findByDocumentDetailOrderByArchiveDateDesc(document);

                    long failedCount = allRefsForDoc.stream()
                            .filter(ar -> ar.getStatus() == ArchiveReference.ArchiveStatus.FAILED)
                            .count();

                    if (failedCount >= 3) {
                        continue;
                    }

                    if (ref.getLastAccessed() != null &&
                            ChronoUnit.HOURS.between(ref.getLastAccessed(), LocalDateTime.now()) < 24) {
                        continue;
                    }
                }

                if (ref.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                    continue;
                }
            }

            eligibleDocuments.add(document);
        }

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
    public RetentionPolicy updatePolicy(Long id, RetentionPolicyRequest request) {
        RetentionPolicy existing = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Policy not found"));
        return retentionPolicyRepository.save(mapToEntity(existing, request));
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

//    private int calculateRetentionDays(Integer value, RetentionPolicy.TimeUnit unit) {
//        if (value == null) return 0;
//        if (unit == null) unit = RetentionPolicy.TimeUnit.MINUTES;
//
//        switch (unit) {
//            case MINUTES:
//                return value;
//            case HOURS:
//                return value * 60;
//            case DAYS:
//                return value * 24 * 60;
//            case MONTHS:
//                return value * 30 * 24 * 60;
//            default:
//                return value;
//        }
//    }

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