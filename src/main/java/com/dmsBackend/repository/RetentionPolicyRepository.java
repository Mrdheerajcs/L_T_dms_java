package com.dmsBackend.repository;

import com.dmsBackend.entity.RetentionPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RetentionPolicyRepository extends JpaRepository<RetentionPolicy, Long> {

    List<RetentionPolicy> findByIsActiveTrue();

    @Query("SELECT rp FROM RetentionPolicy rp WHERE rp.department.id = :departmentId AND rp.isActive = true")
    List<RetentionPolicy> findByDepartmentIdAndActive(@Param("departmentId") Integer departmentId);

    @Query("SELECT rp FROM RetentionPolicy rp WHERE rp.category.id = :categoryId AND rp.isActive = true")
    List<RetentionPolicy> findByCategoryIdAndActive(@Param("categoryId") Integer categoryId);

    @Query("SELECT rp FROM RetentionPolicy rp WHERE rp.department.id = :departmentId AND rp.category.id = :categoryId AND rp.isActive = true")
    Optional<RetentionPolicy> findByDepartmentIdAndCategoryIdAndActive(
            @Param("departmentId") Integer departmentId,
            @Param("categoryId") Integer categoryId);

    @Query("SELECT p FROM RetentionPolicy p WHERE p.branch.id = :branchId AND (p.department.id = :departmentId OR p.department.id IS NULL)")
    List<RetentionPolicy> findByBranchIdAndDepartmentIdOrAll(
            @Param("branchId") Integer branchId,
            @Param("departmentId") Integer departmentId
    );


    List<RetentionPolicy> findByBranchIdAndIsActiveTrue(Integer branchId);
}
