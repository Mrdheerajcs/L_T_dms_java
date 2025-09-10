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
                          Integer documentId,
                          String documentName, // kept for compatibility
                          List<DocumentDetailsResponse> documentDetails,
                          HttpServletRequest request) {
        try {
            if (documentDetails != null && !documentDetails.isEmpty()) {
                // 🔁 One row per file detail
                for (DocumentDetailsResponse fileDetail : documentDetails) {
                    DocumentsAuditLogRequest logRequest = new DocumentsAuditLogRequest();
                    logRequest.setFormName(formName);
                    logRequest.setActivity(activity);
                    logRequest.setStatus(status);
                    logRequest.setLoginAt(LocalDateTime.now());
                    logRequest.setIpAddress(IpUtils.getClientIp(request));

                    logRequest.setDocumentId(documentId);
                    logRequest.setDocumentDetailsId(fileDetail.getId());

                    // ✅ Store actual file name
                    logRequest.setDocumentName(fileDetail.getDocName());

                    // ✅ Store employee info
                    if (employee != null) {
                        logRequest.setEmployeeId(employee.getId());

                    }

                    // ✅ JSON details
                    logRequest.setDetailsJson(Map.of(
                            "fileName", fileDetail.getDocName(),
                            "version", fileDetail.getVersion()
                    ));

                    auditLogService.createLog(logRequest);
                }
            } else {
                // fallback → log only document header
                DocumentsAuditLogRequest logRequest = new DocumentsAuditLogRequest();
                logRequest.setFormName(formName);
                logRequest.setActivity(activity);
                logRequest.setStatus(status);
                logRequest.setLoginAt(LocalDateTime.now());
                logRequest.setIpAddress(IpUtils.getClientIp(request));
                logRequest.setDocumentId(documentId);

                // if header name is available, use it
                logRequest.setDocumentName(documentName != null ? documentName : "No File");

                if (employee != null) {
                    logRequest.setEmployeeId(employee.getId());

                }

                logRequest.setDetailsJson(Map.of("info", "No file details"));

                auditLogService.createLog(logRequest);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
