package com.dmsBackend.ArchiveCodes;


import com.dmsBackend.entity.BranchMaster;
import com.dmsBackend.entity.DepartmentMaster;
import com.dmsBackend.entity.RetentionPolicy;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "archive_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ArchiveJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "retention_policy_id", nullable = false)
    private RetentionPolicy retentionPolicy;

    @Column(nullable = false)
    private String policyType;

    @Column(nullable = false)
    private String archiveName;

    @Column(nullable = false)
    private LocalDateTime fromDate;

    @Column(nullable = false)
    private LocalDateTime toDate;

    @Column(nullable = false)
    private LocalDateTime archiveDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private BranchMaster branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private DepartmentMaster department;

    private String description;

    private LocalDateTime archivedOn;

    @Enumerated(EnumType.STRING)
    private Status status = Status.WAITING;

    //headers
    private Integer totalFiles = 0;
    private Integer archivedFiles = 0;
    private Integer failedFiles = 0;

    //details
    private Integer totalDocuments = 0;
    private Integer archivedDocuments = 0;
    private Integer failedDocuments = 0;

    private String failedReason;


    @Column(nullable = false, updatable = false)
    private LocalDateTime createdOn;

    @PrePersist
    protected void onCreate() {
        if (createdOn == null) {
            createdOn = LocalDateTime.now();
        }
    }

    public enum Status {
        WAITING, IN_PROGRESS, ARCHIVED, FAILED,PARTIAL_SUCCESS
    }
}
