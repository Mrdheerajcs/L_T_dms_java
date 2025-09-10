package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.CategoryMaster;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.service.CategoryMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class CategoryMasterServiceImpl implements CategoryMasterService {
    @Autowired
    CategoryMasterRepository categoryMasterRepository;
    @Autowired
    CurrentUser currentUser;
    @Autowired
    AuditLogUtil auditLogUtil;

    @Override
    public CategoryMaster savecategoryMaster(CategoryMaster categoryMaster, HttpServletRequest request) {
        categoryMaster.setActive(true);
        categoryMaster.setCreatedOn(Helper.getCurrentTimeStamp());
        categoryMaster.setUpdatedOn(Helper.getCurrentTimeStamp());


        try {
            CategoryMaster categoryMaster1=categoryMasterRepository.save(categoryMaster);

            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Categories",
                    "Create",
                    "Success",
                    categoryMaster1 .getId(),                  // mapped to documentId
                    categoryMaster1 .getName(),
                    categoryMaster1 .getId(),
                    Map.of("Categories", categoryMaster1.getName()),
                    request
            );

            return categoryMaster1;
        } catch (Exception ex) {
            // Audit log for Failure
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "Categories",
                    "Create",
                    "Failure",
                    null,                                 // ID not available if save failed
                    categoryMaster.getName(),// use original name
                    null,
                    Map.of("error", ex.getMessage()),     // log error message
                    request
            );

            throw ex; // rethrow so caller knows it failed
        }
    }

    @Override
    public CategoryMaster updateCategoryMaster(CategoryMaster categoryMaster, Integer id) {
        Optional<CategoryMaster> categoryMasterOptional = categoryMasterRepository.findById(id);

        if (categoryMasterOptional.isPresent()) {
            CategoryMaster categoryMaster1 = categoryMasterOptional.get();
            categoryMaster1.setName(categoryMaster.getName());
            categoryMaster1.setUpdatedOn(Helper.getCurrentTimeStamp());

            return categoryMasterRepository.save(categoryMaster1);
        } else {
            throw new ResourceNotFoundException("CategoryMaster not found for ", "Id", id);
        }
    }

    @Override
    public void deleteByIdCategoryMaster(Integer id) {
        this.categoryMasterRepository.deleteById(id);
    }

    @Override
    public List<CategoryMaster> findAllCategoryMaster() {
        return categoryMasterRepository.findAllCategoryMasterOrdered();
    }


    @Override
    public List<CategoryMaster> findAllActiveCategoryMaster(boolean active) {
        return categoryMasterRepository.findByActive(active); // Use 'active'
    }

    @Override
    public Optional<CategoryMaster> findCategoryMasterById(Integer id) {
        return categoryMasterRepository.findById(id);
    }

    @Override
    public CategoryMaster findByIdCate(Integer id) {
        return categoryMasterRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("CategoryMaster not found", "Id", id));
    }

    @Override
    public CategoryMaster updateStatus(Integer id, boolean isActive) {
        CategoryMaster categoryMaster = categoryMasterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("CategoryMaster not found", "Id", id));

        categoryMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
        categoryMaster.setActive(isActive); // Accepts a boolean
        return categoryMasterRepository.save(categoryMaster);
    }

}