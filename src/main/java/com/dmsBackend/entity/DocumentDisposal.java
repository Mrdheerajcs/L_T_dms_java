package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One row per document that entered the disposal process.
 * Status: WAITING (technical start state), ELIGIBLE (retention over, waiting for admin),
 * REJECTED (admin decided to keep it), DISPOSED (files moved to the disposal bin, later deleted for good).
 * Legal hold is NOT stored here any more: it comes from your existing document_legal_holds table.
 */
@Entity
@Table(name = "document_disposal")
@Getter
@Setter
public class DocumentDisposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "document_header_id", nullable = false, unique = true)
    private Integer documentHeaderId;

    @Column(name = "file_no")
    private String fileNo;

    @Column(name = "title")
    private String title;

    @Column(name = "category_id")
    private Integer categoryId;

    @Column(name = "category_name")
    private String categoryName;

    @Column(name = "branch_id")
    private Integer branchId;

    @Column(name = "branch_name")
    private String branchName;

    @Column(name = "department_name")
    private String departmentName;

    @Column(name = "rule_id")
    private Integer ruleId;

    @Column(name = "retain_years")
    private Integer retainYears;

    @Column(name = "base_date")
    private LocalDateTime baseDate;

    @Column(name = "eligible_on")
    private LocalDateTime eligibleOn;

    @Column(name = "status", nullable = false, length = 15)
    private String status;

    @Column(name = "decision_by", length = 100)
    private String decisionBy;

    @Column(name = "decision_on")
    private LocalDateTime decisionOn;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "files_total")
    private Integer filesTotal;

    @Column(name = "files_removed")
    private Integer filesRemoved;

    @Column(name = "files_missing")
    private Integer filesMissing;

    @Column(name = "tape_files")
    private Integer tapeFiles;

    @Column(name = "tape_note", length = 2000)
    private String tapeNote;

    /** Day when the files in the bin are deleted for good. */
    @Column(name = "purge_on")
    private LocalDateTime purgeOn;

    /** Filled when the files were really deleted. */
    @Column(name = "purged_on")
    private LocalDateTime purgedOn;

    @Column(name = "created_on")
    private LocalDateTime createdOn;
}
