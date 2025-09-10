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
            System.out.println("Branch saved with ID: " + savedBranch.getId());

            // ✅ Audit log for Create (Success)
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Branches",
                    "Create",
                    "Success",
                    savedBranch.getId(),                  // mapped to documentId
                    savedBranch.getName(),                // mapped to documentName
                    Map.of("address", savedBranch.getAddress()),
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
                    branchMaster.getName(),               // use original name
                    Map.of("error", ex.getMessage()),     // log error message
                    request
            );

            throw ex; // rethrow so caller knows it failed
        }
    }



    @Override
    public BranchMaster updateBranchMaster(BranchMaster branchMaster, Integer id) {
        Optional<BranchMaster> branchMasterOptional = branchMasterRepository.findById(id);

        if (branchMasterOptional.isPresent()) {
            BranchMaster branchMaster1 = branchMasterOptional.get();
            branchMaster1.setName(branchMaster.getName());
            branchMaster1.setAddress(branchMaster.getAddress());
            branchMaster1.setUpdatedOn(Helper.getCurrentTimeStamp());

            return branchMasterRepository.save(branchMaster1);
        }else {
            throw new ResourceNotFoundException("BranchMaster not found for ","Id" ,id);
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
    public BranchMaster updateStatus(Integer id, Integer isActive) {
        BranchMaster branchMaster = branchMasterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Type", "id", id));

        branchMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
        branchMaster.setIsActive(isActive);
        return branchMasterRepository.save(branchMaster);
    }
}
