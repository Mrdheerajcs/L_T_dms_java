package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentHeader;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Timestamp;
import java.util.List;

public interface DisposalHeaderRepository extends JpaRepository<DocumentHeader, Integer> {

    /**
     * Approved documents of one category whose latest approved-file date
     * (fallback: header createdOn) is <= cutoff.
     * Returns rows of [headerId, baseDate].
     */
    @Query("""
            SELECT h.id, COALESCE(MAX(d.approvedOn), h.createdOn)
            FROM DocumentHeader h
            LEFT JOIN h.documentDetails d
                   ON d.status = com.dmsBackend.entity.DocApprovalStatus.APPROVED
            WHERE h.categoryMaster.id = :categoryId
              AND h.approvalStatus = com.dmsBackend.entity.DocApprovalStatus.APPROVED
              AND h.active = true
              AND (:branchId IS NULL OR h.branchMaster.id = :branchId)
              AND (:deptId IS NULL OR h.departmentMaster.id = :deptId)
              AND NOT EXISTS (SELECT 1 FROM DocumentDisposal x
                              WHERE x.documentHeaderId = h.id AND x.status <> 'WAITING')
            GROUP BY h.id, h.createdOn
            HAVING COALESCE(MAX(d.approvedOn), h.createdOn) <= :cutoff
            """)
    List<Object[]> findDueHeaders(@Param("categoryId") Integer categoryId,
                                  @Param("branchId") Integer branchId,
                                  @Param("deptId") Integer deptId,
                                  @Param("cutoff") Timestamp cutoff);

    @Query("""
            SELECT h FROM DocumentHeader h
            WHERE (LOWER(h.fileNo) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(h.title) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:branchId IS NULL OR h.branchMaster.id = :branchId)
              AND (:deptId IS NULL OR h.departmentMaster.id = :deptId)
              AND (:empId IS NULL OR h.employee.id = :empId)
            ORDER BY h.id DESC
            """)
    List<DocumentHeader> lookup(@Param("q") String q,
                                @Param("branchId") Integer branchId,
                                @Param("deptId") Integer deptId,
                                @Param("empId") Integer empId,
                                Pageable pageable);

    @Query("""
            SELECT h FROM DocumentHeader h
            WHERE (:q = '' OR LOWER(h.fileNo) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(h.title) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:branchId IS NULL OR h.branchMaster.id = :branchId)
              AND (:deptId IS NULL OR h.departmentMaster.id = :deptId)
              AND (:empId IS NULL OR h.employee.id = :empId)
            """)
    Page<DocumentHeader> browse(@Param("q") String q,
                                @Param("branchId") Integer branchId,
                                @Param("deptId") Integer deptId,
                                @Param("empId") Integer empId,
                                Pageable pageable);
}
