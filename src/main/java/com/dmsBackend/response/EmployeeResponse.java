package com.dmsBackend.response;

import lombok.Data;
import java.sql.Timestamp;

@Data
public class EmployeeResponse {
    private Integer id;
    private String name;
    private String branchName;
    private String departmentName;
    private String roleName;
    private String status; // true: "active" or false: "inactive"
    private Timestamp createDate;
    private String mobile;
    private String email;
}
