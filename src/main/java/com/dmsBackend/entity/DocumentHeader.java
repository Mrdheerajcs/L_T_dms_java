package com.dmsBackend.entity;

import com.dmsBackend.ArchiveCodes.ArchiveJob;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;
import java.util.List;

@Entity
@Getter
@Setter
@Table(name = "document_header", indexes = {
        @Index(name = "idx_file_no", columnList = "file_no"),
        @Index(name = "idx_title", columnList = "title"),
        @Index(name = "idx_subject", columnList = "subject"),
        @Index(name = "idx_category_id", columnList = "category_id"),
        @Index(name = "idx_doc_employee_id", columnList = "employee_id"),
        @Index(name = "idx_archive", columnList = "archive"),
        @Index(name = "idx_approval_status", columnList = "approval_status")
})
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DocumentHeader {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String title;

    @Column(name = "file_no", nullable = false)
    private String fileNo;

    @Column(nullable = false)
    private String subject;

    @ManyToOne
    @JoinColumn(name = "category_id", referencedColumnName = "id")
    private CategoryMaster categoryMaster;

    @ManyToOne
    @JoinColumn(name = "employee_id", referencedColumnName = "id", nullable = false)
    private Employee employee;

    @OneToMany(mappedBy = "documentHeader", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @JsonIgnoreProperties("documentHeader")
    private List<DocumentDetails> documentDetails;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false)
    private DocApprovalStatus approvalStatus = DocApprovalStatus.PENDING;

    @Column(name = "approval_status_on")
    private Timestamp approvalStatusOn;

    @Column(name = "approval_status_by")
    private String approvalStatusBy;

    // Audit fields
    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "archive", nullable = false)
    private boolean archive = false;

    @Column(name = "qr_path")
    private String qrPath;

    @Column(name = "archive_requestId")
    private Long requestId;

    @ManyToOne
    @JoinColumn(name = "archive_job_id") // foreign key in document_header table
    private ArchiveJob archiveJob;

    @Column(name = "is_active", nullable = false)
    private boolean active;

}
