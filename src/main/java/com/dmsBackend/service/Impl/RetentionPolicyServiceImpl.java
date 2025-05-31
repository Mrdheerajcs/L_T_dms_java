package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.entity.ArchiveReference;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.RetentionPolicyRepository;
import com.dmsBackend.repository.ArchiveReferenceRepository;
import com.dmsBackend.service.RetentionPolicyService;
import com.dmsBackend.service.ArchiveReferenceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

@Service
@Slf4j
public class RetentionPolicyServiceImpl implements RetentionPolicyService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final DocumentHeaderRepository documentHeaderRepository;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final ArchiveReferenceRepository archiveReferenceRepository;
    private final ApplicationContext applicationContext;

    public RetentionPolicyServiceImpl(
            RetentionPolicyRepository retentionPolicyRepository,
            DocumentHeaderRepository documentHeaderRepository,
            DocumentDetailsRepository documentDetailsRepository,
            ArchiveReferenceRepository archiveReferenceRepository,
            ApplicationContext applicationContext) {
        this.retentionPolicyRepository = retentionPolicyRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.documentDetailsRepository = documentDetailsRepository;
        this.archiveReferenceRepository = archiveReferenceRepository;
        this.applicationContext = applicationContext;
    }

    @Override
    @Transactional
    public RetentionPolicy createRetentionPolicy(RetentionPolicy retentionPolicy) {
        return retentionPolicyRepository.save(retentionPolicy);
    }

    @Override
    @Transactional
    public RetentionPolicy updateRetentionPolicy(Long id, RetentionPolicy retentionPolicy) {
        RetentionPolicy existingPolicy = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Retention policy not found with ID: " + id));

        existingPolicy.setName(retentionPolicy.getName());
        existingPolicy.setDescription(retentionPolicy.getDescription());
        existingPolicy.setRetentionPeriodDays(retentionPolicy.getRetentionPeriodDays());
        existingPolicy.setIsActive(retentionPolicy.getIsActive());
        existingPolicy.setCategory(retentionPolicy.getCategory());
        existingPolicy.setDepartment(retentionPolicy.getDepartment());

        return retentionPolicyRepository.save(existingPolicy);
    }

    @Override
    public RetentionPolicy getRetentionPolicyById(Long id) {
        return retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Retention policy not found with ID: " + id));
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
    @Scheduled(cron = "0 0 1 * * ?") // Run at 1:00 AM every day
    public List<DocumentDetails> runRetentionPolicyCheck() {
        log.info("Starting scheduled retention policy check for PRIMARY archive documents");

        List<DocumentDetails> processedDocuments = new ArrayList<>();
        Map<String, List<ArchiveReference>> policyResults = new HashMap<>();

        try {
            // Get the archive reference service
            ArchiveReferenceService archiveReferenceService =
                    applicationContext.getBean(ArchiveReferenceService.class);

            // Find documents in PRIMARY archive that are eligible for secondary archive
            List<ArchiveReference> primaryArchives = findPrimaryArchivesForRetentionCheck();

            log.info("Found {} documents in PRIMARY archive for retention check", primaryArchives.size());

            List<RetentionPolicy> activePolicies = getAllActiveRetentionPolicies();

            for (ArchiveReference archiveRef : primaryArchives) {
                try {
                    RetentionPolicy applicablePolicy = findApplicableRetentionPolicy(archiveRef, activePolicies);

                    if (applicablePolicy != null && shouldMoveToSecondaryArchive(archiveRef, applicablePolicy)) {
                        // Move to secondary archive
                        archiveReferenceService.moveToSecondaryArchive(archiveRef);

                        // Track the policy and documents moved
                        String policyKey = applicablePolicy.getName() + " (ID: " + applicablePolicy.getId() + ")";
                        policyResults.computeIfAbsent(policyKey, k -> new ArrayList<>()).add(archiveRef);

                        if (archiveRef.getDocumentDetail() != null) {
                            processedDocuments.add(archiveRef.getDocumentDetail());
                        }

                        log.info("Moved document {} to secondary archive based on policy: {}",
                                archiveRef.getFileName(), applicablePolicy.getName());
                    }
                } catch (Exception e) {
                    log.error("Error processing archive reference {}: {}",
                            archiveRef.getId(), e.getMessage(), e);
                }
            }

            // Log summary of policy applications
            logRetentionPolicyResults(policyResults);

        } catch (Exception e) {
            log.error("Error during retention policy check: {}", e.getMessage(), e);
        }

        log.info("Retention policy check completed. Processed {} documents", processedDocuments.size());
        return processedDocuments;
    }

    @Transactional(readOnly = true)
    private List<ArchiveReference> findPrimaryArchivesForRetentionCheck() {
        log.info("Finding PRIMARY archives for retention check");
        List<ArchiveReference> archives = archiveReferenceRepository.findAllPrimaryArchivesForRetentionCheck();
        log.info("Found {} PRIMARY archives that haven't had retention policy applied", archives.size());

        // Log some details about the found archives for debugging
        if (!archives.isEmpty()) {
            for (int i = 0; i < Math.min(5, archives.size()); i++) {
                ArchiveReference ref = archives.get(i);
                log.info("Sample archive {}: fileName={}, archiveDate={}, retentionPolicyApplied={}",
                        i+1, ref.getFileName(), ref.getArchiveDate(), ref.getRetentionPolicyApplied());
            }
        }

        return archives;
    }

    private RetentionPolicy findApplicableRetentionPolicy(ArchiveReference archiveRef, List<RetentionPolicy> activePolicies) {
        Integer departmentId = archiveRef.getDepartment() != null ? archiveRef.getDepartment().getId() : null;
        Integer categoryId = null;

        if (archiveRef.getDocumentDetail() != null &&
                archiveRef.getDocumentDetail().getDocumentHeader() != null &&
                archiveRef.getDocumentDetail().getDocumentHeader().getCategoryMaster() != null) {
            categoryId = archiveRef.getDocumentDetail().getDocumentHeader().getCategoryMaster().getId();
        }

        // Priority 1: Exact match (department + category)
        if (departmentId != null && categoryId != null) {
            for (RetentionPolicy policy : activePolicies) {
                if (policy.getDepartment() != null && policy.getCategory() != null &&
                        policy.getDepartment().getId().equals(departmentId) &&
                        policy.getCategory().getId().equals(categoryId)) {
                    log.debug("Found exact match policy '{}' for document '{}' (Dept: {}, Cat: {})",
                            policy.getName(), archiveRef.getFileName(),
                            policy.getDepartment().getName(), policy.getCategory().getName());
                    return policy;
                }
            }
        }

        // Priority 2: Department only (category must be null in policy)
        if (departmentId != null) {
            for (RetentionPolicy policy : activePolicies) {
                if (policy.getDepartment() != null && policy.getCategory() == null &&
                        policy.getDepartment().getId().equals(departmentId)) {
                    log.debug("Found department-only policy '{}' for document '{}' (Dept: {})",
                            policy.getName(), archiveRef.getFileName(), policy.getDepartment().getName());
                    return policy;
                }
            }
        }

        // Priority 3: Category only (department must be null in policy)
        if (categoryId != null) {
            for (RetentionPolicy policy : activePolicies) {
                if (policy.getCategory() != null && policy.getDepartment() == null &&
                        policy.getCategory().getId().equals(categoryId)) {
                    log.debug("Found category-only policy '{}' for document '{}' (Cat: {})",
                            policy.getName(), archiveRef.getFileName(), policy.getCategory().getName());
                    return policy;
                }
            }
        }

        // Priority 4: Global policies (both department and category are null)
        for (RetentionPolicy policy : activePolicies) {
            if (policy.getDepartment() == null && policy.getCategory() == null) {
                log.debug("Found global policy '{}' for document '{}'",
                        policy.getName(), archiveRef.getFileName());
                return policy;
            }
        }

        // No applicable policy found - this is normal and expected
        log.debug("No applicable retention policy found for document '{}' (Dept: {}, Cat: {})",
                archiveRef.getFileName(),
                departmentId != null ? archiveRef.getDepartment().getName() : "None",
                categoryId != null ? "ID-" + categoryId : "None");
        return null;
    }

    private boolean shouldMoveToSecondaryArchive(ArchiveReference archiveRef, RetentionPolicy policy) {
        if (archiveRef.getRetentionPolicyApplied() != null && archiveRef.getRetentionPolicyApplied()) {
            log.info("Document {} already has retention policy applied, skipping", archiveRef.getFileName());
            return false; // Already processed
        }

        LocalDateTime archiveDate = archiveRef.getArchiveDate();
        if (archiveDate == null) {
            log.warn("Document {} has no archive date, skipping", archiveRef.getFileName());
            return false;
        }

        long daysSinceArchival = ChronoUnit.DAYS.between(archiveDate, LocalDateTime.now());
        boolean shouldMove = daysSinceArchival >= policy.getRetentionPeriodDays();

        log.info("Document {} archived on {} ({} days ago), policy requires {} days. Should move: {}",
                archiveRef.getFileName(), archiveDate, daysSinceArchival, policy.getRetentionPeriodDays(), shouldMove);

        return shouldMove;
    }

    private void logRetentionPolicyResults(Map<String, List<ArchiveReference>> policyResults) {
        if (policyResults.isEmpty()) {
            log.info("No documents were moved to secondary archive");
            return;
        }

        log.info("=== RETENTION POLICY EXECUTION SUMMARY ===");
        for (Map.Entry<String, List<ArchiveReference>> entry : policyResults.entrySet()) {
            String policyName = entry.getKey();
            List<ArchiveReference> movedFiles = entry.getValue();

            log.info("Policy: {} - Moved {} files", policyName, movedFiles.size());
            for (ArchiveReference ref : movedFiles) {
                log.info("  - File: {} (Archive Date: {})",
                        ref.getFileName(), ref.getArchiveDate());
            }
        }
        log.info("=== END SUMMARY ===");
    }

    @Override
    public List<RetentionPolicy> getAllRetentionPolicies() {
        return retentionPolicyRepository.findAll();
    }

    @Override
    public RetentionPolicy updateStatus(Long id, Boolean isActive) {
        RetentionPolicy existingPolicy = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Retention Policy not found with id: " + id));

        existingPolicy.setIsActive(isActive);

        return retentionPolicyRepository.save(existingPolicy);
    }

    // Manual retention check method for UI trigger
    @Transactional
    public Map<String, Object> runManualRetentionCheck() {
        log.info("Starting manual retention policy check");

        Map<String, Object> result = new HashMap<>();
        List<DocumentDetails> processedDocuments = new ArrayList<>();
        Map<String, Object> policyResults = new HashMap<>();
        List<String> errors = new ArrayList<>();
        List<Map<String, Object>> missingDocuments = new ArrayList<>();

        try {
            ArchiveReferenceService archiveReferenceService =
                    applicationContext.getBean(ArchiveReferenceService.class);

            List<ArchiveReference> primaryArchives = findPrimaryArchivesForRetentionCheck();
            List<RetentionPolicy> activePolicies = getAllActiveRetentionPolicies();

            log.info("Found {} documents in PRIMARY archive for manual retention check", primaryArchives.size());
            log.info("Found {} active retention policies", activePolicies.size());

            if (primaryArchives.isEmpty()) {
                result.put("processedCount", 0);
                result.put("policyResults", new HashMap<>());
                result.put("processedDocuments", new ArrayList<>());
                result.put("errors", new ArrayList<>());
                result.put("missingDocuments", new ArrayList<>());
                result.put("success", true);
                result.put("message", "No documents found in PRIMARY archive that are eligible for retention processing");
                return result;
            }

            // Group archives by applicable policies first
            Map<RetentionPolicy, List<ArchiveReference>> policyToArchivesMap = new HashMap<>();
            int documentsWithPolicies = 0;
            int documentsWithoutPolicies = 0;

            for (ArchiveReference archiveRef : primaryArchives) {
                RetentionPolicy applicablePolicy = findApplicableRetentionPolicy(archiveRef, activePolicies);

                if (applicablePolicy != null) {
                    policyToArchivesMap.computeIfAbsent(applicablePolicy, k -> new ArrayList<>()).add(archiveRef);
                    documentsWithPolicies++;
                } else {
                    documentsWithoutPolicies++;
                }
            }

            log.info("Documents with applicable policies: {}, Documents without policies: {}",
                    documentsWithPolicies, documentsWithoutPolicies);

            // Process only documents that have applicable policies
            for (Map.Entry<RetentionPolicy, List<ArchiveReference>> entry : policyToArchivesMap.entrySet()) {
                RetentionPolicy policy = entry.getKey();
                List<ArchiveReference> archives = entry.getValue();

                Map<String, Object> policyResult = new HashMap<>();
                policyResult.put("policyId", policy.getId());
                policyResult.put("policyName", policy.getName());
                policyResult.put("retentionPeriodDays", policy.getRetentionPeriodDays());
                policyResult.put("department", policy.getDepartment() != null ? policy.getDepartment().getName() : "All Departments");
                policyResult.put("category", policy.getCategory() != null ? policy.getCategory().getName() : "All Categories");

                List<Map<String, Object>> movedDocuments = new ArrayList<>();
                List<Map<String, Object>> eligibleButNotMoved = new ArrayList<>();
                List<Map<String, Object>> notEligibleYet = new ArrayList<>();

                for (ArchiveReference archiveRef : archives) {
                    try {
                        if (shouldMoveToSecondaryArchive(archiveRef, policy)) {
                            try {
                                archiveReferenceService.moveToSecondaryArchive(archiveRef);

                                Map<String, Object> docInfo = new HashMap<>();
                                docInfo.put("fileName", archiveRef.getFileName());
                                docInfo.put("archiveDate", archiveRef.getArchiveDate());
                                docInfo.put("daysSinceArchival", java.time.temporal.ChronoUnit.DAYS.between(archiveRef.getArchiveDate(), LocalDateTime.now()));
                                docInfo.put("department", archiveRef.getDepartment() != null ? archiveRef.getDepartment().getName() : "Unknown");
                                docInfo.put("branch", archiveRef.getBranch() != null ? archiveRef.getBranch().getName() : "Unknown");

                                movedDocuments.add(docInfo);

                                if (archiveRef.getDocumentDetail() != null) {
                                    processedDocuments.add(archiveRef.getDocumentDetail());
                                }

                                log.info("Successfully moved document '{}' to secondary archive using policy '{}'",
                                        archiveRef.getFileName(), policy.getName());
                            } catch (Exception moveException) {
                                String error = "Error moving " + archiveRef.getFileName() + " to secondary archive: " + moveException.getMessage();
                                errors.add(error);
                                log.error(error, moveException);

                                if (moveException.getMessage().contains("not found") || moveException.getMessage().contains("does not exist")) {
                                    Map<String, Object> missingDoc = new HashMap<>();
                                    missingDoc.put("path", archiveRef.getArchivePath());
                                    missingDoc.put("fileName", archiveRef.getFileName());
                                    missingDoc.put("policy", policy.getName());
                                    missingDocuments.add(missingDoc);
                                }
                            }
                        } else {
                            // Document has policy but doesn't meet retention criteria yet
                            long daysSinceArchival = java.time.temporal.ChronoUnit.DAYS.between(archiveRef.getArchiveDate(), LocalDateTime.now());

                            Map<String, Object> docInfo = new HashMap<>();
                            docInfo.put("fileName", archiveRef.getFileName());
                            docInfo.put("archiveDate", archiveRef.getArchiveDate());
                            docInfo.put("daysSinceArchival", daysSinceArchival);
                            docInfo.put("daysRemaining", policy.getRetentionPeriodDays() - daysSinceArchival);
                            docInfo.put("department", archiveRef.getDepartment() != null ? archiveRef.getDepartment().getName() : "Unknown");

                            notEligibleYet.add(docInfo);

                            log.info("Document '{}' not eligible yet - {} days since archival, policy requires {} days",
                                    archiveRef.getFileName(), daysSinceArchival, policy.getRetentionPeriodDays());
                        }
                    } catch (Exception e) {
                        String error = "Error processing " + archiveRef.getFileName() + " with policy " + policy.getName() + ": " + e.getMessage();
                        errors.add(error);
                        log.error(error, e);
                    }
                }

                policyResult.put("movedDocuments", movedDocuments);
                policyResult.put("notEligibleYet", notEligibleYet);
                policyResult.put("movedCount", movedDocuments.size());
                policyResult.put("notEligibleCount", notEligibleYet.size());
                policyResult.put("totalDocumentsForPolicy", archives.size());

                policyResults.put(policy.getName(), policyResult);
            }

            result.put("processedCount", processedDocuments.size());
            result.put("policyResults", policyResults);
            result.put("processedDocuments", processedDocuments);
            result.put("errors", errors);
            result.put("missingDocuments", missingDocuments);
            result.put("success", true);
            result.put("documentsWithPolicies", documentsWithPolicies);
            result.put("documentsWithoutPolicies", documentsWithoutPolicies);
            result.put("totalPoliciesApplied", policyToArchivesMap.size());

            log.info("Manual retention check completed - Moved {} documents using {} policies",
                    processedDocuments.size(), policyToArchivesMap.size());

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
}
