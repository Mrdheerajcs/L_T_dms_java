package com.dmsBackend.utils;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.response.DocumentDetailsResponse;
import com.dmsBackend.response.DocumentsAuditLogRequest;
import com.dmsBackend.service.DocumentsAuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AuditLogUtil {

    private final DocumentsAuditLogService auditLogService;

    public void logAction(Employee employee,
                          String formName,
                          String activity,
                          String status,
                          Integer entityId,
                          String entityName,
                          Map<String, Object> details,
                          HttpServletRequest request) {
        try {
            DocumentsAuditLogRequest logRequest = new DocumentsAuditLogRequest();
            logRequest.setFormName(formName);
            logRequest.setActivity(activity);
            logRequest.setStatus(status);
            logRequest.setLoginAt(LocalDateTime.now());
            logRequest.setIpAddress(IpUtils.getClientIp(request));

            logRequest.setDocumentId(entityId);       // reuse documentId column
            logRequest.setDocumentName(entityName);   // reuse documentName column

            if (employee != null) {
                logRequest.setEmployeeId(employee.getId());
            }

            logRequest.setDetailsJson(details != null ? details : Map.of("info", "No extra details"));

            auditLogService.createLog(logRequest);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
