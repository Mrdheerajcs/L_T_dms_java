package com.dmsBackend.repository;

import com.dmsBackend.entity.*;
import com.dmsBackend.response.AllEmployeeRoleResponse;
import com.dmsBackend.response.StatusCountByYearDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Integer> {
    // Find an employee by email
    Optional<Employee> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByMobile(String mobile);
    Optional<Employee> findByRoleAndBranch(RoleMaster role, BranchMaster branch);

    @Query(value = """
    SELECT *
    FROM dms.employee e
    WHERE e.department_master_branch_master_id = :#{#branch.id}
    ORDER BY
        CASE
            WHEN CAST(e.is_active AS UNSIGNED) = 1 AND DATE(e.updated_on) = CURDATE() THEN 0
            WHEN CAST(e.is_active AS UNSIGNED) = 1 THEN 1
            ELSE 2
        END ASC,
        e.updated_on DESC
    """, nativeQuery = true)
    List<Employee> findByBranchOrdered(@Param("branch") BranchMaster branch);



    List<Employee>findEmployeesByCreatedBy(Employee employee);

    // Find employees who have no role (role is null)
    @Query(value = """
        SELECT *
        FROM dms.employee e
        WHERE e.role_id IS NULL
        ORDER BY
            CASE
                WHEN CAST(e.is_active AS UNSIGNED) = 1 AND DATE(e.updated_on) = CURDATE() THEN 0
                WHEN CAST(e.is_active AS UNSIGNED) = 1 THEN 1
                ELSE 2
            END ASC,
            e.updated_on DESC
        """, nativeQuery = true)
    List<Employee> findByRoleIsNullOrdered();

    // Find an employee by ID and check if the role is null
    List<Employee> findByIdAndRoleIsNull(Integer id);

    // Find all employees who have a non-null role
    List<Employee> findAllByRoleIsNotNull();

    List<Employee> findAllByRoleIsNotNullAndBranch(BranchMaster branchId);

    List<Employee> findAllByRoleIsNotNullAndDepartment(DepartmentMaster department);
    // Count employees with no role assigned
    long countByRoleIsNull();

    // Count employees with a non-null role assigned
    long countByRoleIsNotNull();

    // Count employees by a specific role
    long countByRole(RoleMaster roleMaster);

    // Find employees by a specific role
    List<Employee> findByRole(RoleMaster roleMaster);
    // Find an existing Branch Admin in the branch
    Optional<Employee> findByBranchAndRole(BranchMaster branch, RoleMaster role);

    long countByBranchId(Integer branchId);

    @Query(value = """
        SELECT *
        FROM dms.employee e
        WHERE e.role_id IS NULL
          AND e.department_master_branch_master_id = :#{#branch.id}
        ORDER BY
            CASE
                WHEN CAST(e.is_active AS UNSIGNED) = 1 AND DATE(e.updated_on) = CURDATE() THEN 0
                WHEN CAST(e.is_active AS UNSIGNED) = 1 THEN 1
                ELSE 2
            END ASC,
            e.updated_on DESC
        """, nativeQuery = true)
    List<Employee> findByRoleIsNullAndBranchOrdered(@Param("branch") BranchMaster branch);


    long countByBranchIdAndRoleIsNull(Integer branchId);

    Optional<Employee> findByRoleAndDepartment(RoleMaster newRole, DepartmentMaster department);

    @Query(value = """
    SELECT *
    FROM dms.employee e
    WHERE e.department_master_id = :#{#department.id}
    ORDER BY
        CASE
            WHEN CAST(e.is_active AS UNSIGNED) = 1 AND DATE(e.updated_on) = CURDATE() THEN 0
            WHEN CAST(e.is_active AS UNSIGNED) = 1 THEN 1
            ELSE 2
        END ASC,
        e.updated_on DESC
    """, nativeQuery = true)
    List<Employee> findByDepartmentOrdered(@Param("department") DepartmentMaster department);


    @Query(value = """
    SELECT *
    FROM dms.employee e
    WHERE e.role_id IS NULL
      AND e.department_master_id = :#{#department.id}
    ORDER BY
        CASE
            WHEN CAST(e.is_active AS UNSIGNED) = 1 AND DATE(e.updated_on) = CURDATE() THEN 0
            WHEN CAST(e.is_active AS UNSIGNED) = 1 THEN 1
            ELSE 2
        END ASC,
        e.updated_on DESC
    """, nativeQuery = true)
    List<Employee> findByRoleIsNullAndDepartmentOrdered(@Param("department") DepartmentMaster department);

    long countByDepartmentId(Integer departmentId);

    long countByDepartmentIdAndRoleIsNull(Integer departmentId);

    long countByCreatedById(Integer createdById);

    @Query("""
    SELECT e FROM Employee e
    WHERE e.branch.id = :departmentMasterBranchId
    AND e.department.id = :departmentMasterId
    AND (:status IS NULL OR e.isActive = :status)
    AND e.createdOn BETWEEN :startDate AND :endDate
""")

    List<Employee> findByFilters(
            @Param("departmentMasterBranchId") Integer departmentMasterBranchId,
            @Param("departmentMasterId") Integer departmentMasterId,
            @Param("status") Boolean status,
            @Param("startDate") Timestamp startDate,
            @Param("endDate") Timestamp endDate
    );

    @Query("SELECT e FROM Employee e WHERE e.role = :role")
    Optional<Employee> findSingleByRole(@Param("role") RoleMaster role);


    List<Employee> findByBranch_IdAndRoleNotNull(Integer branchId);

    Optional<Employee>findById(Integer empId);

    @Query("SELECT er.empId FROM EmployeeRole er " +
            "WHERE er.roleId.role = :roleName " +
            "AND er.empId.department.id = :departmentId " +
            "AND er.isActive = true")
    List<Employee> findByDepartmentIdAndRoleRole(
            @Param("departmentId") Integer departmentId,
            @Param("roleName") String roleName
    );

    Optional<Employee> findByMobile(String mobile);

    @Query("""
    SELECT new com.dmsBackend.response.StatusCountByYearDto(
        YEAR(u.createdOn),
        SUM(CASE WHEN u.isActive = true THEN 1 ELSE 0 END),
        SUM(CASE WHEN u.isActive = false THEN 1 ELSE 0 END),
        SUM(CASE WHEN u.role IS NULL THEN 1 ELSE 0 END)
    )
    FROM Employee u
    GROUP BY YEAR(u.createdOn)
    ORDER BY YEAR(u.createdOn)
""")
    List<StatusCountByYearDto> getStatusCountGroupedByYear();



    @Query(value = "SELECT * " +
            "FROM dms.employee e " +
            "ORDER BY " +
            "   CASE " +
            "       WHEN e.is_active = 1 AND DATE(e.updated_on) = CURDATE() THEN 0 " +
            "       WHEN e.is_active = 1 THEN 1 " +
            "       ELSE 2 " +
            "   END ASC, " +
            "   e.updated_on DESC",
            nativeQuery = true)
    List<Employee> findEmployeesOrdered();

}