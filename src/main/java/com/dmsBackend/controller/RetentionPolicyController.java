package com.dmsBackend.controller;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.ArchiveReferenceRepository;
import com.dmsBackend.repository.BranchMasterRepository;
import com.dmsBackend.repository.DepartmentMasterRepository;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.NewRetentionPolicyRequest;
import com.dmsBackend.response.RetentionPolicyDTO;
import com.dmsBackend.response.RetentionPolicyRequest;
import com.dmsBackend.service.RetentionPolicyService;
import com.dmsBackend.service.Impl.RetentionPolicyServiceImpl;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/retention-policy")
@Slf4j
public class RetentionPolicyController {

    private final RetentionPolicyService retentionPolicyService;
    private final RetentionPolicyServiceImpl retentionPolicyServiceImpl;
    private final ArchiveReferenceRepository archiveReferenceRepository;
    private final BranchMasterRepository branchMasterRepository;
    private final DepartmentMasterRepository departmentMasterRepository;

    public RetentionPolicyController(RetentionPolicyService retentionPolicyService,
                                     RetentionPolicyServiceImpl retentionPolicyServiceImpl,
                                     ArchiveReferenceRepository archiveReferenceRepository,
                                     BranchMasterRepository branchMasterRepository,
                                     DepartmentMasterRepository departmentMasterRepository) {
        this.retentionPolicyService = retentionPolicyService;
        this.retentionPolicyServiceImpl = retentionPolicyServiceImpl;
        this.archiveReferenceRepository = archiveReferenceRepository;
        this.branchMasterRepository = branchMasterRepository;
        this.departmentMasterRepository = departmentMasterRepository;
    }

    @PostMapping
    public ResponseEntity<?> createPolicy(@RequestBody RetentionPolicyRequest request) {
        RetentionPolicy saved = retentionPolicyService.createPolicy(request);
        RetentionPolicyDTO response = toResponse(saved);
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
    }

    @PostMapping("/createNew")
    public ResponseEntity<?> createNewPolicy(@RequestBody NewRetentionPolicyRequest newRequest) {
        RetentionPolicy saved = retentionPolicyService.NewCreatePolicy(newRequest);
        RetentionPolicyDTO response = toResponse(saved);
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
    }

