package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.DocumentsAuditLog;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.DocumentsAuditLogRepository;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.DocumentsAuditLogRequest;
import com.dmsBackend.service.DocumentsAuditLogService;
import com.dmsBackend.utils.CurrentUser;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class DocumentsAuditLogServiceImpl implements DocumentsAuditLogService {

    private static final Logger log = LoggerFactory.getLogger(DocumentsAuditLogServiceImpl.class);

    @Autowired
    DocumentsAuditLogRepository documentsAuditLogRpository;

    @Autowired
    @Lazy
    CurrentUser currentUser;

    // ===== Role names from application.properties =====
    @Value("${dms.roles.system-admin}")
    private String systemAdminRole;

    @Value("${dms.roles.branch-admin}")
    private String branchAdminRole;

    @Value("${dms.roles.department-admin}")
    private String departmentAdminRole;

    @Value("${dms.roles.user}")
    private String userRole;

    @Override
    public List<DocumentsAuditLog> findAllDocumentsAuditLog() {
        return documentsAuditLogRpository.findAll();
    }

    @Override
    public ApiResponse<DocumentsAuditLog> createLog(DocumentsAuditLogRequest request) {
        try {
            Employee employee = currentUser.getCurrentEmployeeOrThrow();

            DocumentsAuditLog documentsAuditLog = new DocumentsAuditLog();
            documentsAuditLog.setEmployeeId(employee.getId());
            documentsAuditLog.setEmployeeName(employee.getName());
            documentsAuditLog.setFormName(request.getFormName());
            documentsAuditLog.setActivity(request.getActivity());
            documentsAuditLog.setDocumentId(request.getDocumentId());
            documentsAuditLog.setDocumentName(request.getDocumentName());
            documentsAuditLog.setDocumentDetailsId(request.getDocumentDetailsId());
            documentsAuditLog.setBranchId(employee.getBranch() != null ? employee.getBranch().getId() : null);
            documentsAuditLog.setDepartmentId(employee.getDepartment() != null ? employee.getDepartment().getId() : null);
            documentsAuditLog.setStatus(request.getStatus());
            documentsAuditLog.setLoginAt(request.getLoginAt());
            documentsAuditLog.setCreatedAt(LocalDateTime.now());
            documentsAuditLog.setIpAddress(request.getIpAddress());
            documentsAuditLog.setUniqueId(request.getUniqueId());

            if (request.getDetailsJson() != null) {
                documentsAuditLog.setDetailsJson(request.getDetailsJson());
            }

            return ResponseUtils.createSuccessResponse(
                    documentsAuditLogRpository.save(documentsAuditLog),
                    new TypeReference<>() {}
            );
        } catch (Exception e) {
            return ResponseUtils.createFailureResponse(
                    null, new TypeReference<>() {},
                    e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR.value()
            );
        }
    }

    @Override
    public ApiResponse<List<DocumentsAuditLog>> getLogsBetweenDates(LocalDateTime start, LocalDateTime end) {
        List<DocumentsAuditLog> logs = documentsAuditLogRpository.findByCreatedAtBetween(start, end);

        if (logs.isEmpty()) {
            return ResponseUtils.createNotFoundResponse(
                    "No logs found between " + start.toLocalDate() + " and " + end.toLocalDate(),
                    HttpStatus.NOT_FOUND.value()
            );
        }
        return ResponseUtils.createSuccessResponse(
                logs,
                new TypeReference<List<DocumentsAuditLog>>() {}
        );
    }

    @Override
    public List<DocumentsAuditLog> findByDocumentId(Integer documentId) {
        return documentsAuditLogRpository
                .findByDocumentIdOrderByCreatedAtDesc(documentId)
                .stream()
                .filter(l -> {
                    String a = l.getActivity() == null ? "" : l.getActivity();
                    return !a.equalsIgnoreCase("View") && !a.equalsIgnoreCase("Download");
                })
                .toList();
    }

    // Filters logs based on the current user's role (role names come from application.properties)
    @Override
    public List<DocumentsAuditLog> filterLogsByRole(List<DocumentsAuditLog> logs) {
        try {
            Employee currentEmployee = currentUser.getCurrentEmployeeOrThrow();
            String roleName = currentEmployee.getRole().getRole() != null
                    ? currentEmployee.getRole().getRole()
                    : userRole;

            if (systemAdminRole.equalsIgnoreCase(roleName)) {
                // Admin sees everything
                return logs;

            } else if (branchAdminRole.equalsIgnoreCase(roleName)) {
                // Branch Admin sees logs of their branch
                Integer userBranchId = currentEmployee.getBranch() != null
                        ? currentEmployee.getBranch().getId() : null;
                return logs.stream()
                        .filter(l -> l.getBranchId() != null && l.getBranchId().equals(userBranchId))
                        .collect(Collectors.toList());

            } else if (departmentAdminRole.equalsIgnoreCase(roleName)) {
                // Department Admin sees logs of their department
                Integer userDeptId = currentEmployee.getDepartment() != null
                        ? currentEmployee.getDepartment().getId() : null;
                return logs.stream()
                        .filter(l -> l.getDepartmentId() != null && l.getDepartmentId().equals(userDeptId))
                        .collect(Collectors.toList());

            } else {
                // Normal user sees only their own actions
                Integer userId = currentEmployee.getId();
                return logs.stream()
                        .filter(l -> l.getEmployeeId() != null && l.getEmployeeId().equals(userId))
                        .collect(Collectors.toList());
            }
        } catch (Exception e) {
            log.warn("filterLogsByRole failed, returning empty list: {}", e.getMessage());
            return List.of();
        }
    }
}