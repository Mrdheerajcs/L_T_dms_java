package com.dmsBackend.response;

import com.dmsBackend.entity.EmployeeRole;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;
import java.util.List;
import java.util.stream.Collectors;

@Getter
@Setter
public class AllEmployeeRoleResponse {
    private Integer employeeId;
    private String name;
    private String branchName;
    private String departmentName;
    private String roleName;

    // DTO specifically for EmployeeRole to control serialization
    @Getter
    @Setter
    public static class EmployeeRoleDTO {
        private Integer id;
        private Integer empId;
        private Integer roleId;
        private boolean isActive;
        private Integer updatedById;
        private Integer createdById;
        private Timestamp createdOn;
        private Timestamp updatedOn;

        // Constructor to convert EmployeeRole to DTO
        public EmployeeRoleDTO(EmployeeRole employeeRole) {
            this.id = employeeRole.getId();
            this.empId = employeeRole.getEmpId() != null ? employeeRole.getEmpId().getId() : null;
            this.roleId = employeeRole.getRoleId() != null ? employeeRole.getRoleId().getId() : null;
            this.isActive = employeeRole.isActive();
            this.updatedById = employeeRole.getUpdatedBy() != null ? employeeRole.getUpdatedBy().getId() : null;
            this.createdById = employeeRole.getCreatedBy() != null ? employeeRole.getCreatedBy().getId() : null;
            this.createdOn = employeeRole.getCreatedOn();
            this.updatedOn = employeeRole.getUpdatedOn();
        }
    }

    private List<EmployeeRoleDTO> employeeRoles;
    private String status;
    private Timestamp createdOn;
    private String mobile;
    private String email;

    // Default constructor
    public AllEmployeeRoleResponse() {}

    // Existing constructor
    public AllEmployeeRoleResponse(
            Integer employeeId,
            String name,
            String branchName,
            String departmentName,
            String roleName,
            List<String> roleNames,
            String status,
            Timestamp createdOn,
            String mobile,
            String email
    ) {
        this.employeeId = employeeId;
        this.name = name;
        this.branchName = branchName;
        this.departmentName = departmentName;
        this.roleName = roleName;
        this.status = status;
        this.createdOn = createdOn;
        this.mobile = mobile;
        this.email = email;
    }

    // Method to set EmployeeRoles and convert to DTOs
    public void setEmployeeRoles(List<EmployeeRole> employeeRoles) {
        this.employeeRoles = employeeRoles.stream()
                .map(EmployeeRoleDTO::new)
                .collect(Collectors.toList());
    }
}