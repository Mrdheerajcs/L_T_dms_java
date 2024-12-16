package com.dmsBackend.controller;

import com.dmsBackend.entity.EmployeeRole;
import com.dmsBackend.response.AllEmployeeRoleResponse;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.EmployeeResponse;
import com.dmsBackend.response.EmployeeRoleResponse;
import com.dmsBackend.service.EmployeeRoleService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/EmpRole")
public class EmployeeRoleController {

    @Autowired
    private EmployeeRoleService employeeRoleService;

    @PostMapping("/changeRoleStatus")
    public ResponseEntity<ApiResponse<String>> changeRoleStatus(
            @RequestParam Integer empId,
            @RequestParam Integer roleId,
            @RequestParam Integer status) {

        String responseMessage;

        // Convert status to boolean
        boolean isActive = (status == 1);

        // Call the service to update the status
        responseMessage = employeeRoleService.changeRoleStatus(empId, roleId, isActive);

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
    public ResponseEntity<List<AllEmployeeRoleResponse>> getEmployeesByBranchId(@PathVariable Long branchId) {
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