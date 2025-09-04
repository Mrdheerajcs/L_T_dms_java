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
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Table(name = "document_header", indexes = {
        @Index(name = "idx_file_no", columnList = "file_no"),
        @Index(name = "idx_title", columnList = "title"),
        @Index(name = "idx_subject", columnList = "subject"),
        @Index(name = "idx_category_id", columnList = "category_id"),
        @Index(name = "idx_year_id", columnList = "year_id"),
        @Index(name = "idx_employee_id", columnList = "employee_id"),
        @Index(name = "idx_archive", columnList = "archive"),
        @Index(name = "idx_approval_status", columnList = "approval_status")
})
public class DocumentHeader {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String title;

    @Column(name = "file_no", nullable = false)
    private String fileNo; // Make sure this is not nullable

    @Column(nullable = false)
    private String subject;

    @ManyToOne
    @JoinColumn(name = "category_id", referencedColumnName = "id")
    private CategoryMaster categoryMaster;

    @ManyToOne
    @JoinColumn(name = "year_id", referencedColumnName = "id")
    private YearMaster yearMaster;

    @ManyToOne
    @JoinColumn(name = "employee_id", referencedColumnName = "id", nullable = false)
    private Employee employee;

    @ManyToOne     // New ADd for Admin
    @JoinColumn(name = "approval_status_by_id", referencedColumnName = "id", nullable = true)
    private Employee employeeBy;

    @OneToMany(mappedBy = "documentHeader", fetch = FetchType.EAGER)
    @JsonIgnoreProperties("documentHeader")  // Ignore back reference to prevent infinite loop
    private List<DocumentDetails> documentDetails;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "archive", nullable = false)
    private boolean archive = false;

    @Column(name = "approval_status_on" , nullable = true)  //New Add for Admin
    private Timestamp approvalStatusOn;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "archive_requestId")
    private Long requestId;

    @ManyToOne
    @JoinColumn(name = "archive_job_id") // foreign key in document_header table
    private ArchiveJob archiveJob;

    @Enumerated(EnumType.STRING)  // Use STRING for better readability in the database
    @Column(name = "approval_status", nullable = false)
    private DocApprovalStatus approvalStatus;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "qr_path")
    private String qrPath;
}
