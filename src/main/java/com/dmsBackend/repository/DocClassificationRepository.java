package com.dmsBackend.repository;

import com.dmsBackend.entity.DocClassification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocClassificationRepository extends JpaRepository<DocClassification, Long> {

    // 🆕 only ACTIVE rows (soft-deleted ones are hidden)
    List<DocClassification> findByEmployeeIdAndActiveTrueOrderByNameAsc(Integer employeeId);

    Optional<DocClassification> findByIdAndEmployeeIdAndActiveTrue(Long id, Integer employeeId);

    boolean existsByEmployeeIdAndNameIgnoreCaseAndActiveTrue(Integer employeeId, String name);

    long countByEmployeeIdAndActiveTrue(Integer employeeId);
}