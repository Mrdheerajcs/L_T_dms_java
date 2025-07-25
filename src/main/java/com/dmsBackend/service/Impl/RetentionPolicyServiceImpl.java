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
        // ← ADD THIS LOG
        log.info("RetentionPolicyServiceImpl initialized - Automatic scheduling should be active");
    }

    // ADD: PostConstruct method to verify scheduling
    @PostConstruct
    public void initScheduling() {
        log.info("=== RETENTION POLICY SERVICE INITIALIZED ===");
        log.info("Automatic retention check will run every 60 seconds");
        log.info("Next check will start in 60 seconds from now: {}",
                LocalDateTime.now().plusMinutes(1));
    }
    private final AtomicBoolean isProcessing = new AtomicBoolean(false);

    // AUTOMATIC SCHEDULING - Runs every 1 minute
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void automaticRetentionCheck() {
        if (isProcessing.get()) {
            log.debug("Retention check already in progress, skipping this cycle");
            return;
        }

        try {
            isProcessing.set(true);
            log.info("Starting automatic retention policy check...");

            // Use the SAME logic as manual processing
            List<DocumentDetails> documentsToProcess = documentDetailsRepository
                    .findDocumentsNotArchived("ARCHIVED:");
            List<RetentionPolicy> activePolicies = retentionPolicyRepository.findByIsActiveTrue();

            log.info("Found {} eligible documents and {} active policies",
                    documentsToProcess.size(), activePolicies.size());

            int scheduledCount = 0;
            int archivedCount = 0;
            int skippedCount = 0;

            for (DocumentDetails document : documentsToProcess) {
                try {
                    // Use the SAME processDocument method as manual processing
                    ArchiveReference result = processDocument(document, activePolicies);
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
                    log.error("Error processing document {} automatically: {}",
                            document.getDocName(), e.getMessage());
                    skippedCount++;
                }
            }

            log.info("Automatic retention check completed - Scheduled: {}, Archived: {}, Skipped: {}",
                    scheduledCount, archivedCount, skippedCount);

        } catch (Exception e) {
            log.error("Error in automatic retention check", e);
        } finally {
            isProcessing.set(false);
        }
    }




    // DAILY COMPREHENSIVE CHECK - Runs at 1:00 AM every day
    @Override
    @Scheduled(cron = "0 0 1 * * ?")
    public List<DocumentDetails> runRetentionPolicyCheck() {
        log.info("Starting daily comprehensive retention policy check...");
        Map<String, Object> result = runManualRetentionCheck();
        return (List<DocumentDetails>) result.getOrDefault("processedDocuments", new ArrayList<>());
    }

    // MANUAL RETENTION CHECK (for API calls) - FIXED SERIALIZATION ISSUE
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Map<String, Object> runManualRetentionCheck() {
        log.info("Starting manual retention policy check via API...");
        return processDocuments(true);
    }

    // UNIFIED PROCESSING METHOD (for manual checks) - FIXED SERIALIZATION
    private Map<String, Object> processDocuments(boolean isManual) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> processedDocuments = new ArrayList<>();
        List<Map<String, Object>> waitingDocuments = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Map<String, Map<String, Object>> policyResults = new HashMap<>();

        try {
            List<DocumentDetails> documentsToProcess = documentDetailsRepository
                    .findDocumentsNotArchived("ARCHIVED:");

            // Group documents by their branch
            Map<Integer, List<DocumentDetails>> documentsByBranch = documentsToProcess.stream()
                    .filter(doc -> doc.getDocumentHeader() != null &&
                            doc.getDocumentHeader().getEmployee() != null &&
                            doc.getDocumentHeader().getEmployee().getBranch() != null)
                    .collect(Collectors.groupingBy(
                            doc -> doc.getDocumentHeader().getEmployee().getBranch().getId()));

            for (Map.Entry<Integer, List<DocumentDetails>> entry : documentsByBranch.entrySet()) {
                Integer branchId = entry.getKey();
                List<DocumentDetails> branchDocuments = entry.getValue();

                // Get only policies for this specific branch
                List<RetentionPolicy> activePolicies = retentionPolicyRepository.findByBranchIdAndIsActiveTrue(branchId);

                for (DocumentDetails document : branchDocuments) {
                    try {
                        ArchiveReference archiveRef = processDocument(document, activePolicies);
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
                                    data.put("branch", policy.getBranch() != null ?
                                            policy.getBranch().getName() : "N/A");
                                    data.put("department", policy.getDepartment() != null ?
                                            policy.getDepartment().getName() : "N/A");
                                    data.put("retentionPeriodValue", policy.getRetentionPeriodValue());
                                    data.put("retentionPeriodUnit", policy.getRetentionPeriodUnit());
                                    data.put("retentionPeriodDays", policy.getRetentionPeriodDays());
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

        return isManual ? result : null;
    }

    // PROCESS INDIVIDUAL DOCUMENT (for manual processing)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    private ArchiveReference processDocument(DocumentDetails document, List<RetentionPolicy> activePolicies) throws Exception {
        Optional<ArchiveReference> existingRef = archiveReferenceRepository
                .findTopByDocumentDetailOrderByArchiveDateDesc(document);

        if (existingRef.isPresent() && existingRef.get().getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
            return existingRef.get();
        }

        RetentionPolicy policy = findApplicableRetentionPolicy(document, activePolicies);
        if (policy == null) {
            return null;
        }

        ArchiveReference archiveRef = existingRef.orElseGet(() -> {
            ArchiveReference newRef = new ArchiveReference();
            newRef.setDocumentDetail(document);
            newRef.setOriginalPath(document.getPath());
            newRef.setFileName(document.getDocName());
            newRef.setStatus(ArchiveReference.ArchiveStatus.SCHEDULING);
            newRef.setRetentionPolicyId(policy.getId());
            newRef.setStorageType("PRIMARY");

            // ✅ Use the original docName instead of generating a new name
            newRef.setName(document.getDocName());

            newRef.setArchivePath("PENDING_ARCHIVE_PATH");
            newRef.setFileSize(0L);
            newRef.setAccessCount(0);
            newRef.setLastAccessed(LocalDateTime.now()); // Set once on first scheduling

            if (document.getDocumentHeader() != null && document.getDocumentHeader().getEmployee() != null) {
                newRef.setBranch(document.getDocumentHeader().getEmployee().getBranch());
                newRef.setDepartment(document.getDocumentHeader().getEmployee().getDepartment());
            }

            return archiveReferenceRepository.save(newRef);
        });

        if (!shouldArchiveDocument(document, policy)) {
            if (archiveRef.getStatus() != ArchiveReference.ArchiveStatus.SCHEDULING) {
                archiveRef.setStatus(ArchiveReference.ArchiveStatus.SCHEDULING);
                archiveRef.setArchiveDate(null); // ✅ Clear archiveDate if re-scheduling
                archiveReferenceRepository.save(archiveRef);
            }
            return archiveRef;
        }

        try {
            Path sourcePath = tryAlternativePathResolution(document);
            String archivePath = buildArchivePathStructure(document);

            // ✅ Always use the original docName for the target file name
            Path targetPath = Paths.get(archiveStoragePath)
                    .resolve(archivePath)
                    .resolve(document.getDocName());

            Files.createDirectories(targetPath.getParent());
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

            document.setPath("ARCHIVED:" + archivePath + "/" + document.getDocName());
            documentDetailsRepository.save(document);

            archiveRef.setStatus(ArchiveReference.ArchiveStatus.ARCHIVED);

            // ✅ Set archiveDate only once if not already set
            if (archiveRef.getArchiveDate() == null) {
                archiveRef.setArchiveDate(LocalDateTime.now());
            }

            archiveRef.setArchivePath(archivePath + "/" + document.getDocName());
            archiveRef.setFileSize(Files.size(targetPath));

            archiveReferenceRepository.save(archiveRef);

            return archiveRef;

        } catch (Exception e) {
            log.error("Failed to archive document {}: {}", document.getDocName(), e.getMessage());

            if (archiveRef.getArchivePath() != null && !"PENDING_ARCHIVE_PATH".equals(archiveRef.getArchivePath())) {
                archiveRef.setStatus(ArchiveReference.ArchiveStatus.FAILED);
                archiveReferenceRepository.save(archiveRef);
            } else {
                log.warn("Skipping save of FAILED ArchiveReference because archivePath is invalid.");
            }

            throw e;
        }
    }

    // Helper method to find eligible documents for processing
    private List<DocumentDetails> findEligibleDocumentsForProcessing() {
        List<DocumentDetails> allDocuments = documentDetailsRepository.findDocumentsNotArchived("ARCHIVED:");
        List<DocumentDetails> eligibleDocuments = new ArrayList<>();

        for (DocumentDetails document : allDocuments) {
            // Skip already archived documents
            if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                continue;
            }

            // Check if document has any existing archive reference
            Optional<ArchiveReference> existingRef = archiveReferenceRepository
                    .findTopByDocumentDetailOrderByArchiveDateDesc(document);

            if (existingRef.isPresent()) {
                ArchiveReference ref = existingRef.get();

                // Skip documents that are permanently failed
                if (ref.getStatus() == ArchiveReference.ArchiveStatus.FAILED) {
                    List<ArchiveReference> allRefsForDoc = archiveReferenceRepository
                            .findByDocumentDetailOrderByArchiveDateDesc(document);

                    long failedCount = allRefsForDoc.stream()
                            .filter(ar -> ar.getStatus() == ArchiveReference.ArchiveStatus.FAILED)
                            .count();

                    if (failedCount >= 3) {
                        continue;
                    }

                    // For documents with less than 3 failures, check if enough time has passed
                    if (ref.getLastAccessed() != null &&
                            ChronoUnit.HOURS.between(ref.getLastAccessed(), LocalDateTime.now()) < 24) {
                        continue;
                    }
                }

                // Skip already archived documents
                if (ref.getStatus() == ArchiveReference.ArchiveStatus.ARCHIVED) {
                    continue;
                }
            }

            eligibleDocuments.add(document);
        }

        return eligibleDocuments;
    }

    // FIXED: Create serializable document map
    private Map<String, Object> createDocumentMap(DocumentDetails document, ArchiveReference archiveRef) {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("id", document.getId());
        docMap.put("fileName", document.getDocName());

        if (document.getDocumentHeader() != null && document.getDocumentHeader().getCreatedOn() != null) {
            docMap.put("uploadDate", document.getDocumentHeader().getCreatedOn().toString());
        } else {
            docMap.put("uploadDate", "N/A");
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

    private String generateArchiveName(DocumentDetails document) {
        try {
            String branchName = "Unknown";
            String deptName = "Unknown";

            if (document.getDocumentHeader() != null && document.getDocumentHeader().getEmployee() != null) {
                if (document.getDocumentHeader().getEmployee().getBranch() != null) {
                    branchName = document.getDocumentHeader().getEmployee().getBranch().getName();
                }
                if (document.getDocumentHeader().getEmployee().getDepartment() != null) {
                    deptName = document.getDocumentHeader().getEmployee().getDepartment().getName();
                }
            }

            LocalDateTime now = LocalDateTime.now();
            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
            DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("hh-mm-a");

            String dateStr = now.format(dateFormatter);
            String timeStr = now.format(timeFormatter).toLowerCase();

            return String.format("%s_%s_%s_%s",
                    sanitizePath(branchName),
                    sanitizePath(deptName),
                    dateStr,
                    timeStr
            );
        } catch (Exception e) {
            log.error("Error generating archive name for document {}: {}", document.getId(), e.getMessage());
            LocalDateTime now = LocalDateTime.now();
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy_hh-mm-a");
            return "ARCHIVE_" + now.format(formatter).toLowerCase();
        }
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

    private String buildArchivePathStructure(DocumentDetails document) {
        try {
            String branchName = document.getDocumentHeader().getEmployee().getBranch().getName();
            String deptName = document.getDocumentHeader().getEmployee().getDepartment().getName();
            String yearName = document.getDocumentHeader().getYearMaster().getName();
            String categoryName = document.getDocumentHeader().getCategoryMaster().getName();
            String version = document.getVersion();
            String filename =document.getDocName();

            return String.format("%s/%s/%s/%s/%s",
                    sanitizePath(branchName),
                    sanitizePath(deptName),
                    sanitizePath(yearName),
                    sanitizePath(categoryName),
                    sanitizePath(version),
                    sanitizePath(filename)
                    );
        } catch (Exception e) {
            log.error("Error building archive path structure for document {}: {}", document.getId(), e.getMessage());
            return "Unknown/Unknown/Unknown/Unknown/Unknown";
        }
    }

    private String sanitizePath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "Unknown";
        }
        return path.trim()
                .replaceAll("[^a-zA-Z0-9./\\-_]", "_")
                .replaceAll("\\s+", "_");
    }

    // UNIFIED ARCHIVE LOGIC - Use same method for both automatic and manual
    private boolean shouldArchiveDocument(DocumentDetails document, RetentionPolicy policy) {
        LocalDateTime documentCreationDate = convertTimestampToLocalDateTime(
                document.getDocumentHeader().getCreatedOn());

        if (documentCreationDate == null) {
            log.warn("Document {} has no creation date, skipping", document.getDocName());
            return false;
        }

        long timeSinceCreation;
        long retentionPeriod = policy.getRetentionPeriodValue();
        RetentionPolicy.TimeUnit unit = policy.getRetentionPeriodUnit();

        // Calculate time since document creation
        switch (unit) {
            case MINUTES:
                timeSinceCreation = ChronoUnit.MINUTES.between(documentCreationDate, LocalDateTime.now());
                break;
            case HOURS:
                timeSinceCreation = ChronoUnit.HOURS.between(documentCreationDate, LocalDateTime.now());
                break;
            case DAYS:
                timeSinceCreation = ChronoUnit.DAYS.between(documentCreationDate, LocalDateTime.now());
                break;
            case MONTHS:
                timeSinceCreation = ChronoUnit.DAYS.between(documentCreationDate, LocalDateTime.now());
                retentionPeriod = retentionPeriod * 30; // Convert months to days
                break;
            default:
                timeSinceCreation = ChronoUnit.MINUTES.between(documentCreationDate, LocalDateTime.now());
        }

        boolean shouldArchive = timeSinceCreation >= retentionPeriod;

        log.debug("Document {} - Created: {}, Time since creation: {} {}, Retention period: {} {}. Should archive: {}",
                document.getDocName(),
                documentCreationDate,
                timeSinceCreation,
                unit.toString().toLowerCase(),
                retentionPeriod,
                unit.toString().toLowerCase(),
                shouldArchive);

        return shouldArchive;
    }

    private LocalDateTime convertTimestampToLocalDateTime(java.sql.Timestamp timestamp) {
        return timestamp != null ? timestamp.toLocalDateTime() : null;
    }

    private RetentionPolicy findApplicableRetentionPolicy(DocumentDetails document, List<RetentionPolicy> activePolicies) {
        if (document.getDocumentHeader() == null ||
                document.getDocumentHeader().getEmployee() == null ||
                document.getDocumentHeader().getEmployee().getBranch() == null) {
            return null;
        }

        // Get document metadata
        Integer branchId = document.getDocumentHeader().getEmployee().getBranch().getId();
        Integer departmentId = document.getDocumentHeader().getEmployee().getDepartment() != null ?
                document.getDocumentHeader().getEmployee().getDepartment().getId() : null;
        Integer categoryId = document.getDocumentHeader().getCategoryMaster() != null ?
                document.getDocumentHeader().getCategoryMaster().getId() : null;

        // 1. Try to find exact match (branch + department + category)
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getBranch() != null && policy.getBranch().getId().equals(branchId) &&
                    (policy.getDepartment() == null ||
                            (departmentId != null && policy.getDepartment().getId().equals(departmentId))) &&
                    (policy.getCategory() == null ||
                            (categoryId != null && policy.getCategory().getId().equals(categoryId)))) {
                return policy;
            }
        }

        // 2. Try to find branch + department match
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getBranch() != null && policy.getBranch().getId().equals(branchId) &&
                    (policy.getDepartment() != null &&
                            (departmentId != null && policy.getDepartment().getId().equals(departmentId)))) {
                return policy;
            }
        }

        // 3. Try to find branch-only match
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getBranch() != null && policy.getBranch().getId().equals(branchId) &&
                    policy.getDepartment() == null && policy.getCategory() == null) {
                return policy;
            }
        }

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
        // Validate required fields
        if (req.getBranchId() == null) {
            throw new IllegalArgumentException("Branch ID is required for retention policy");
        }

        // Set basic policy information
        policy.setDescription(req.getDescription());
        policy.setRetentionPeriodValue(req.getRetentionPeriodValue());

        RetentionPolicy.TimeUnit unit = req.getRetentionPeriodUnit() != null ?
                req.getRetentionPeriodUnit() : RetentionPolicy.TimeUnit.DAYS;
        policy.setRetentionPeriodUnit(unit);

        policy.setRetentionPeriodDays(calculateRetentionDays(req.getRetentionPeriodValue(), unit));
        policy.setIsActive(req.getIsActive());
        policy.setPolicyType(req.getPolicyType());

        // Set branch (required)
        BranchMaster branch = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                .orElseThrow(() -> new EntityNotFoundException("Branch not found with ID: " + req.getBranchId()));
        policy.setBranch(branch);

        // Set department (optional)
        if (req.getDepartmentId() != null) {
            DepartmentMaster department = departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId()))
                    .orElse(null);
            policy.setDepartment(department);
        } else {
            policy.setDepartment(null);
        }

        // Category is not set from UI
        policy.setCategory(null);

        return policy;
    }



    private int calculateRetentionDays(Integer value, RetentionPolicy.TimeUnit unit) {
        if (value == null) return 0;
        if (unit == null) unit = RetentionPolicy.TimeUnit.MINUTES;

        switch (unit) {
            case MINUTES:
                return value;
            case HOURS:
                return value * 60;
            case DAYS:
                return value * 24 * 60;
            case MONTHS:
                return value * 30 * 24 * 60;
            default:
                return value;
        }
    }
}