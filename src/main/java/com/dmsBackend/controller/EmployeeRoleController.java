package com.dmsBackend.controller;

import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.EmployeeRoleService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
}