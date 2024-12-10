package com.dmsBackend.response;

import java.sql.Timestamp;
import java.util.List;

public class EmployeeRoleResponse {

    private Integer employeeId;
    private String employeeName;
    private String branchName;
    private String departmentName;
    private String employeeRole; // Single role name
    private List<String> roleNamesList; // List of role names
    private String status;
    private Timestamp createdOn;
    private String mobile;
    private String email;

    // Constructor matching the parameters from your service method
    public EmployeeRoleResponse(Integer employeeId, String employeeName, String branchName,
                                String departmentName, String employeeRole, List<String> roleNamesList,
                                String status, Timestamp createdOn, String mobile, String email) {
        this.employeeId = employeeId;
        this.employeeName = employeeName;
        this.branchName = branchName;
        this.departmentName = departmentName;
        this.employeeRole = employeeRole;
        this.roleNamesList = roleNamesList;
        this.status = status;
        this.createdOn = createdOn;
        this.mobile = mobile;
        this.email = email;
    }

    // Getters and setters (use Lombok annotations or manually if not using Lombok)
    public Integer getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Integer employeeId) {
        this.employeeId = employeeId;
    }

    public String getEmployeeName() {
        return employeeName;
    }

    public void setEmployeeName(String employeeName) {
        this.employeeName = employeeName;
    }

    public String getBranchName() {
        return branchName;
    }

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public String getEmployeeRole() {
        return employeeRole;
    }

    public void setEmployeeRole(String employeeRole) {
        this.employeeRole = employeeRole;
    }

    public List<String> getRoleNamesList() {
        return roleNamesList;
    }

    public void setRoleNamesList(List<String> roleNamesList) {
        this.roleNamesList = roleNamesList;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Timestamp getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Timestamp createdOn) {
        this.createdOn = createdOn;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
