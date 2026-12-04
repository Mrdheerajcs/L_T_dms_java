package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;

/**
 * One row = one search remembered for one employee.
 *   kind = SAVED    -> the user saved it with a name
 *   kind = HISTORY  -> automatic "recent search" (last 10 are kept)
 */
@Entity
@Getter
@Setter
@Table(name = "saved_search")
public class SavedSearch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "kind", nullable = false, length = 10)
    private String kind;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "search_type", nullable = false, length = 10)
    private String searchType;          // SIMPLE | ADVANCED

    @Column(name = "criteria_json", nullable = false, length = 8000)
    private String criteriaJson;

    @Column(name = "created_on", nullable = false)
    private Timestamp createdOn;
}
