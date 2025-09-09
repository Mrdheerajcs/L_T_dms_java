package com.dmsBackend.response;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
public class DocumentsAuditLogRequest {
    private String formName;
    private String activity;
    private Integer documentId;
    private String documentName;
    private Integer documentDetailsId;
    private String ipAddress;
    private String status;
    private Object detailsJson;
    private LocalDateTime loginAt;
}
