package com.dmsBackend.service;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.EmployeeRole;
import org.springframework.stereotype.Service;

@Service
public interface EmployeeRoleService {

    public EmployeeRole updateEmployeeRole(String identifier, String roleName, Employee currentUser);


    public String deactivateEmployeeRole(Integer empId, Integer roleId);
}
