package com.dmsBackend.repository;

import com.dmsBackend.entity.EmpRoleLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmpRoleLogRepository extends JpaRepository<EmpRoleLog, Long> {

    @Query("SELECT l FROM EmpRoleLog l WHERE l.isTemporary = true AND l.removedAt IS NULL AND l.expiresAt <= :now")
    List<EmpRoleLog> findExpiredTemporaryRoles(@Param("now") Timestamp now);

    Optional<EmpRoleLog> findFirstByEmpIdAndRoleIdAndRemovedAtIsNullOrderByAssignedAtDesc(Integer empId, Integer roleId);

    List<EmpRoleLog> findByEmpIdOrderByAssignedAtDesc(Integer empId);
}