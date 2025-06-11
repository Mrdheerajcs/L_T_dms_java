package com.dmsBackend.response;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.sql.Timestamp;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArchiveRequestDTO {
    private Integer branchId;
    private Integer departmentId;
    private Timestamp fromDate;
    private Timestamp toDate;
    private String userRole;
    private Set<String> fileTypes;
    private boolean includeAllFiles = true;
    private boolean allDataRequest = false;

    // Constructor for backward compatibility
    public ArchiveRequestDTO(Integer branchId, Integer departmentId, Timestamp fromDate,
                             Timestamp toDate, String userRole, Set<String> fileTypes) {
        this.branchId = branchId;
        this.departmentId = departmentId;
        this.fromDate = fromDate;
        this.toDate = toDate;
        this.userRole = userRole;
        this.fileTypes = fileTypes;
        this.includeAllFiles = true;
        this.allDataRequest = false;
    }

    public boolean isAllDataRequest() {
        return allDataRequest || (branchId == null && departmentId == null);
    }
}
