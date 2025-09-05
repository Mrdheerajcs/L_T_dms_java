package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Map;

@Entity
@Getter
@Setter
@Table(name = "audit_log", indexes = {
        @Index(name = "idx_branch_id", columnList = "branch_id"),
        @Index(name = "idx_department_id", columnList = "department_id"),
        @Index(name = "idx_employee_id", columnList = "employee_id"),
        @Index(name = "idx_document_id", columnList = "document_id"),
        @Index(name = "idx_document_details_id", columnList = "document_details_id"),
        @Index(name = "idx_created_at", columnList = "created_at")
})
public class DocumentsAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long logId;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "employee_name", length = 100)
    private String employeeName;

    @Column(name = "form_name", nullable = false, length = 100)
    private String formName;

    @Column(name = "activity", nullable = false, length = 100)
    private String activity;

    @Column(name = "document_id")
    private Integer documentId;

    @Column(name = "document_name", length = 255)
    private String documentName;

    @Column(name = "document_details_id")
    private Integer documentDetailsId;

    @Column(name = "branch_id")
    private Integer branchId;

    @Column(name = "department_id")
    private Integer departmentId;

    @Column(name = "ip_address", length = 50)
    private String ipAddress;

    @Column(name = "status", length = 20)
    private String status; // Success / Failure

    @Column(name = "details", columnDefinition = "json")
    @Convert(converter = com.dmsBackend.utils.JsonConverter.class)
    private Map<String, Object> details;

    @Column(name = "created_at", updatable = false, insertable = false,
            columnDefinition = "TIMESTAMP DEFAULT CURRENT_TIMESTAMP")
    private LocalDateTime createdAt;

    @Column(name = "login_at")
    private LocalDateTime loginAt;
}
