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
import com.dmsBackend.utils.AuditLogUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;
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

    @Autowired
    private AuditLogUtil auditLogUtil;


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
    @Transactional
    public EmployeeRole createOrUpdateEmployeeRole(Integer empId, Integer roleId, HttpServletRequest request) {
        try {
            // ✅ Get the current authenticated user
            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                throw new RuntimeException("Current user not found");
            }

            // ✅ Fetch existing employee (before update) to capture old data
            Employee emp = employeeRepository.findById(empId)
                    .orElseThrow(() -> {
                        // 🔴 Audit failure log - Employee not found
                        auditLogUtil.logAction(
                                currentEmployee,
                                "ManageEmployeeRoles",
                                "Update Role",
                                "Failure",
                                empId,
                                null,
                                empId,
                                Map.of("error", "Employee not found with id " + empId, "roleId", roleId),
                                request
                        );
                        return new RuntimeException("Employee not found with id " + empId);
                    });

            RoleMaster role = roleMasterRepository.findById(roleId)
                    .orElseThrow(() -> {
                        // 🔴 Audit failure log - Role not found
                        auditLogUtil.logAction(
                                currentEmployee,
                                "ManageEmployeeRoles",
                                "Update Role",
                                "Failure",
                                empId,
                                emp.getName(),
                                empId,
                                Map.of("error", "Role not found with id " + roleId, "employeeName", emp.getName()),
                                request
                        );
                        return new RuntimeException("Role not found with id " + roleId);
                    });

            // ✅ Capture all existing roles for this employee (before update)
            List<EmployeeRole> allExistingRoles = employeeRoleRepository.findByEmpId_Id(empId);
            List<String> existingRoleNames = allExistingRoles.stream()
                    .filter(EmployeeRole::isActive)
                    .map(er -> er.getRoleId().getRole())
                    .toList();

            // Check if this specific role already exists for this employee
            Optional<EmployeeRole> existingEmployeeRole = employeeRoleRepository.findByEmpId_IdAndRoleId_Id(empId, roleId);

            // ✅ Capture previous data (with multiple roles context)
            Map<String, Object> previousData = Map.of(
                    "employeeName", emp.getName(),
                    "employeeEmail", emp.getEmail(),
                    "previousRole", existingRoleNames,
                    "branch", emp.getBranch() != null ? emp.getBranch().getName() : null,
                    "department", emp.getDepartment() != null ? emp.getDepartment().getName() : null
            );

            EmployeeRole result = existingEmployeeRole
                    .map(existing -> {
                        // Updating existing role
                        existing.setActive(true);
                        existing.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
                        existing.setUpdatedBy(currentEmployee);
                        return employeeRoleRepository.save(existing);
                    })
                    .orElseGet(() -> {
                        // Creating new role
                        EmployeeRole newRole = new EmployeeRole();
                        newRole.setEmpId(emp);
                        newRole.setRoleId(role);
                        newRole.setActive(true);
                        newRole.setCreatedOn(new Timestamp(System.currentTimeMillis()));
                        newRole.setCreatedBy(currentEmployee);
                        return employeeRoleRepository.save(newRole);
                    });

            // ✅ Capture updated roles list (after update)
            List<EmployeeRole> updatedRoles = employeeRoleRepository.findByEmpId_Id(empId);
            List<String> updatedRoleNames = updatedRoles.stream()
                    .filter(EmployeeRole::isActive)
                    .map(er -> er.getRoleId().getRole())
                    .collect(Collectors.toList());

            // ✅ Create final audit data with both before and after roles
            Map<String, Object> finalAuditData = new HashMap<>(previousData);
            finalAuditData.put("newRoles", updatedRoleNames);
            // ✅ Audit success log
            auditLogUtil.logAction(
                    currentEmployee,
                    "ManageEmployeeRoles",
                    "Update Role",
                    "Success",
                    empId,
                    emp.getName(),
                    empId,
                    finalAuditData,
                    request
            );

            return result;

        } catch (Exception e) {
            e.printStackTrace();

            // 🔴 Audit error log (for unexpected exceptions)
            auditLogUtil.logAction(
                    null, // currentEmployee might not be available in catch block
                    "ManageEmployeeRoles",
                    "Update Role",
                    "Error",
                    empId,
                    null,
                    empId,
                    Map.of("exception", e.getMessage(), "roleId", roleId),
                    request
            );

            throw e; // Re-throw the exception to maintain original behavior
        }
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







