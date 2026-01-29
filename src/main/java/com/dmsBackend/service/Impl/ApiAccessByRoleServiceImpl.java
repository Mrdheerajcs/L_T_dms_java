package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.ApiAccessByRole;
import com.dmsBackend.entity.ApiEndpoint;
import com.dmsBackend.entity.ApiEndpointType;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.repository.ApiAccessByRoleRepository;
import com.dmsBackend.repository.ApiEndpointRepository;
import com.dmsBackend.repository.ApiEndpointTypeRepository;
import com.dmsBackend.repository.RoleMasterRepository;
import com.dmsBackend.service.ApiAccessByRoleService;
import com.dmsBackend.utils.CurrentUser;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.List;

@Service
public class ApiAccessByRoleServiceImpl implements ApiAccessByRoleService {

    private final ApiAccessByRoleRepository repository;
    private final RoleMasterRepository roleRepo;
    private final ApiEndpointRepository apiRepo;

    private final ApiEndpointTypeRepository apiEndpointTypeRepository;

    private final CurrentUser currentUser;
    private final ApiEndpointRepository apiEndpointRepository;

    public ApiAccessByRoleServiceImpl(
            ApiAccessByRoleRepository repository,
            RoleMasterRepository roleRepo,
            ApiEndpointRepository apiRepo,
            ApiEndpointRepository apiEndpointRepository,
            CurrentUser currentUser,
            ApiEndpointTypeRepository apiEndpointTypeRepository
    ) {
        this.repository = repository;
        this.roleRepo = roleRepo;
        this.apiRepo = apiRepo;
        this.apiEndpointRepository = apiEndpointRepository;
        this.currentUser =currentUser;
        this.apiEndpointTypeRepository = apiEndpointTypeRepository;
    }

    @Override
    public List<ApiAccessByRole> getAll() {
        return repository.findAll();
    }

    @Override
    public List<ApiAccessByRole> getByRole(Integer roleId) {
        return repository.findByRole_Id(roleId);
    }

    @Override
    public ApiAccessByRole save(
            Integer roleId,
            Integer apiId
    ) {
        RoleMaster role = roleRepo.findById(roleId)
                .orElseThrow(() -> new RuntimeException("Role not found"));

        ApiEndpoint api = apiRepo.findById(apiId)
                .orElseThrow(() -> new RuntimeException("API not found"));

        ApiAccessByRole entity = new ApiAccessByRole();
        entity.setRole(role);
        entity.setApi(api);
        entity.setStatus(true);
        entity.setCreatedBy(String.valueOf(currentUser.getCurrentEmployeeOrThrow().getId()));
        entity.setCreatedOn(new Timestamp(System.currentTimeMillis()));

        return repository.save(entity);
    }

    @Override
    public ApiAccessByRole changeStatus(Integer id, Boolean status) {
        ApiAccessByRole entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Entry not found"));

        entity.setStatus(status);
        entity.setUpdatedBy(String.valueOf(currentUser.getCurrentEmployeeOrThrow().getId()));
        entity.setUpdatedOn(new Timestamp(System.currentTimeMillis()));

        return repository.save(entity);
    }


    //================================ ApiEndpointService ============================================


    @Override
    public ApiEndpoint createApiEndpoint(ApiEndpoint apiEndpoint) {
        apiEndpoint.setCreatedOn(new Timestamp(System.currentTimeMillis()));
        return apiEndpointRepository.save(apiEndpoint);
    }


    @Override
    public ApiEndpoint updateApiEndpoint(Integer id, ApiEndpoint request) {
        ApiEndpoint existing = apiEndpointRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("API Endpoint not found"));

        existing.setMethod(request.getMethod());
        existing.setEndpoint(request.getEndpoint());
        existing.setController(request.getController());
        existing.setWorking(request.getWorking());
        existing.setUpdatedBy(String.valueOf(currentUser.getCurrentEmployeeOrThrow().getId()));
        existing.setUpdatedOn(new Timestamp(System.currentTimeMillis()));

        return apiEndpointRepository.save(existing);
    }


    @Override
    public ApiEndpoint getByIdApiEndpoint(Integer id) {
        return apiEndpointRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("API Endpoint not found"));
    }


    @Override
    public List<ApiEndpoint> getAllApiEndpoint() {
        return apiEndpointRepository.findAll();
    }

    @Override
    public List<ApiEndpoint> getByEndpointTypeId(Integer endpointTypeId) {
        return apiEndpointRepository.findByEndpointType_Id(endpointTypeId);
    }


    //================================ ApiEndpointTypeService ============================================


    @Override
    public List<ApiEndpointType> getAllEndpointTypes() {
        return apiEndpointTypeRepository.findAll();
    }
}
