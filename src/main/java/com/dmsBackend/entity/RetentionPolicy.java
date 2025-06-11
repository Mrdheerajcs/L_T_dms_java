package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "retention_policies")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RetentionPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Removed name field - policyType is now the primary identifier
    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private Integer retentionPeriodDays;

    // New fields for enhanced retention period
    @Column(name = "retention_period_value")
    private Integer retentionPeriodValue;

    @Column(name = "retention_period_unit")
    @Enumerated(EnumType.STRING)
    private TimeUnit retentionPeriodUnit;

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

    public enum TimeUnit {
        MINUTES,
        HOURS,
        DAYS,
        MONTHS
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
}