    @PutMapping("/updateNewPolicy/{id}")
    public ResponseEntity<RetentionPolicy> updatePolicy(
            @PathVariable Long id,
            @RequestBody NewRetentionPolicyRequest req) {
        RetentionPolicy updatedPolicy = retentionPolicyService.updateNewPolicy(id, req);
        return ResponseEntity.ok(updatedPolicy);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updatePolicy(@PathVariable Long id, @RequestBody RetentionPolicyRequest request) {
        RetentionPolicy updated = retentionPolicyService.updatePolicy(id, request);
        RetentionPolicyDTO response = toResponse(updated);
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RetentionPolicyDTO>> getRetentionPolicyById(@PathVariable Long id) {
        try {
            RetentionPolicy policy = retentionPolicyService.getRetentionPolicyById(id);
            RetentionPolicyDTO response = toResponse(policy);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/findAll")
    public ResponseEntity<?> getAllPolicies() {
        List<RetentionPolicy> policies = retentionPolicyService.findAll();
        List<RetentionPolicyDTO> responseList = policies.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseList, new TypeReference<>() {}));
    }

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<RetentionPolicyDTO>>> getAllActiveRetentionPolicies() {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getAllActiveRetentionPolicies();
            List<RetentionPolicyDTO> responseList = policies.stream().map(this::toResponse).toList();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseList, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving active retention policies: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve active retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/department/{departmentId}")
    public ResponseEntity<ApiResponse<List<RetentionPolicyDTO>>> getRetentionPoliciesByDepartment(@PathVariable Integer departmentId) {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getRetentionPoliciesByDepartment(departmentId);
            List<RetentionPolicyDTO> responseList = policies.stream().map(this::toResponse).toList();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseList, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policies by department: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/category/{categoryId}")
    public ResponseEntity<ApiResponse<List<RetentionPolicyDTO>>> getRetentionPoliciesByCategory(@PathVariable Integer categoryId) {
        try {
            List<RetentionPolicy> policies = retentionPolicyService.getRetentionPoliciesByCategory(categoryId);
            List<RetentionPolicyDTO> responseList = policies.stream().map(this::toResponse).toList();
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseList, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error retrieving retention policies by category: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to retrieve retention policies: " + e.getMessage(), 500)
            );
        }
    }

    @GetMapping("/department/{departmentId}/category/{categoryId}")
    public ResponseEntity<ApiResponse<RetentionPolicyDTO>> getRetentionPolicyByDepartmentAndCategory(
            @PathVariable Integer departmentId,
            @PathVariable Integer categoryId) {
        try {
            RetentionPolicy policy = retentionPolicyService.getRetentionPolicyByDepartmentAndCategory(departmentId, categoryId);
            if (policy != null) {
                RetentionPolicyDTO response = toResponse(policy);
                return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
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
    public ResponseEntity<ApiResponse<RetentionPolicyDTO>> deactivateRetentionPolicy(@PathVariable Long id) {
        try {
            RetentionPolicy policy = retentionPolicyService.deactivateRetentionPolicy(id);
            RetentionPolicyDTO response = toResponse(policy);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(response, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error deactivating retention policy: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to deactivate retention policy: " + e.getMessage(), 500)
            );
        }
    }

    @PostMapping("/run-check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> runRetentionPolicyCheck() {
        try {
            log.info("Manual retention check triggered via API");
            Map<String, Object> result = retentionPolicyServiceImpl.runManualRetentionCheck();

            // Add additional information for the frontend
            result.put("manualTrigger", true);
            result.put("timestamp", System.currentTimeMillis());

            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(result, new TypeReference<Map<String, Object>>() {}));
        } catch (Exception e) {
            log.error("Error running retention policy check: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                    ResponseUtils.createFailureResponse(null, new TypeReference<Map<String, Object>>() {},
                            "Failed to run retention policy check: " + e.getMessage(), 500)
            );
        }
    }


    @PutMapping("/updatestatus/{id}")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        try {
            Boolean isActive = (Boolean) request.get("isActive");
            retentionPolicyService.updateStatus(id, isActive);
            return ResponseEntity.ok("Status updated successfully");
        } catch (Exception e) {
            log.error("Error updating policy status: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Failed to update status");
        }
    }





    // Helper method to sanitize document maps for JSON serialization
    private void sanitizeDocumentMap(Map<String, Object> docMap) {
        // Convert any Hibernate entities to simple values
        if (docMap.get("archiveDate") instanceof LocalDateTime) {
            docMap.put("archiveDate", docMap.get("archiveDate").toString());
        }
        if (docMap.get("uploadDate") instanceof java.sql.Timestamp) {
            docMap.put("uploadDate", docMap.get("uploadDate").toString());
        }
    }

    // Converts entity to response DTO
    private RetentionPolicyDTO toResponse(RetentionPolicy policy) {
        RetentionPolicyDTO res = new RetentionPolicyDTO();
        res.setId(policy.getId());
        res.setDescription(policy.getDescription());
        res.setIsActive(policy.getIsActive());
        res.setPolicyType(policy.getPolicyType());
        res.setRetentionDate(policy.getRetentionDate());
        res.setRetentionTime(policy.getRetentionTime());
        res.setFromdate(policy.getFromdate());
        res.setTodate(policy.getTodate());
        res.setCreatedOn(policy.getCreatedOn());
        res.setUpdatedOn(policy.getUpdatedOn());

        res.setBranchId(policy.getBranch() != null ? policy.getBranch().getId() : null);
        res.setDepartmentId(policy.getDepartment() != null ? policy.getDepartment().getId() : null);

        // Add names for display purposes
//        res.setBranchName(policy.getBranch() != null ? policy.getBranch().getName() : null);
//        res.setDepartmentName(policy.getDepartment() != null ? policy.getDepartment().getName() : null);

        return res;
    }

    // DTO for status update
    @Data
    public static class StatusUpdateRequest {
        private Boolean isActive;
    }
}