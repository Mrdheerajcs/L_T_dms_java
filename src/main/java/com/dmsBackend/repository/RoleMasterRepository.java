package com.dmsBackend.repository;

import com.dmsBackend.entity.RoleMaster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RoleMasterRepository extends JpaRepository<RoleMaster, Integer> {

    Optional<RoleMaster> findByRole(String role);

    List<RoleMaster> findByIsActive(boolean isActive);



        @Query(value = """
        SELECT *
        FROM dms.role_master r
        ORDER BY
            CASE
                WHEN CAST(r.is_active AS UNSIGNED) = 1 AND DATE(r.updated_on) = CURDATE() THEN 0
                WHEN CAST(r.is_active AS UNSIGNED) = 1 THEN 1
                ELSE 2
            END ASC,
            r.updated_on DESC
        """, nativeQuery = true)
        List<RoleMaster> findAllRoleMasterOrdered();


}
