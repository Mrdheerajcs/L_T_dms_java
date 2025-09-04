package com.dmsBackend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(
        name = "retention_policies",
        indexes = {
                @Index(name = "idx_retention_department", columnList = "department_id"),
                @Index(name = "idx_retention_branch", columnList = "branch_id"),
                @Index(name = "idx_retention_category", columnList = "category_id"),
                @Index(name = "idx_retention_archivename", columnList = "archiveName"),
                @Index(name = "idx_retention_isactive", columnList = "isActive"),
                @Index(name = "idx_retention_policytype", columnList = "policyType"),
                @Index(name = "idx_retention_date", columnList = "retention_date")
        }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class RetentionPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 1000)
    private String description;

    @Column(name = "archive_from_dt")
    private LocalDateTime fromdate;

    @Column(name = "archive_to_dt")
    private LocalDateTime todate;

    @Column(name = "retention_date")
    private LocalDate retentionDate;

    @Column(name = "retention_time")
    private LocalTime retentionTime;

    @Column(nullable = false)
    private String archiveName;

    @Column(nullable = false)
    private Boolean isActive = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PolicyType policyType = PolicyType.FILE_RETENTION;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private DepartmentMaster department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private BranchMaster branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private CategoryMaster category;

    @Column(name = "created_on")
    private LocalDateTime createdOn;

    @Column(name = "updated_on")
    private LocalDateTime updatedOn;

    public enum PolicyType {
        FILE_RETENTION,
        DATA_RETENTION
    }

    @PrePersist
    protected void onCreate() {
        createdOn = LocalDateTime.now();
        updatedOn = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedOn = LocalDateTime.now();
    }

    public LocalDateTime getRetentionDateTime() {
        if (retentionDate == null || retentionTime == null) {
            return null;
        }
        return LocalDateTime.of(retentionDate, retentionTime);
    }
}