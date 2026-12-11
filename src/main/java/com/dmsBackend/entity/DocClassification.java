package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** A label that one employee created (private to that employee). */
@Entity
@Table(name = "doc_classification")
@Getter
@Setter
public class DocClassification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Column(name = "color", nullable = false, length = 9)
    private String color;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    /** 🆕 soft delete: true = in use, false = "deleted" (the row stays in the database) */
    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    /** 🆕 when it was soft-deleted (null while active) */
    @Column(name = "deleted_on")
    private LocalDateTime deletedOn;
}