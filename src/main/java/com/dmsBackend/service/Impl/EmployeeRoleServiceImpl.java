package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.EmployeeRole;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.EmployeeRoleRepository;
import com.dmsBackend.repository.RoleMasterRepository;
import com.dmsBackend.response.AllEmployeeRoleResponse;
import com.dmsBackend.response.EmployeeRoleResponse;
import com.dmsBackend.service.EmployeeRoleService;
import com.dmsBackend.service.EmployeeService;
import com.dmsBackend.service.RoleMasterService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class EmployeeRoleServiceImpl implements EmployeeRoleService {
    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private RoleMasterService roleMasterService;

    @Autowired
    private RoleMasterRepository roleMasterRepository;

    @Autowired
    private EmployeeRoleRepository employeeRoleRepository;

    @Autowired
    private EmployeeRepository employeeRepository;


    @Override
    public EmployeeRole updateEmployeeRole(Employee employee, RoleMaster role, Employee currentUser) {
        // Validate the role name
//        if (roleName == null || roleName.isEmpty()) {
//            throw new IllegalArgumentException("Role name must not be null or empty.");
//        }

        // Find the role by name
//        RoleMaster role = roleMasterRepository.findByRole(roleName).get();
        EmployeeRole employeeRole = new EmployeeRole();
//        Employee employee;
//        Integer employeeId = Integer.parseInt(identifier);
//        employee = employeeService.findById(employeeId);

//        if (employee == null) {
//            throw new ResourceNotFoundException("Employee not found for identifier: " + identifier);
//        }
        if (role != null) {
            if (employee.getRole() == null) {
                employee.setRole(role);
            }
            // Create or update the EmployeeRole record
            employeeRole.setEmpId(employee);
            employeeRole.setRoleId(role);
            employeeRole.setActive(true); // Assume active by default
            employeeRole.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
            employeeRole.setUpdatedBy(currentUser);

            if (employeeRole.getCreatedOn() == null) {
                employeeRole.setCreatedOn(new Timestamp(System.currentTimeMillis()));
                employeeRole.setCreatedBy(currentUser);
            }
        } else {
            throw new ResourceNotFoundException("Role not found for Role: " + role.getRole());
        }
        return employeeRoleRepository.save(employeeRole);

    }

    @Override
    public List<EmployeeRole> findAll() {
        return employeeRoleRepository.findAll();
    }


    @Transactional
    public String changeRoleStatus(Integer empId, Integer roleId, boolean isActive, Employee updatedByEmployee) {
        try {
            // Find the EmployeeRole entity
            Optional<EmployeeRole> employeeRoleOpt = employeeRoleRepository.findByEmpId_IdAndRoleId_Id(empId, roleId);

            if (employeeRoleOpt.isEmpty()) {
                return "Role not found for the employee.";
            }

            // Get the EmployeeRole object
            EmployeeRole employeeRole = employeeRoleOpt.get();

            // Update the status
            employeeRole.setActive(isActive);
            employeeRole.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
            employeeRole.setUpdatedBy(updatedByEmployee);

            // Save the updated entity
            employeeRoleRepository.save(employeeRole);

            return "Role status updated successfully.";

        } catch (Exception e) {
            //logger.error("Unexpected error in changeRoleStatus", e);
            return "Failed to update role status due to an unexpected error";
        }
    }

    public EmployeeRoleResponse getEmployeeWithRolesById(Integer employeeId) {
        // Fetch the employee by ID
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new RuntimeException("Employee with ID " + employeeId + " not found."));

        // Fetch roles for the employee from EmployeeRole repository
        List<EmployeeRole> employeeRoles = employeeRoleRepository.findAllRolesByEmployeeId(employeeId);

        // Extract role names from EmployeeRole
        List<String> roleNamesList = employeeRoles.stream()
                .map(role -> role.getRoleId() != null ? role.getRoleId().getRole() : "Unknown Role")
                .collect(Collectors.toList());

        // Construct and return EmployeeRoleResponse
        return new EmployeeRoleResponse(
                employee.getId(),
                employee.getName(),
                employee.getBranch() != null ? employee.getBranch().getName() : null,
                employee.getDepartment() != null ? employee.getDepartment().getName() : null,
                employee.getRole() != null ? employee.getRole().getRole() : null, // Primary role
                roleNamesList, // List of role names
                employee.isActive() ? "Active" : "Inactive",
                employee.getCreatedOn(),
                employee.getUpdatedOn(),
                employee.getCreatedBy() != null ? employee.getCreatedBy().getId() : null,
                employee.getCreatedBy() != null ? employee.getCreatedBy().getName() : null, // Added createdByName
                employee.getUpdatedBy() != null ? employee.getUpdatedBy().getId() : null,
                employee.getUpdatedBy() != null ? employee.getUpdatedBy().getName() : null, // Added updatedByName
                employee.getMobile(),
                employee.getEmail()
        );
    }

    @Override
    public EmployeeRoleResponse getEmployeeWithActiveRolesById(Integer empId) {
        Employee employee = employeeRepository.findById(empId)
                .orElseThrow(() -> new RuntimeException("Employee with ID " + empId + " not found."));

        // Fetch active roles for the employee from EmployeeRole
        List<EmployeeRole> employeeRoles = employeeRoleRepository.findByEmpIdAndActive(empId);
        List<String> roleNamesList = employeeRoles.stream()
                .map(role -> role.getRoleId().getRole()) // Getting role names
                .collect(Collectors.toList());

        return new EmployeeRoleResponse(
                employee.getId(),
                employee.getName(),
                employee.getBranch() != null ? employee.getBranch().getName() : null,
                employee.getDepartment() != null ? employee.getDepartment().getName() : null,
                employee.getRole() != null ? employee.getRole().getRole() : null, // Single role if applicable
                roleNamesList, // List of role names
                employee.isActive() ? "Active" : "Inactive",
                employee.getCreatedOn(),
                employee.getUpdatedOn(),
                employee.getCreatedBy() != null ? employee.getCreatedBy().getId() : null,
                employee.getCreatedBy() != null ? employee.getCreatedBy().getName() : null, // Added createdByName
                employee.getUpdatedBy() != null ? employee.getUpdatedBy().getId() : null,
                employee.getUpdatedBy() != null ? employee.getUpdatedBy().getName() : null, // Added updatedByName
                employee.getMobile(),
                employee.getEmail()
        );
    }

    @Override
    public List<AllEmployeeRoleResponse> getAllEmployeesWithRoles() {
        // Fetch all employees (already roughly ordered from DB)
        List<Employee> employees = employeeRepository.findByRoleIsNotNullOrdered();

        // Transform and sort by updatedOn desc
        return employees.stream()
                .map(employee -> {
                    // Fetch all EmployeeRole records for this employee
                    List<EmployeeRole> employeeRoles = employeeRoleRepository.findAllRolesByEmployeeId(employee.getId());

                    // Create response object
                    AllEmployeeRoleResponse response = new AllEmployeeRoleResponse(
                            employee.getId(),
                            employee.getName(),
                            employee.getBranch() != null ? employee.getBranch().getName() : null,
                            employee.getDepartment() != null ? employee.getDepartment().getName() : null,
                            employee.getRole() != null ? employee.getRole().getRole() : null,
                            null, // placeholder for employeeRoles
                            employee.isActive() ? "Active" : "Inactive",
                            employee.getCreatedOn(),
                            employee.getUpdatedOn(),
                            employee.getCreatedBy() != null ? employee.getCreatedBy().getId() : null,
                            employee.getCreatedBy() != null ? employee.getCreatedBy().getName() : null,
                            employee.getUpdatedBy() != null ? employee.getUpdatedBy().getId() : null,
                            employee.getUpdatedBy() != null ? employee.getUpdatedBy().getName() : null,
                            employee.getMobile(),
                            employee.getEmail()
                    );

                    // Set roles
                    response.setEmployeeRoles(employeeRoles);

                    return response;
                })
                .sorted(Comparator.comparing(AllEmployeeRoleResponse::getUpdatedOn).reversed())
                .collect(Collectors.toList());
    }

    @Override
    public List<AllEmployeeRoleResponse> getEmployeesByBranchId(Integer branchId) {
        // Fetch employees by branch ID directly from repository
        List<Employee> employees = employeeRepository.findByBranch_IdAndRoleNotNull(branchId);

        return employees.stream()
                .map(employee -> {
                    // Fetch all EmployeeRole records for this employee
                    List<EmployeeRole> employeeRoles = employeeRoleRepository.findAllRolesByEmployeeId(employee.getId());

                    // Create response object
                    AllEmployeeRoleResponse response = new AllEmployeeRoleResponse(
                            employee.getId().intValue(), // Convert Long to Integer if needed
                            employee.getName(),
                            employee.getBranch() != null ? employee.getBranch().getName() : null,
                            employee.getDepartment() != null ? employee.getDepartment().getName() : null,
                            employee.getRole() != null ? employee.getRole().getRole() : null,
                            null, // We'll set employee roles after constructing the response object
                            employee.isActive() ? "Active" : "Inactive",
                            employee.getCreatedOn(),
                            employee.getUpdatedOn(),
                            employee.getCreatedBy() != null ? employee.getCreatedBy().getId() : null,
                            employee.getCreatedBy() != null ? employee.getCreatedBy().getName() : null, // Added createdByName
                            employee.getUpdatedBy() != null ? employee.getUpdatedBy().getId() : null,
                            employee.getUpdatedBy() != null ? employee.getUpdatedBy().getName() : null, // Added updatedByName
                            employee.getMobile(),
                            employee.getEmail()
                    );

                    // Set the employee roles after the response object has been created
                    response.setEmployeeRoles(employeeRoles);

                    return response;
                })
                .collect(Collectors.toList());
    }




}







