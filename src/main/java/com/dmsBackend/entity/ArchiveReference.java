package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;



@Entity
@Table(name = "archive_reference")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArchiveReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name")
    private String name;

    @Column(name = "original_path", nullable = false)
    private String originalPath;

    @Column(name = "archive_path", nullable = false)
    private String archivePath;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "archive_date")
    private LocalDateTime archiveDate;

    @Column(name = "storage_type", nullable = false)
    private String storageType; // PRIMARY, SECONDARY

    // New fields for two-tier archival
    @Column(name = "secondary_archive_path")
    private String secondaryArchivePath;

    @Column(name = "moved_to_secondary_date")
    private LocalDateTime movedToSecondaryDate;

    @Column(name = "retention_policy_applied")
    private Boolean retentionPolicyApplied = false;

    @Column(name = "retention_policy_id")
    private Long retentionPolicyId;

    @ManyToOne
    @JoinColumn(name = "document_detail_id")
    private DocumentDetails documentDetail;

    @ManyToOne
    @JoinColumn(name = "branch_id")
    private BranchMaster branch;

    @ManyToOne
    @JoinColumn(name = "department_id")
    private DepartmentMaster department;

    @Column(name = "last_accessed")
    private LocalDateTime lastAccessed;

    @Column(name = "complete_dt")
    private  LocalDateTime arCompleted;

    @Column(name = "access_count")
    private Integer accessCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private ArchiveStatus status = ArchiveStatus.SCHEDULING;

    // Helper methods
    public boolean isPrimaryStorage() {
        return "PRIMARY".equals(this.storageType);
    }

    public boolean isSecondaryStorage() {
        return "SECONDARY".equals(this.storageType);
    }

    public enum ArchiveStatus {
        SCHEDULING,
        ARCHIVED,
        FAILED
    }

}
