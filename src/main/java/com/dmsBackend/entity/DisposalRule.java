package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** "Documents of this category can be disposed after N months (year + month) from approval." */
@Entity
@Table(name = "disposal_rule")
@Getter
@Setter
public class DisposalRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "category_id", nullable = false)
    private Integer categoryId;

    /** null = all branches */
    @Column(name = "branch_id")
    private Integer branchId;

    /** null = all departments */
    @Column(name = "department_id")
    private Integer departmentId;

    /** kept for backward compatibility; retainMonths is authoritative */
    @Column(name = "retain_years", nullable = false)
    private Integer retainYears;

    /** total keeping period in months (1 .. 1200) */
    @Column(name = "retain_months", nullable = false)
    private Integer retainMonths = 12;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_on")
    private LocalDateTime createdOn;

    @Column(name = "updated_on")
    private LocalDateTime updatedOn;
}