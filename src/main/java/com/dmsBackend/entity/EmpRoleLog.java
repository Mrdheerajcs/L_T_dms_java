package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.sql.Timestamp;

@Entity
@Table(name = "emp_role_log")
@Data
public class EmpRoleLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "emp_id", nullable = false)
    private Integer empId;

    @Column(name = "role_id", nullable = false)
    private Integer roleId;

    @Column(name = "is_temporary")
    private boolean isTemporary = false;

    @Column(name = "assigned_at")
    private Timestamp assignedAt;

    @Column(name = "expires_at")
    private Timestamp expiresAt;

    @Column(name = "removed_at")
    private Timestamp removedAt;

    @Column(name = "assigned_by")
    private Integer assignedBy;

    @Column(name = "removed_by")
    private Integer removedBy;

    @Column(name = "removal_reason")
    private String removalReason;
}