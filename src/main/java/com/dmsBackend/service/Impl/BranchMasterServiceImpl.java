package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.BranchMaster;
import com.dmsBackend.entity.CategoryMaster;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.BranchMasterRepository;
import com.dmsBackend.service.BranchMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class BranchMasterServiceImpl implements BranchMasterService {

    @Autowired
    private BranchMasterRepository branchMasterRepository;
    @Autowired
    CurrentUser currentUser;
    @Autowired
    AuditLogUtil auditLogUtil;

    @Override
    public BranchMaster saveBranchMaster(BranchMaster branchMaster, HttpServletRequest request) {
        branchMaster.setCreatedOn(Helper.getCurrentTimeStamp());
        branchMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        try {
            BranchMaster savedBranch = branchMasterRepository.save(branchMaster);
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Branches",
                    "Create",
                    "Success",
                    savedBranch.getId(),
                    savedBranch.getName(),
                    savedBranch.getId(),
                    Map.of("address", savedBranch.getAddress(),"name",savedBranch.getName()),
                    request
            );

            return savedBranch;

        } catch (Exception ex) {
            // ❌ Audit log for Failure
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Branches",
                    "Create",
                    "Failure",
                    null,                                 // ID not available if save failed
                    branchMaster.getName(),// use original name
                    null,
                    Map.of("error", ex.getMessage()),     // log error message
                    request
            );

            throw ex; // rethrow so caller knows it failed
        }
    }



    @Override
    public BranchMaster updateBranchMaster(BranchMaster branchMaster, Integer id, HttpServletRequest request) {
        Optional<BranchMaster> branchMasterOptional = branchMasterRepository.findById(id);

        if (branchMasterOptional.isPresent()) {
            BranchMaster existingBranch = branchMasterOptional.get();

            // 🔹 Capture previous data before update
            Map<String, Object> previousData = Map.of(
                    "name", existingBranch.getName(),
                    "address", existingBranch.getAddress()
            );

            // 🔹 Update fields
            existingBranch.setName(branchMaster.getName());
            existingBranch.setAddress(branchMaster.getAddress());
            existingBranch.setUpdatedOn(Helper.getCurrentTimeStamp());

            BranchMaster updatedBranch = branchMasterRepository.save(existingBranch);

            // 🔹 Audit log (entity log, not document log)
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                    "Branches",                              // form/page name
                    "Update",                                  // activity
                    "Success",                                 // status
                    updatedBranch.getId(),                     // entityId
                    updatedBranch.getName(),                   // entityName
                    updatedBranch.getId(),                     // uniqueId (you can also pass null if not needed)
                    previousData,                              // previous branch data
                    request
            );

            return updatedBranch;
        } else {
            // ❌ Failure case
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "BranchPage",
                    "Update",
                    "Failure",
                    id,
                    null,
                    id,
                    Map.of("error", "BranchMaster not found"),
                    request
            );
            throw new ResourceNotFoundException("BranchMaster not found for ", "Id", id);
        }
    }



    @Override
    public void deleteByIdBranchMaster(Integer id) {
       branchMasterRepository.deleteById(id);
    }

    @Override
    public List<BranchMaster> findAllBranchMaster() {
        return branchMasterRepository.findAllBranchMasterOrdered();
    }


    @Override
    public List<BranchMaster> findAllActiveBranchMaster(Integer isActive) {
        return branchMasterRepository.findByIsActive(isActive) ;
    }

    @Override
    public Optional<BranchMaster> findBranchMasterById( Integer id) {
        return branchMasterRepository.findById(id);
    }

    public BranchMaster findByIdBran(Integer id) {
        return branchMasterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found", "Id", id));
    }

    @Override
    public BranchMaster updateStatus(Integer id, Integer isActive, HttpServletRequest request) {
        BranchMaster branchMaster = branchMasterRepository.findById(id)
                .orElseThrow(() -> {
                    // 🔹 Failure log
                    auditLogUtil.logAction(
                            currentUser.getCurrentEmployeeOrThrow(),
                            "BranchPage",
                            "StatusUpdate",
                            "Failure",
                            id,
                            null,
                            id,
                            Map.of("error", "BranchMaster not found"),
                            request
                    );
                    return new ResourceNotFoundException("BranchMaster", "id", id);
                });

        // 🔹 Capture previous data
        Map<String, Object> previousData = Map.of(

                "isActive", branchMaster.getIsActive()
        );

        // 🔹 Update fields
        branchMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
        branchMaster.setIsActive(isActive);

        BranchMaster updatedBranch = branchMasterRepository.save(branchMaster);

        // 🔹 Audit log (success)
        auditLogUtil.logAction(
                currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                "Branches",                              // form/page
                "StatusUpdate",                            // activity
                "Success",                                 // status
                updatedBranch.getId(),                     // entityId
                updatedBranch.getName(),                   // entityName
                updatedBranch.getId(),                     // uniqueId (or null if not needed)
                previousData,                              // previous data
                request
        );

        return updatedBranch;
    }

}
