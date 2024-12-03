package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.BranchMaster;
import com.dmsBackend.entity.DepartmentMaster;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.BranchMasterRepository;
import com.dmsBackend.repository.DepartmentMasterRepository;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.RoleMasterRepository;
import com.dmsBackend.response.EmployeeDTO;
import com.dmsBackend.response.EmployeeResponse;
import com.dmsBackend.service.EmployeeService;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class EmployeeServiceImpl implements EmployeeService {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RoleMasterRepository roleMasterRepository;

    @Autowired
    private DepartmentMasterRepository departmentMasterRepository;

    @Autowired
    private BranchMasterRepository branchMasterRepository;

    @Override
    @Transactional
    public Employee create(Employee employee) {
        // Set timestamps
        employee.setCreatedOn(Helper.getCurrentTimeStamp());
        employee.setUpdatedOn(Helper.getCurrentTimeStamp());

        // Find and set branch
        if (employee.getBranch() != null && employee.getBranch().getId() != null) {
            BranchMaster branchMaster = branchMasterRepository.findById(employee.getBranch().getId())
                    .orElseThrow(() -> new RuntimeException("Branch Not Found"));
            employee.setBranch(branchMaster);
        }

        employee.setActive(false);

        // Encode the password before saving
        employee.setPassword(passwordEncoder.encode(employee.getPassword()));

        // Save the employee
        return employeeRepository.save(employee);
    }

    @Override
    @Transactional
    public Employee save(Employee employee) {
        // Set timestamps
        employee.setCreatedOn(Helper.getCurrentTimeStamp());
        employee.setUpdatedOn(Helper.getCurrentTimeStamp());

        // Find and set branch
        if (employee.getBranch() != null && employee.getBranch().getId() != null) {
            BranchMaster branchMaster = branchMasterRepository.findById(employee.getBranch().getId())
                    .orElseThrow(() -> new RuntimeException("Branch Not Found"));
            employee.setBranch(branchMaster);
        }

        // Find and set department
        if (employee.getDepartment() != null && employee.getDepartment().getId() != null) {
            DepartmentMaster department = departmentMasterRepository.findById(employee.getDepartment().getId())
                    .orElseThrow(() -> new RuntimeException("Department Not Found"));
            employee.setDepartment(department);
        }

        employee.setActive(true);

        // Encode the password before saving
        employee.setPassword(passwordEncoder.encode(employee.getPassword()));

        // Save the employee
        return employeeRepository.save(employee);
    }

    @Override
    public Employee findByEmail(String email) {
        return employeeRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Employee not found with email: " + email));
    }

    @Override
    public void deleteByIdEmployee(Integer id) {
        employeeRepository.deleteById(id);
    }

    @Override
    public List<Employee> findAllEmployee() {
        return employeeRepository.findAll();
    }

    @Override
    public Employee findById(Integer id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found", "Id", id));
    }

    @Override
    public void updateEmployeeStatus(Integer id, boolean isActive) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));
        employee.setActive(isActive);
        employee.setUpdatedOn(Helper.getCurrentTimeStamp());
        employeeRepository.save(employee);
    }

    @Override
    public void updateEmployeeRoleById(Integer id, Integer roleId) {
        Optional<Employee> optionalEmployee = employeeRepository.findById(id);

        if (optionalEmployee.isEmpty()) {
            throw new RuntimeException("Employee with ID " + id + " not found.");
        }

        Employee employee = optionalEmployee.get();
        Optional<RoleMaster> optionalRole = roleMasterRepository.findById(roleId);

        if (optionalRole.isEmpty()) {
            throw new RuntimeException("Role with ID " + roleId + " not found.");
        }

        RoleMaster newRole = optionalRole.get();

        // Check if the new role is 'admin' and if the employee's branch already has an admin
        if (newRole.getRole().equalsIgnoreCase("ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndBranch(newRole, employee.getBranch());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already an admin assigned to this branch.");
            }
        }

        if (newRole.getRole().equalsIgnoreCase("BRANCH ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndBranch(newRole, employee.getBranch());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already an admin assigned to this branch.");
            }
        }
        if (newRole.getRole().equalsIgnoreCase("DEPARTMENT ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndDepartment(newRole, employee.getDepartment());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already a Department admin assigned to this department.");
            }
        }

        // Assign the role to the employee and update the employee
        employee.setRole(newRole);
        employee.setActive(true);
        employee.setUpdatedOn(Helper.getCurrentTimeStamp());

        // Save the updated employee with the new role
        employeeRepository.save(employee);
    }

    @Override
    public void updateEmployeeRoleByEmail(String email, Integer roleId) {
        Optional<Employee> optionalEmployee = employeeRepository.findByEmail(email);

        if (optionalEmployee.isEmpty()) {
            throw new RuntimeException("Employee with email " + email + " not found.");
        }

        Employee employee = optionalEmployee.get();
        Optional<RoleMaster> optionalRole = roleMasterRepository.findById(roleId);

        if (optionalRole.isEmpty()) {
            throw new RuntimeException("Role with ID " + roleId + " not found.");
        }

        RoleMaster newRole = optionalRole.get();

        // Check if the new role is 'admin' and if the employee's branch already has an admin
        if (newRole.getRole().equalsIgnoreCase("ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndBranch(newRole, employee.getBranch());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already an admin assigned to this ");
            }
        }
        if (newRole.getRole().equalsIgnoreCase("BRANCH ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndBranch(newRole, employee.getBranch());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already an Branch admin assigned to this branch.");
            }
        }
        if (newRole.getRole().equalsIgnoreCase("DEPARTMENT ADMIN")) {
            Optional<Employee> existingAdmin = employeeRepository.findByRoleAndDepartment(newRole, employee.getDepartment());
            if (existingAdmin.isPresent() && !existingAdmin.get().getId().equals(employee.getId())) {
                throw new RuntimeException("There is already a Department admin assigned to this department.");
            }
        }


        // Assign the role to the employee and update the employee
        employee.setRole(newRole);
        employee.setUpdatedOn(Helper.getCurrentTimeStamp());

        // Save the updated employee with the new role
        employeeRepository.save(employee);
    }

    @Override
    public List<EmployeeDTO> findEmployeesByBranch(BranchMaster branch) {
        List<Employee> employees = employeeRepository.findByBranch(branch);
        return employees.stream()
                .map(this::mapToDTO) // Assuming `mapToDTO` method exists in the service
                .toList();
    }


    @Override
    public List<Employee> getEmployeesByRoleIsNullById(Integer id) {
        return employeeRepository.findByIdAndRoleIsNull(id);
    }

    @Override
    public List<Employee> getEmployeesByRoleIsNull() {
        return employeeRepository.findByRoleIsNull();
    }

    @Override
    public List<Employee> getAllWithoutNullRole() {
        return employeeRepository.findAllByRoleIsNotNull();
    }

    @Override
    public long countEmployeesByRoleNull() {
        return employeeRepository.countByRoleIsNull();
    }

    @Override
    public long countEmployeesByRoleNotNull() {
        return employeeRepository.countByRoleIsNotNull();
    }

    @Override
    public long countEmployeesByRole(String roleName) {
        RoleMaster role = roleMasterRepository.findByRole(roleName)
                .orElseThrow(() -> new RuntimeException("Role not found: " + roleName));
        return employeeRepository.countByRole(role);
    }

    @Override
    public List<Employee> findEmployeesByRole(String roleName) {
        RoleMaster role = roleMasterRepository.findByRole(roleName)
                .orElseThrow(() -> new RuntimeException("Role not found: " + roleName));
        return employeeRepository.findByRole(role);
    }

    @Override
    public void changePassword(String email, String currentPassword, String newPassword) {
        Employee employee = findByEmail(email);
        if (employee == null) {
            throw new RuntimeException("Employee not found with email: " + email);
        }

        // Verify current password
        if (!passwordEncoder.matches(currentPassword, employee.getPassword())) {
            throw new RuntimeException("Current password is incorrect");
        }

        // Set the new password (make sure to encode it)
        employee.setPassword(passwordEncoder.encode(newPassword));
        employeeRepository.save(employee);
    }

    @Override
    public List<Employee> findEmployeesWithNullRoleByBranch(BranchMaster branch) {
        return employeeRepository.findByRoleIsNullAndBranch(branch);
    }

    @Override
    public EmployeeDTO mapToDTO(Employee employee) {
        if (employee == null) return null;

        EmployeeDTO dto = new EmployeeDTO();
        dto.setId(employee.getId());
        dto.setEmployeeId(employee.getEmployeeId());
        dto.setName(employee.getName());
        dto.setEmail(employee.getEmail());
        dto.setBranch(employee.getBranch());
        dto.setMobile(employee.getMobile());
        dto.setActive(employee.isActive());
        dto.setCreatedOn(employee.getCreatedOn());
        dto.setUpdatedOn(employee.getUpdatedOn());
        dto.setDepartment(employee.getDepartment());
        dto.setRole(employee.getRole());

        // Handle createdBy and updatedBy with limited mapping or null-check
        if (employee.getCreatedBy() != null) {
            EmployeeDTO createdByDTO = new EmployeeDTO();
            createdByDTO.setId(employee.getCreatedBy().getId());
            createdByDTO.setName(employee.getCreatedBy().getName());
            dto.setCreatedBy(createdByDTO);
        }

        if (employee.getUpdatedBy() != null) {
            EmployeeDTO updatedByDTO = new EmployeeDTO();
            updatedByDTO.setId(employee.getUpdatedBy().getId());
            updatedByDTO.setName(employee.getUpdatedBy().getName());
            dto.setUpdatedBy(updatedByDTO);
        }

        return dto;
    }



    @Override
    public List<Employee> findEmployeesWithNullRole() {
        return employeeRepository.findByRoleIsNull();
    }

    @Override
    public List<Employee> findEmployeesByDepartment(DepartmentMaster department) {
        if (department == null) {
            throw new IllegalArgumentException("Department cannot be null");
        }

        return employeeRepository.findByDepartment(department);
    }

    @Override
    public List<Employee> findEmployeesWithNullRoleByDepartment(DepartmentMaster department) {
        return employeeRepository.findByRoleIsNullAndDepartment(department);
    }

    @Override
    public List<EmployeeResponse> getFilteredEmployees(Integer departmentMasterBranchId, Integer departmentMasterId, Boolean status, Timestamp startDate, Timestamp endDate) {

        List<Employee> employees = employeeRepository.findByFilters(departmentMasterBranchId, departmentMasterId, status, startDate, endDate);

        return employees.stream().map(employee -> {
            EmployeeResponse response = new EmployeeResponse();

            // Handle null checks and provide default values
            response.setId(employee != null && employee.getId() != null ? employee.getId() : -1);
            response.setName(employee != null && employee.getName() != null ? employee.getName() : "No Data");
            response.setBranchName(employee != null && employee.getBranch() != null && employee.getBranch().getName() != null
                    ? employee.getBranch().getName()
                    : "No Data");
            response.setDepartmentName(employee != null && employee.getDepartment() != null && employee.getDepartment().getName() != null
                    ? employee.getDepartment().getName()
                    : "No Data");
            response.setRoleName(employee != null && employee.getRole() != null && employee.getRole().getRole() != null
                    ? employee.getRole().getRole()
                    : "No Data");
            response.setStatus(employee != null && employee.isActive() ? "active" : "inactive");
            response.setCreateDate(employee != null && employee.getCreatedOn() != null ? employee.getCreatedOn() : null); // Keep null for timestamp
            response.setMobile(employee != null && employee.getMobile() != null ? employee.getMobile() : "No Data");
            response.setEmail(employee != null && employee.getEmail() != null ? employee.getEmail() : "No Data");

            return response;
        }).toList();
    }

}

