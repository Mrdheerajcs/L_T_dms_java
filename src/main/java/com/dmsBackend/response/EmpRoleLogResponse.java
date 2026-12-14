package com.dmsBackend.response;

import lombok.Data;
import java.sql.Timestamp;

@Data
public class EmpRoleLogResponse {
    private Long id;
    private Integer empId;
    private Integer roleId;
    private String roleName;
    private boolean isTemporary;
    private Timestamp assignedAt;
    private Timestamp expiresAt;
    private Timestamp removedAt;
    private Integer assignedBy;
    private Integer removedBy;
    private String removalReason;
}