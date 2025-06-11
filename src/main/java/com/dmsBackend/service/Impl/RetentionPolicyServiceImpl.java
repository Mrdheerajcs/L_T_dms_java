package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.RetentionPolicyRequest;
import com.dmsBackend.service.RetentionPolicyService;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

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
    }

    // Existing CRUD methods remain the same...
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

    @Override
    @Scheduled(cron = "0 0 1 * * ?") // Run at 1:00 AM every day
    public List<DocumentDetails> runRetentionPolicyCheck() {
        return runRetentionPolicyCheck(null);
    }

    // ENHANCED: Manual retention check with proper file replacement handling
    @Transactional
    public Map<String, Object> runManualRetentionCheck(Set<String> fileTypes) {
        log.info("Starting manual retention policy check - processing ALL eligible documents");
        log.info("Storage Path: {}", primaryStoragePath);
        log.info("Archive Path: {}", archiveStoragePath);

        Map<String, Object> result = new HashMap<>();
        List<DocumentDetails> processedDocuments = new ArrayList<>();
        Map<String, Object> policyResults = new HashMap<>();
        List<String> errors = new ArrayList<>();
        List<Map<String, Object>> missingDocuments = new ArrayList<>();

        try {
            List<DocumentDetails> eligibleDocuments = findAllEligibleDocuments();
            List<RetentionPolicy> activePolicies = getAllActiveRetentionPolicies();

            log.info("Found {} eligible documents for retention check", eligibleDocuments.size());
            log.info("Found {} active retention policies", activePolicies.size());

            if (eligibleDocuments.isEmpty()) {
                result.put("processedCount", 0);
                result.put("policyResults", new HashMap<>());
                result.put("processedDocuments", new ArrayList<>());
                result.put("errors", new ArrayList<>());
                result.put("missingDocuments", new ArrayList<>());
                result.put("success", true);
                result.put("message", "No eligible documents found for retention processing");
                return result;
            }

            Map<RetentionPolicy, List<DocumentDetails>> policyToDocumentsMap = new HashMap<>();
            int documentsWithPolicies = 0;
            int documentsWithoutPolicies = 0;

            for (DocumentDetails document : eligibleDocuments) {
                RetentionPolicy applicablePolicy = findApplicableRetentionPolicy(document, activePolicies);

                if (applicablePolicy != null) {
                    policyToDocumentsMap.computeIfAbsent(applicablePolicy, k -> new ArrayList<>()).add(document);
                    documentsWithPolicies++;
                } else {
                    documentsWithoutPolicies++;
                    log.info("Document '{}' has no applicable retention policy", document.getDocName());
                }
            }

            log.info("Documents with applicable policies: {}, Documents without policies: {}",
                    documentsWithPolicies, documentsWithoutPolicies);

            for (Map.Entry<RetentionPolicy, List<DocumentDetails>> entry : policyToDocumentsMap.entrySet()) {
                RetentionPolicy policy = entry.getKey();
                List<DocumentDetails> documents = entry.getValue();

                Map<String, Object> policyResult = processPolicyDocuments(policy, documents, errors, missingDocuments);
                policyResults.put(getPolicyDisplayName(policy), policyResult);

                List<Map<String, Object>> archivedDocuments = (List<Map<String, Object>>) policyResult.get("movedDocuments");
                processedDocuments.addAll(documents.subList(0, Math.min(archivedDocuments.size(), documents.size())));
            }

            result.put("processedCount", processedDocuments.size());
            result.put("policyResults", policyResults);
            result.put("processedDocuments", processedDocuments);
            result.put("errors", errors);
            result.put("missingDocuments", missingDocuments);
            result.put("success", true);
            result.put("documentsWithPolicies", documentsWithPolicies);
            result.put("documentsWithoutPolicies", documentsWithoutPolicies);
            result.put("totalPoliciesApplied", policyToDocumentsMap.size());

            log.info("Manual retention check completed - Archived {} documents using {} policies",
                    processedDocuments.size(), policyToDocumentsMap.size());

        } catch (Exception e) {
            log.error("Error during manual retention policy check: {}", e.getMessage(), e);
            result.put("success", false);
            result.put("error", e.getMessage());
            result.put("processedCount", 0);
            result.put("policyResults", new HashMap<>());
            result.put("processedDocuments", new ArrayList<>());
            result.put("errors", errors);
            result.put("missingDocuments", missingDocuments);
        }

        return result;
    }

    private List<DocumentDetails> findAllEligibleDocuments() {
        List<DocumentDetails> allDocuments = documentDetailsRepository.findAll();
        List<DocumentDetails> eligibleDocuments = new ArrayList<>();

        for (DocumentDetails document : allDocuments) {
            if (document.getPath() != null && document.getPath().startsWith("ARCHIVED:")) {
                log.debug("Skipping already archived document: {}", document.getDocName());
                continue;
            }
            eligibleDocuments.add(document);
        }

        log.info("Found {} eligible documents out of {} total documents", eligibleDocuments.size(), allDocuments.size());
        return eligibleDocuments;
    }

    private Map<String, Object> processPolicyDocuments(RetentionPolicy policy, List<DocumentDetails> documents,
                                                       List<String> errors, List<Map<String, Object>> missingDocuments) {
        Map<String, Object> policyResult = new HashMap<>();
        policyResult.put("policyId", policy.getId());
        policyResult.put("policyName", getPolicyDisplayName(policy));

        // Ensure these three fields are always included
        policyResult.put("retentionPeriodValue", policy.getRetentionPeriodValue());
        policyResult.put("retentionPeriodUnit", policy.getRetentionPeriodUnit() != null ?
                policy.getRetentionPeriodUnit().toString() : "MINUTES");
        policyResult.put("retentionPeriodDays", policy.getRetentionPeriodDays());

        policyResult.put("department", policy.getDepartment() != null ?
                policy.getDepartment().getName() : "All Departments");
        policyResult.put("branch", policy.getBranch() != null ?
                policy.getBranch().getName() : "All Branches");

        List<Map<String, Object>> archivedDocuments = new ArrayList<>();
        List<Map<String, Object>> notEligibleYet = new ArrayList<>();

        for (DocumentDetails document : documents) {
            try {
                if (shouldArchiveDocument(document, policy)) {
                    try {
                        moveDocumentToArchive(document, policy);

                        Map<String, Object> docInfo = createDocumentInfo(document, policy);
                        archivedDocuments.add(docInfo);

                        log.info("Successfully archived document '{}' using policy '{}' - moved from storage to archive",
                                document.getDocName(), getPolicyDisplayName(policy));
                    } catch (Exception archiveException) {
                        String error = "Error archiving " + document.getDocName() + ": " + archiveException.getMessage();
                        errors.add(error);
                        log.error(error, archiveException);

                        if (archiveException.getMessage().contains("not found") ||
                                archiveException.getMessage().contains("does not exist")) {
                            Map<String, Object> missingDoc = new HashMap<>();
                            missingDoc.put("path", document.getPath());
                            missingDoc.put("fileName", document.getDocName());
                            missingDoc.put("policy", getPolicyDisplayName(policy));
                            missingDocuments.add(missingDoc);
                        }
                    }
                } else {
                    Map<String, Object> docInfo = createWaitingDocumentInfo(document, policy);
                    notEligibleYet.add(docInfo);

                    LocalDateTime createdDate = convertTimestampToLocalDateTime(document.getDocumentHeader().getCreatedOn());
                    log.info("Document '{}' not eligible yet for policy '{}' - needs {} more days",
                            document.getDocName(), getPolicyDisplayName(policy),
                            policy.getRetentionPeriodDays() - ChronoUnit.DAYS.between(createdDate, LocalDateTime.now()));
                }
            } catch (Exception e) {
                String error = "Error processing " + document.getDocName() + " with policy " +
                        getPolicyDisplayName(policy) + ": " + e.getMessage();
                errors.add(error);
                log.error(error, e);
            }
        }

        policyResult.put("movedDocuments", archivedDocuments);
        policyResult.put("notEligibleYet", notEligibleYet);
        policyResult.put("movedCount", archivedDocuments.size());
        policyResult.put("notEligibleCount", notEligibleYet.size());
        policyResult.put("totalDocumentsForPolicy", documents.size());

        return policyResult;
    }

    // ENHANCED: moveDocumentToArchive with proper replacement and ArchiveReference handling
    private void moveDocumentToArchive(DocumentDetails document, RetentionPolicy policy) throws IOException {
        String originalPath = document.getPath().trim();
        Path sourcePath = resolveSourcePath(originalPath);

        if (!Files.exists(sourcePath)) {
            throw new IOException("Source file not found: " + sourcePath);
        }

        // Create archive path structure in archive storage
        String archivePath = buildArchivePathStructure(document);
        Path archiveDir = Paths.get(archiveStoragePath).resolve(archivePath);
        Files.createDirectories(archiveDir);

        // Move file to archive location (replace if exists)
        Path targetPath = archiveDir.resolve(document.getDocName());
        Files.copy(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

        // Auto-generate descriptive name
        String branchName = document.getDocumentHeader().getEmployee() != null
                ? sanitizePath(document.getDocumentHeader().getEmployee().getBranch().getName())
                : "Unknown_Branch";

        String deptName = document.getDocumentHeader().getEmployee() != null
                ? sanitizePath(document.getDocumentHeader().getEmployee().getDepartment().getName())
                : "Unknown_Department";

        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy_hh-mm-a");
        String timeStamp = LocalDateTime.now().format(timeFormatter);
        String generatedName = String.format("%s_%s_%s.zip", branchName, deptName, timeStamp);

        // ENHANCED: Check if archive reference already exists for this document
        ArchiveReference existingRef = archiveReferenceRepository.findByDocumentDetailId(document.getId());

        if (existingRef != null) {
            log.info("Updating existing archive reference ID: {} for document: {}",
                    existingRef.getId(), document.getDocName());

            existingRef.setArchivePath(archivePath + "/" + document.getDocName());
            existingRef.setFileSize(Files.size(targetPath));
            existingRef.setArchiveDate(LocalDateTime.now());
            existingRef.setLastAccessed(LocalDateTime.now());
            existingRef.setRetentionPolicyApplied(true);
            existingRef.setStorageType("PRIMARY");
            existingRef.setName(generatedName); // ✅ Set name

            if (policy != null) {
                existingRef.setRetentionPolicyId(policy.getId());
            }

            archiveReferenceRepository.save(existingRef);

            log.info("✅ Updated archive reference with ID: {} for document: {}",
                    existingRef.getId(), document.getDocName());

        } else {
            ArchiveReference archiveRef = new ArchiveReference();
            archiveRef.setOriginalPath(originalPath);
            archiveRef.setArchivePath(archivePath + "/" + document.getDocName());
            archiveRef.setFileName(document.getDocName());
            archiveRef.setFileSize(Files.size(targetPath));
            archiveRef.setArchiveDate(LocalDateTime.now());
            archiveRef.setStorageType("PRIMARY");
            archiveRef.setDocumentDetail(document);
            archiveRef.setBranch(document.getDocumentHeader().getEmployee().getBranch());
            archiveRef.setDepartment(document.getDocumentHeader().getEmployee().getDepartment());
            archiveRef.setAccessCount(0);
            archiveRef.setRetentionPolicyApplied(true);
            archiveRef.setLastAccessed(LocalDateTime.now());
            archiveRef.setName(generatedName); // ✅ Set name

            if (policy != null) {
                archiveRef.setRetentionPolicyId(policy.getId());
            }

            archiveReferenceRepository.save(archiveRef);

            log.info("✅ Created new archive reference with ID: {} for document: {}",
                    archiveRef.getId(), document.getDocName());
        }

        // Update document path to indicate it's archived
        document.setPath("ARCHIVED:" + archivePath + "/" + document.getDocName());
        documentDetailsRepository.save(document);

        // Delete original file
        Files.deleteIfExists(sourcePath);

        log.info("Successfully moved document {} from {} to {}",
                document.getDocName(), sourcePath, targetPath);
    }

    // Overloaded method for backward compatibility


    private Path resolveSourcePath(String originalPath) {
        if (originalPath.matches("^[A-Za-z]:\\\\.*") || originalPath.startsWith("/")) {
            return Paths.get(originalPath.replace("\\", "/"));
        }
        return Paths.get(primaryStoragePath).resolve(originalPath.replace("\\", "/"));
    }

    private String buildArchivePathStructure(DocumentDetails document) {
        String branchName = document.getDocumentHeader().getEmployee().getBranch().getName();
        String deptName = document.getDocumentHeader().getEmployee().getDepartment().getName();
        String yearName = document.getDocumentHeader().getYearMaster().getName();
        String categoryName = document.getDocumentHeader().getCategoryMaster().getName();
        String version = document.getVersion();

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
        return path.trim()
                .replaceAll("[^a-zA-Z0-9./\\-_]", "_")
                .replaceAll("\\s+", "_");
    }

    private boolean shouldArchiveDocument(DocumentDetails document, RetentionPolicy policy) {
        LocalDateTime uploadDate = convertTimestampToLocalDateTime(document.getDocumentHeader().getCreatedOn());
        if (uploadDate == null) {
            log.warn("Document {} has no upload date, skipping", document.getDocName());
            return false;
        }

        long timeSinceUpload;
        long retentionPeriod = policy.getRetentionPeriodValue();
        RetentionPolicy.TimeUnit unit = policy.getRetentionPeriodUnit();

        switch (unit) {
            case MINUTES:
                timeSinceUpload = ChronoUnit.MINUTES.between(uploadDate, LocalDateTime.now());
                break;
            case HOURS:
                timeSinceUpload = ChronoUnit.HOURS.between(uploadDate, LocalDateTime.now());
                break;
            case DAYS:
                timeSinceUpload = ChronoUnit.DAYS.between(uploadDate, LocalDateTime.now());
                break;
            case MONTHS:
                timeSinceUpload = ChronoUnit.DAYS.between(uploadDate, LocalDateTime.now());
                retentionPeriod = retentionPeriod * 30; // Convert months to days
                break;
            default:
                timeSinceUpload = ChronoUnit.DAYS.between(uploadDate, LocalDateTime.now());
        }

        boolean shouldArchive = timeSinceUpload >= retentionPeriod;

        log.info("Document {} uploaded on {} ({} {} ago), policy requires {} {}. Should archive: {}",
                document.getDocName(), uploadDate, timeSinceUpload,
                unit.toString().toLowerCase(),
                retentionPeriod,
                unit.toString().toLowerCase(),
                shouldArchive);

        return shouldArchive;
    }

    private Map<String, Object> createDocumentInfo(DocumentDetails document, RetentionPolicy policy) {
        Map<String, Object> docInfo = new HashMap<>();
        LocalDateTime uploadDate = convertTimestampToLocalDateTime(document.getDocumentHeader().getCreatedOn());
        long daysSinceUpload = ChronoUnit.DAYS.between(uploadDate, LocalDateTime.now());

        docInfo.put("fileName", document.getDocName());
        docInfo.put("uploadDate", uploadDate);
        docInfo.put("daysSinceUpload", daysSinceUpload);
        docInfo.put("department", document.getDocumentHeader().getEmployee().getDepartment().getName());
        docInfo.put("branch", document.getDocumentHeader().getEmployee().getBranch().getName());

        return docInfo;
    }

    private Map<String, Object> createWaitingDocumentInfo(DocumentDetails document, RetentionPolicy policy) {
        Map<String, Object> docInfo = createDocumentInfo(document, policy);

        LocalDateTime uploadDate = convertTimestampToLocalDateTime(document.getDocumentHeader().getCreatedOn());
        long daysSinceUpload = ChronoUnit.DAYS.between(uploadDate, LocalDateTime.now());
        long timeRemaining = policy.getRetentionPeriodDays() - daysSinceUpload;

        docInfo.put("timeRemaining", timeRemaining);

        return docInfo;
    }

    private LocalDateTime convertTimestampToLocalDateTime(java.sql.Timestamp timestamp) {
        if (timestamp == null) {
            return null;
        }
        return timestamp.toLocalDateTime();
    }

    private RetentionPolicy findApplicableRetentionPolicy(DocumentDetails document, List<RetentionPolicy> activePolicies) {
        Integer departmentId = document.getDocumentHeader().getEmployee().getDepartment().getId();
        Integer categoryId = document.getDocumentHeader().getCategoryMaster().getId();

        // Priority 1: Exact match (department + category)
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getDepartment() != null && policy.getCategory() != null &&
                    policy.getDepartment().getId().equals(departmentId) &&
                    policy.getCategory().getId().equals(categoryId)) {
                return policy;
            }
        }

        // Priority 2: Department only
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getDepartment() != null && policy.getCategory() == null &&
                    policy.getDepartment().getId().equals(departmentId)) {
                return policy;
            }
        }

        // Priority 3: Category only
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getCategory() != null && policy.getDepartment() == null &&
                    policy.getCategory().getId().equals(categoryId)) {
                return policy;
            }
        }

        // Priority 4: Global policies
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getDepartment() == null && policy.getCategory() == null) {
                return policy;
            }
        }

        return null;
    }

    private String getPolicyDisplayName(RetentionPolicy policy) {
        StringBuilder displayName = new StringBuilder();
        displayName.append(policy.getPolicyType().toString().replace("_", " "));

        if (policy.getDepartment() != null) {
            displayName.append(" - ").append(policy.getDepartment().getName());
        }

        if (policy.getCategory() != null) {
            displayName.append(" - ").append(policy.getCategory().getName());
        }

        if (policy.getDepartment() == null && policy.getCategory() == null) {
            displayName.append(" - Global");
        }

        return displayName.toString();
    }

    public List<DocumentDetails> runRetentionPolicyCheck(Set<String> fileTypes) {
        Map<String, Object> result = runManualRetentionCheck(fileTypes);
        return (List<DocumentDetails>) result.getOrDefault("processedDocuments", new ArrayList<>());
    }

    private RetentionPolicy mapToEntity(RetentionPolicy policy, RetentionPolicyRequest req) {
        policy.setDescription(req.getDescription());
        policy.setRetentionPeriodValue(req.getRetentionPeriodValue());

        // Set unit (default to MINUTES if not specified)
        RetentionPolicy.TimeUnit unit = req.getRetentionPeriodUnit() != null ?
                req.getRetentionPeriodUnit() :
                RetentionPolicy.TimeUnit.MINUTES;
        policy.setRetentionPeriodUnit(unit);

        // Calculate retention days (now properly handles minutes)
        policy.setRetentionPeriodDays(calculateRetentionDays(req.getRetentionPeriodValue(), unit));

        policy.setIsActive(req.getIsActive());
        policy.setPolicyType(req.getPolicyType());

        if (req.getBranchId() != null) {
            BranchMaster branch = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                    .orElseThrow(() -> new EntityNotFoundException("Branch not found"));
            policy.setBranch(branch);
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



        return policy;
    }

    private int calculateRetentionDays(Integer value, RetentionPolicy.TimeUnit unit) {
        if (value == null) return 0;

        if (unit == null) {
            unit = RetentionPolicy.TimeUnit.MINUTES; // Default to minutes if unit not specified
        }

        // Return minutes directly without converting to days
        if (unit == RetentionPolicy.TimeUnit.MINUTES) {
            return value;
        }

        switch (unit) {
            case HOURS:
                return value * 60; // Convert hours to minutes
            case DAYS:
                return value * 24 * 60; // Convert days to minutes
            case MONTHS:
                return value * 30 * 24 * 60; // Convert months to minutes
            default:
                return value; // Default to minutes
        }
    }




}
