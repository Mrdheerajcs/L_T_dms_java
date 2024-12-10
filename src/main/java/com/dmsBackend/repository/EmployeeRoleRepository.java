package com.dmsBackend.repository;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.EmployeeRole;
import com.dmsBackend.entity.RoleMaster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeRoleRepository extends JpaRepository<EmployeeRole, Integer> {
    Optional<EmployeeRole> findByEmpId(Employee employee);

    List<EmployeeRole> findAllByEmpId(Employee employee);

    @Query("SELECT er FROM EmployeeRole er WHERE er.empId.id = :empId AND er.roleId.id = :roleId")
    EmployeeRole findByEmpIdAndRoleId(@Param("empId") Integer empId, @Param("roleId") Integer roleId);

    @Query("SELECT er FROM EmployeeRole er WHERE er.empId.id = :employeeId")
    List<EmployeeRole> findAllRolesByEmployeeId(Integer employeeId);

    List<EmployeeRole> findByEmpId_Id(Integer empId);
}
