package com.dmsBackend.controller;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.repository.ArchiveReferenceRepository;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.RetentionPolicyService;
import com.dmsBackend.service.Impl.RetentionPolicyServiceImpl;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/retention-policy")
@Slf4j
public class RetentionPolicyController {

    private final RetentionPolicyService retentionPolicyService;
    private final RetentionPolicyServiceImpl retentionPolicyServiceImpl;
    private final ArchiveReferenceRepository archiveReferenceRepository;

    public RetentionPolicyController(RetentionPolicyService retentionPolicyService,
                                     RetentionPolicyServiceImpl retentionPolicyServiceImpl,
                                     ArchiveReferenceRepository archiveReferenceRepository) {
        this.retentionPolicyService = retentionPolicyService;
        this.retentionPolicyServiceImpl = retentionPolicyServiceImpl;
        this.archiveReferenceRepository = archiveReferenceRepository;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RetentionPolicy>> createRetentionPolicy(@RequestBody RetentionPolicy retentionPolicy) {
        try {
            RetentionPolicy createdPolicy = retentionPolicyService.createRetentionPolicy(retentionPolicy);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(createdPolicy, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error creating retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to create retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<RetentionPolicy>> updateRetentionPolicy(
            @PathVariable Long id,
            @RequestBody RetentionPolicy retentionPolicy) {
        try {
            RetentionPolicy updatedPolicy = retentionPolicyService.updateRetentionPolicy(id, retentionPolicy);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(updatedPolicy, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error updating retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to update retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RetentionPolicy>> getRetentionPolicyById(@PathVariable Long id) {
        try {
            RetentionPolicy policy = retentionPolicyService.getRetentionPolicyById(id);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policy, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/findAll")
    public ResponseEntity<ApiResponse<List<RetentionPolicy>>> getAllRetentionPolicies() {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getAllRetentionPolicies();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policies, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving all retention policies: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<RetentionPolicy>>> getAllActiveRetentionPolicies() {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getAllActiveRetentionPolicies();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policies, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving active retention policies: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve active retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/department/{departmentId}")
    public ResponseEntity<ApiResponse<List<RetentionPolicy>>> getRetentionPoliciesByDepartment(@PathVariable Integer departmentId) {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getRetentionPoliciesByDepartment(departmentId);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policies, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policies by department: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/category/{categoryId}")
    public ResponseEntity<ApiResponse<List<RetentionPolicy>>> getRetentionPoliciesByCategory(@PathVariable Integer categoryId) {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getRetentionPoliciesByCategory(categoryId);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policies, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policies by category: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/department/{departmentId}/category/{categoryId}")
    public ResponseEntity<ApiResponse<RetentionPolicy>> getRetentionPolicyByDepartmentAndCategory(
            @PathVariable Integer departmentId,
            @PathVariable Integer categoryId) {
        try {
            RetentionPolicy policy = retentionPolicyService.getRetentionPolicyByDepartmentAndCategory(departmentId, categoryId);
            if (policy != null) {
                return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policy, new TypeReference<>() {}));
            } else {
                return ResponseEntity.status(404).body(
                        ResponseUtils.createNotFoundResponse("No retention policy found for the specified department and category", 404)
                );
            }
        } catch (Exception e) {
            log.error("Error retrieving retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<RetentionPolicy>> deactivateRetentionPolicy(@PathVariable Long id) {
        try {
            RetentionPolicy policy = retentionPolicyService.deactivateRetentionPolicy(id);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(policy, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error deactivating retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to deactivate retention policy: " + e.getMessage(), 500)
            );
        }
    }

    // FIXED: This endpoint now calls the manual retention check method
    @PostMapping("/run-check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> runRetentionPolicyCheck() {
        try {
            log.info("Manual retention check triggered via API");

            // First, log some diagnostic information
            long totalPrimaryArchives = archiveReferenceRepository.countPrimaryArchives();
            log.info("Total PRIMARY archives in system: {}", totalPrimaryArchives);

            List<RetentionPolicy> activePolicies = retentionPolicyService.getAllActiveRetentionPolicies();
            log.info("Active retention policies: {}", activePolicies.size());
            for (RetentionPolicy policy : activePolicies) {
                log.info("Policy: {} (ID: {}), Period: {} days, Department: {}, Category: {}",
                        policy.getName(), policy.getId(), policy.getRetentionPeriodDays(),
                        policy.getDepartment() != null ? policy.getDepartment().getName() : "Any",
                        policy.getCategory() != null ? policy.getCategory().getName() : "Any");
            }

            // Now run the check
            Map<String, Object> result = retentionPolicyServiceImpl.runManualRetentionCheck();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(result, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error running retention policy check: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to run retention policy check: " + e.getMessage(), 500)
            );
        }
    }

    @PutMapping("/updatestatus/{id}")
    public ResponseEntity<ApiResponse<RetentionPolicy>> updateRetentionPolicyStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Object> statusUpdate) {
        try {
            Boolean isActive = (Boolean) statusUpdate.get("isActive");
            log.info("Updating status for retention policy ID: {} to status: {}", id, isActive);
            RetentionPolicy updatedPolicy = retentionPolicyService.updateStatus(id, isActive);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(updatedPolicy, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error updating retention policy status: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to update retention policy status: " + e.getMessage(), 500)
            );
        }
    }
}
