package com.dmsBackend.controller;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.EmployeeRole;
import com.dmsBackend.response.*;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.EmployeeRoleService;
import com.dmsBackend.service.EmployeeService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/EmpRole")
public class EmployeeRoleController {

    @Autowired
    private EmployeeRoleService employeeRoleService;

    @Autowired
    private EmployeeService employeeService;

    @PutMapping("/changeRoleStatus")
    public ResponseEntity<ApiResponse<String>> changeRoleStatus(
            @RequestBody ChangeRoleStatusRequest request) { // Accept the DTO

        String responseMessage;

        // Get current authenticated user
        User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

        // Call the service to update the status using the DTO and current employee
        responseMessage = employeeRoleService.changeRoleStatus(
                request.getEmpId(),
                request.getRoleId(),
                request.isStatus(),
                currentEmployee
        );

        // Return the appropriate response based on the outcome
        if ("Role status updated successfully.".equals(responseMessage)) {
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseMessage, new TypeReference<>() {}));
        } else {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ResponseUtils.createNotFoundResponse(responseMessage, HttpStatus.NOT_FOUND.value()));
        }
    }



    @GetMapping("/employee/{employeeId}")
    public EmployeeRoleResponse getEmployeeWithRoles(@PathVariable Integer employeeId) {
        try {
            return employeeRoleService.getEmployeeWithRolesById(employeeId);
        } catch (Exception e) {
            e.printStackTrace();  // Log the error
            throw new RuntimeException("Failed to fetch employee details.");
        }
    }

    @GetMapping("/employees")
    public ResponseEntity<List<AllEmployeeRoleResponse>> getAllEmployeesWithRoles() {
        try {
            List<AllEmployeeRoleResponse> employeeRoles = employeeRoleService.getAllEmployeesWithRoles();
            return ResponseEntity.ok(employeeRoles);
        } catch (Exception e) {
            // Log the error (use a proper logging framework in real application)
            e.printStackTrace();
            throw new RuntimeException("Failed to get all EmployeeRoles");
        }
    }


    //    get active role by user
    @GetMapping("/{empId}/roles/active")
    public EmployeeRoleResponse getEmployeeWithActiveRoles(@PathVariable Integer empId) {
        try {
            return employeeRoleService.getEmployeeWithActiveRolesById(empId);
        } catch (Exception e) {
            e.printStackTrace();  // Log the error
            throw new RuntimeException("Failed to fetch employee details.");
        }
    }


    //get all
    @GetMapping("/getAll")
    public List<EmployeeRole> getAll() {
        try {
            return employeeRoleService.findAll();
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Failed to get all EmployeeRoles");
        }
    }

    @GetMapping("/branch/{branchId}")
    public ResponseEntity<List<AllEmployeeRoleResponse>> getEmployeesByBranchId(@PathVariable Integer branchId) {
        try {
            List<AllEmployeeRoleResponse> branchEmployees =
                    employeeRoleService.getEmployeesByBranchId(branchId);
            return ResponseEntity.ok(branchEmployees);
        } catch (Exception e) {
            // Log the error (use a proper logging framework in real application)
            e.printStackTrace();
            throw new RuntimeException("Failed to get Employees for Branch ID: " + branchId);
        }
    }

}