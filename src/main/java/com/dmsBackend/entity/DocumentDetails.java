package com.dmsBackend.entity;

import com.dmsBackend.ArchiveCodes.ArchiveJob;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;

@Entity
@Getter
@Setter
@Table(name = "document_details", indexes = {
        @Index(name = "idx_doc_name", columnList = "docName"),
        @Index(name = "idx_doc_path", columnList = "path"),
        @Index(name = "idx_doc_version", columnList = "version"),
        @Index(name = "idx_doc_archive", columnList = "archive"),
        @Index(name = "idx_doc_header_id", columnList = "document_header_id"),
        @Index(name = "idx_doc_status", columnList = "status"),
        @Index(name = "idx_doc_year", columnList = "year_id")
})
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DocumentDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String docName;

    @Column(nullable = false)
    private String path;

    private String version;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private DocApprovalStatus status = DocApprovalStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_header_id", nullable = false)
    @JsonIgnoreProperties({"documentDetails"})
    private DocumentHeader documentHeader;

    @ManyToOne
    @JoinColumn(name = "year_id", referencedColumnName = "id", nullable = false)
    private YearMaster yearMaster;

    // Audit fields
    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "approved_on")
    private Timestamp approvedOn;

    @Column(name = "approved_by")
    private String approvedBy;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "archive", nullable = false)
    private Boolean archive = false;

    @Column(name = "archive_requestId")
    private Long requestId;

    @Column(name = "archival_status")
    private String archivalStatus;

    @Column(name = "failure_reason")
    private String failureReason;

    @ManyToOne
    @JoinColumn(name = "archive_job_id")
    private ArchiveJob archiveJob;
}
