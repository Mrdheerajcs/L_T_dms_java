package com.dmsBackend.controller;

import com.dmsBackend.entity.EmployeeRole;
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

import java.util.List;

@RestController
@RequestMapping("/api")
public class EmployeeRoleController {

    @Autowired
    private EmployeeRoleService employeeRoleService;

    @PostMapping("/deactivate")
    public ResponseEntity<ApiResponse<String>> deactivateRole(
            @RequestParam Integer empId,
            @RequestParam Integer roleId) {

        String responseMessage = employeeRoleService.deactivateEmployeeRole(empId, roleId);

        if (responseMessage.equals("Role deactivated successfully.")) {
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(responseMessage, new TypeReference<>() {}));
        } else {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ResponseUtils.createNotFoundResponse(responseMessage, HttpStatus.NOT_FOUND.value()));
        }
    }

    @PostMapping("/activate")
    public ResponseEntity<ApiResponse<String>> activateRole(
            @RequestParam Integer empId,
            @RequestParam Integer roleId) {

        String responseMessage = employeeRoleService.activateEmployeeRole(empId, roleId);

        if (responseMessage.equals("Role activated successfully.")) {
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


}