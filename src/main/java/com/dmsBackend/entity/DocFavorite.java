package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** One star: this employee marked this record as a favorite. */
@Entity
@Table(name = "doc_favorite")
@Getter
@Setter
public class DocFavorite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "header_id", nullable = false)
    private Integer headerId;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "deleted_on")
    private LocalDateTime deletedOn;
}