package com.dmsBackend.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Set;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ArchiveRequestDTO {
    private Integer branchId;
    private Integer departmentId;
    private Timestamp fromDate;
    private Timestamp toDate;
    private String userRole;

    private Set<String> fileTypes;



    // Add method to check if this is an "all data" request
    public boolean isAllDataRequest() {
        return branchId == null && departmentId == null;
    }
}