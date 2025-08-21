package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.response.NewRetentionPolicyRequest;
import com.dmsBackend.response.RetentionPolicyRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface RetentionPolicyService {

    /**
     * Creates a new retention policy
     * @param retentionPolicy The retention policy to create
     * @return The created retention policy
     */
//    RetentionPolicy createRetentionPolicy(RetentionPolicy retentionPolicy);

    /**
     * Updates an existing retention policy
     * @param id The ID of the retention policy to update
     * @param retentionPolicy The updated retention policy data
     * @return The updated retention policy
     */
//    RetentionPolicy updateRetentionPolicy(Long id, RetentionPolicy retentionPolicy);

    @Transactional
    RetentionPolicy updateNewPolicy(Long id, NewRetentionPolicyRequest req);

    /**
     * Gets a retention policy by ID
     * @param id The ID of the retention policy
     * @return The retention policy
     */
    RetentionPolicy getRetentionPolicyById(Long id);

    /**
     * Gets all active retention policies
     * @return List of active retention policies
     */
    List<RetentionPolicy> getAllActiveRetentionPolicies();

    /**
     * Gets all retention policies for a department
     * @param departmentId The ID of the department
     * @return List of retention policies
     */
    List<RetentionPolicy> getRetentionPoliciesByDepartment(Integer departmentId);

    /**
     * Gets all retention policies for a category
     * @param categoryId The ID of the category
     * @return List of retention policies
     */
    List<RetentionPolicy> getRetentionPoliciesByCategory(Integer categoryId);

    /**
     * Gets a retention policy for a specific department and category
     * @param departmentId The ID of the department
     * @param categoryId The ID of the category
     * @return The retention policy, if found
     */
    RetentionPolicy getRetentionPolicyByDepartmentAndCategory(Integer departmentId, Integer categoryId);

    /**
     * Deactivates a retention policy
     * @param id The ID of the retention policy to deactivate
     * @return The deactivated retention policy
     */
    RetentionPolicy deactivateRetentionPolicy(Long id);

    /**
     * Runs the retention policy check to identify documents that should be archived
     * @return The number of documents archived
     */
//    public List<DocumentDetails> runRetentionPolicyCheck() ;

    List<RetentionPolicy> getAllRetentionPolicies();

    RetentionPolicy updateStatus(Long id, Boolean isActive);

    RetentionPolicy createPolicy(RetentionPolicyRequest request);

    @Transactional
    RetentionPolicy NewCreatePolicy(NewRetentionPolicyRequest newRequest);

    RetentionPolicy updatePolicy(Long id, RetentionPolicyRequest request);
    public List<RetentionPolicy> findAll();
    public void automaticRetentionCheck();


}
