package com.dmsBackend.controller;

import com.dmsBackend.entity.ApiAccessByRole;
import com.dmsBackend.entity.ApiEndpoint;
import com.dmsBackend.entity.ApiEndpointType;
import com.dmsBackend.response.SaveRequest;
import com.dmsBackend.service.ApiAccessByRoleService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ApiAccessByRoleController {

    private final ApiAccessByRoleService service;

    public ApiAccessByRoleController(ApiAccessByRoleService service) {
        this.service = service;
    }


    @GetMapping("/role-api-access/getAll")
    public List<ApiAccessByRole> getAll() {
        return service.getAll();
    }


    @GetMapping("/role-api-access/role/{roleId}")
    public List<ApiAccessByRole> getByRole(@PathVariable Integer roleId) {
        return service.getByRole(roleId);
    }


    @PostMapping("/role-api-access/create")
    public ApiAccessByRole save(@RequestBody SaveRequest request) {
        return service.save(
                request.getRoleId(),
                request.getApiId()
        );
    }


    @PutMapping("/role-api-access/{id}/status")
    public ApiAccessByRole changeStatus(
            @PathVariable Integer id,
            @RequestParam Boolean status
    ) {
        return service.changeStatus(id, status);
    }



    //================================ ApiEndpointController ============================================

    @PostMapping("/apiEndpoint/create")
    public ApiEndpoint createApiEndpoint(@RequestBody ApiEndpoint apiEndpoint) {
        return service.createApiEndpoint(apiEndpoint);
    }

    @PutMapping("/apiEndpoint/{id}")
    public ApiEndpoint updateApiEndpoint(
            @PathVariable Integer id,
            @RequestBody ApiEndpoint apiEndpoint
    ) {
        return service.updateApiEndpoint(id, apiEndpoint);
    }

    @GetMapping("/apiEndpoint/{id}")
    public ApiEndpoint getByIdApiEndpoint(@PathVariable Integer id) {
        return service.getByIdApiEndpoint(id);
    }

    @GetMapping("/apiEndpoint/getAll")
    public List<ApiEndpoint> ApiEndpoint() {
        return service.getAllApiEndpoint();
    }


    @GetMapping("/by-type/{endpointTypeId}")
    public List<ApiEndpoint> getByEndpointType(
            @PathVariable Integer endpointTypeId) {

        return service.getByEndpointTypeId(endpointTypeId);
    }


    //================================ ApiEndpointController ============================================
    @GetMapping("/api-endpoint-types")
    public List<ApiEndpointType> getAllEndpointTypes() {
        return service.getAllEndpointTypes();
    }
}
