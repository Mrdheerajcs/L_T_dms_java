package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** "This label is on this record." */
@Entity
@Table(name = "doc_classification_link")
@Getter
@Setter
public class DocClassificationLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "classification_id", nullable = false)
    private Long classificationId;

    @Column(name = "header_id", nullable = false)
    private Integer headerId;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    /** 🆕 soft delete: true = in use, false = "deleted" (the row stays in the database) */
    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    /** 🆕 when it was soft-deleted (null while active) */
    @Column(name = "deleted_on")
    private LocalDateTime deletedOn;
}