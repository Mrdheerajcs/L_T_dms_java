package com.dmsBackend.repository;

import com.dmsBackend.entity.ArchiveReference;
import com.dmsBackend.entity.DocumentDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ArchiveReferenceRepository extends JpaRepository<ArchiveReference, Long> {

    ArchiveReference findByDocumentDetailId(Integer documentDetailId);

    List<ArchiveReference> findByBranchId(Integer branchId);

    List<ArchiveReference> findByDepartmentId(Integer departmentId);

    @Query("SELECT ar FROM ArchiveReference ar WHERE ar.department.id = :departmentId " +
            "AND ar.archiveDate BETWEEN :fromDate AND :toDate")
    List<ArchiveReference> findByDepartmentAndDateRange(
            @Param("departmentId") Integer departmentId,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate);

    // Methods for two-tier archival
    List<ArchiveReference> findByStorageTypeAndRetentionPolicyApplied(
            String storageType, Boolean retentionPolicyApplied);

    List<ArchiveReference> findByStorageType(String storageType);

    @Query("SELECT ar FROM ArchiveReference ar WHERE ar.archiveDate <= :cutoffDate " +
            "AND ar.storageType = 'PRIMARY' AND (ar.retentionPolicyApplied = false OR ar.retentionPolicyApplied IS NULL)")
    List<ArchiveReference> findCandidatesForSecondaryArchival(
            @Param("cutoffDate") LocalDateTime cutoffDate);

    @Query("SELECT ar FROM ArchiveReference ar WHERE ar.storageType = 'PRIMARY' " +
            "AND (ar.retentionPolicyApplied = false OR ar.retentionPolicyApplied IS NULL) AND ar.department.id = :departmentId")
    List<ArchiveReference> findPrimaryArchivesByDepartment(
            @Param("departmentId") Integer departmentId);

    @Query("SELECT ar FROM ArchiveReference ar WHERE ar.storageType = 'PRIMARY' " +
            "AND (ar.retentionPolicyApplied = false OR ar.retentionPolicyApplied IS NULL)")
    List<ArchiveReference> findAllPrimaryArchivesForRetentionCheck();

    // Add this new method to help with debugging
    @Query("SELECT COUNT(ar) FROM ArchiveReference ar WHERE ar.storageType = 'PRIMARY'")
    long countPrimaryArchives();

    List<ArchiveReference> findByName(String name);

    boolean existsByDocumentDetailId(Integer id);


    Optional<ArchiveReference> findByDocumentDetailAndStatus(DocumentDetails document, ArchiveReference.ArchiveStatus archiveStatus);

    Optional<ArchiveReference> findTopByDocumentDetailAndStatusNotOrderByArchiveDateDesc(DocumentDetails document, ArchiveReference.ArchiveStatus archiveStatus);

    Optional<ArchiveReference> findTopByDocumentDetailAndStatusOrderByArchiveDateDesc(DocumentDetails document, ArchiveReference.ArchiveStatus archiveStatus);

    Optional<ArchiveReference> findTopByDocumentDetailOrderByArchiveDateDesc(DocumentDetails document);

    List<ArchiveReference> findByDocumentDetailOrderByArchiveDateDesc(DocumentDetails document);
}
