package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.BranchMaster;
import com.dmsBackend.entity.DepartmentMaster;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.BranchMasterRepository;
import com.dmsBackend.repository.DepartmentMasterRepository;
import com.dmsBackend.response.DepartmentResponse;
import com.dmsBackend.service.DepartmentMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class DepartmentMasterServiceImpl implements DepartmentMasterService {
    @Autowired
    DepartmentMasterRepository departmentMasterRepository;
    @Autowired
    BranchMasterRepository branchMasterRepository;
    @Autowired
    CurrentUser currentUser;
    @Autowired
    AuditLogUtil auditLogUtil;
    @Override
    public DepartmentMaster saveDepartmentMaster(DepartmentMaster departmentMaster, HttpServletRequest request) {
        BranchMaster branchMaster = branchMasterRepository.findById(departmentMaster.getBranch().getId())
                .orElseThrow(() -> new RuntimeException("Branch not found"));
        departmentMaster.setBranch(branchMaster);

        departmentMaster.setCreatedOn(Helper.getCurrentTimeStamp());
        departmentMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        try {
            DepartmentMaster saveDepartmentMaster = departmentMasterRepository.save(departmentMaster);

            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Departments",
                    "Create",
                    "Success",
                    saveDepartmentMaster.getId(),                  // mapped to documentId
                    saveDepartmentMaster.getName(),
                    saveDepartmentMaster.getId(),
                    Map.of("Departments", saveDepartmentMaster.getBranch().getName(),"name",saveDepartmentMaster.getName()),
                    request
            );

            return saveDepartmentMaster;

        } catch (Exception ex) {
            // ❌ Audit log for Failure
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Departments",
                    "Create",
                    "Failure",
                    null,                                 // ID not available if save failed
                    departmentMaster.getName(),// use original name
                    null,
                    Map.of("error", ex.getMessage()),     // log error message
                    request
            );

            throw ex; // rethrow so caller knows it failed
        }
    }

    @Override
    public DepartmentMaster updateDepartmentMaster(DepartmentMaster departmentMaster, Integer id,HttpServletRequest request) {
        Optional<DepartmentMaster> departmentMaster1 = departmentMasterRepository.findById(id);
        if(departmentMaster1.isPresent()){
            DepartmentMaster departmentMaster2 = departmentMaster1.get();
            Map<String, Object> previousData = Map.of(
                    "name", departmentMaster2.getName(),
                    "branch", departmentMaster2.getBranch().getName()
            );
            departmentMaster2.setName(departmentMaster.getName());
            departmentMaster2.setBranch(departmentMaster.getBranch());
            departmentMaster2.setIsActive(departmentMaster.getIsActive());
            departmentMaster2.setUpdatedOn(Helper.getCurrentTimeStamp());

            BranchMaster branchMaster = branchMasterRepository.findById(departmentMaster.getBranch().getId())
                    .orElseThrow(() -> new RuntimeException("Branch not found"));
            departmentMaster2.setBranch(branchMaster);

            DepartmentMaster saveDepartmentMaster = departmentMasterRepository.save(departmentMaster2);


            // 🔹 Audit log (entity log, not document log)
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                    "DEPARTMENTS",                              // form/page name
                    "Update",                                  // activity
                    "Success",                                 // status
                    saveDepartmentMaster.getId(),                     // entityId
                    saveDepartmentMaster.getName(),                   // entityName
                    saveDepartmentMaster.getId(),                     // uniqueId (you can also pass null if not needed)
                    previousData,                              // previous branch data
                    request
            );

            return saveDepartmentMaster;
        } else {
            // ❌ Failure case
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "DEPARTMENTS",
                    "Update",
                    "Failure",
                    id,
                    null,
                    id,
                    Map.of("error", "DepartmentMaster not found"),
                    request
            );
            throw new ResourceNotFoundException("DepartmentMaster not found for ", "Id", id);

        }
    }

    @Override
    public void deleteByIdDepartmentMaster(Integer id) {
        departmentMasterRepository.deleteById(id);

    }

    @Override
    public List<DepartmentResponse> findAllDepartmentMaster() {

        List<DepartmentMaster> departmentMasterList = departmentMasterRepository.findAllDepartmentMasterOrdered();
        List<DepartmentResponse> mainResponse = new ArrayList<>();

        for (DepartmentMaster department : departmentMasterList) {
            DepartmentResponse copy = new DepartmentResponse();
            BeanUtils.copyProperties(department, copy);
            mainResponse.add(copy);
        }


        return mainResponse;
    }

    @Override
    public List<DepartmentMaster> findDepartmentMasterByBranch(Integer branchId) {
        // Call the repository method to fetch departments by branch ID
        return departmentMasterRepository.findByBranchId(branchId);
    }
    @Override
    public List<DepartmentMaster> findAllActiveDepartmentMaster(Integer isActive) {
        return departmentMasterRepository.findByIsActive(isActive);
    }

    @Override
    public Optional<DepartmentMaster> findDepartmentMasterById(Integer id) {
        return departmentMasterRepository.findById(id);
    }

    @Override
    public DepartmentMaster findByIdDep(Integer id) {
        return departmentMasterRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Department not found","Id",id));
    }

    @Override
    public DepartmentMaster updateStatusDepartment(Integer id, Integer isApproved, HttpServletRequest request) {
        DepartmentMaster departmentMaster = departmentMasterRepository.findById(id)
                .orElseThrow(() -> {
                    auditLogUtil.logAction(
                            currentUser.getCurrentEmployeeOrThrow(),
                            "Departments",
                            "StatusUpdate",
                            "Failure",
                            id,
                            null,
                            id,
                            Map.of("error", "DepartmentMaster not found"),
                            request
                    );
                   return new ResourceNotFoundException("DepartmentMaster", "id", id);
                }
                );
        Map<String, Object> previousData = Map.of(

                "isActive", departmentMaster.getIsActive()
        );

        departmentMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
        departmentMaster.setIsActive(isApproved);
        DepartmentMaster departmentMaster1 = departmentMasterRepository.save(departmentMaster);
        auditLogUtil.logAction(
                currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                "Departments",                              // form/page
                "StatusUpdate",                            // activity
                "Success",                                 // status
                departmentMaster1.getId(),                     // entityId
                departmentMaster1.getName(),                   // entityName
                departmentMaster1.getId(),                     // uniqueId (or null if not needed)
                previousData,                              // previous data
                request
        );

        return departmentMaster1;
    }

    @Override
    public DepartmentMaster findById(Integer id) {
        return departmentMasterRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("DepartmentMaster not found for ID: " + id));
    }


}