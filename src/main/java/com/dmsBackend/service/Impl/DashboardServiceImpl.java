package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.DocApprovalStatus;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.DashboardResponse;
import com.dmsBackend.service.DashboardService;
import com.dmsBackend.service.DocumentHeaderService;
import com.dmsBackend.service.EmployeeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DashboardServiceImpl implements DashboardService {

    @Autowired
    EmployeeRepository employeeRepository;

    @Autowired
    DocumentHeaderService documentHeaderService;

    @Autowired
    EmployeeService employeeService;

    @Autowired
    DocumentDetailsRepository documentDetailRepository;

    @Autowired
    DocumentHeaderRepository documentHeaderRepository;

    @Autowired
    BranchMasterRepository branchMasterRepository;

    @Autowired
    CategoryMasterRepository categoryMasterRepository;

    @Autowired
    DepartmentMasterRepository departmentMasterRepository;

    @Autowired
    RoleMasterRepository roleMasterRepository;

    @Autowired
    TypeMasterRepository typeMasterRepository;

    @Autowired
    YearMasterRepository yearMasterRepository;

    @Override
    public DashboardResponse getAllUsers(String employeeId) {
        DashboardResponse dashboardResponse = new DashboardResponse();

        // Convert employeeId from String to Integer
        Integer empId = Integer.parseInt(employeeId);

        // Find employee and branch ID
        Employee employee = employeeRepository.findById(empId).orElseThrow(() -> new RuntimeException("Employee not found"));
        Integer branchId = employee.getBranch().getId();

        // Check if department is null and use branch-wise counts
        Integer departmentId = null;
        if (employee.getDepartment() != null) {
            departmentId = employee.getDepartment().getId();
        }

        // Set general counts (unchanged)
        dashboardResponse.setTotalUser(employeeRepository.count());
        dashboardResponse.setTotalDocument(documentHeaderRepository.count());
        dashboardResponse.setPendingDocument(documentDetailRepository.count());
        dashboardResponse.setStorageUsed(documentDetailRepository.count());
        dashboardResponse.setTotalBranches(branchMasterRepository.count());
        dashboardResponse.setTotalDepartment(departmentMasterRepository.count());
        dashboardResponse.setTotalRoles(roleMasterRepository.count());
        dashboardResponse.setDocumentType(typeMasterRepository.count());
        dashboardResponse.setAnnualYear(yearMasterRepository.count());
        dashboardResponse.setTotalCategories(categoryMasterRepository.count());
        dashboardResponse.setTotalApprovedDocuments(documentHeaderService.countApprovedDocuments());
        dashboardResponse.setTotalRejectedDocuments(documentHeaderService.countRejectedDocuments());
        dashboardResponse.setTotalPendingDocuments(documentHeaderService.countPendingDocuments());
        dashboardResponse.setTotalNullEmployeeType(employeeService.countEmployeesByRoleNull());


        //user
        long createdByCount = employeeRepository.countByCreatedById(empId);
        dashboardResponse.setCreatedByCount(createdByCount);

        long pendingCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatus(empId, DocApprovalStatus.PENDING);
        long approvedCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatus(empId, DocApprovalStatus.APPROVED);
        long rejectedCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatus(empId, DocApprovalStatus.REJECTED);

        dashboardResponse.setPendingDocsbyid(pendingCount);
        dashboardResponse.setApprovedDocsbyid(approvedCount);
        dashboardResponse.setRejectedDocsbyid(rejectedCount);

        // Set branch-specific counts
        dashboardResponse.setBranchUser(employeeRepository.countByBranchId(branchId));
        dashboardResponse.setDepartmentCountForBranch(departmentMasterRepository.countByBranchId(branchId));
        dashboardResponse.setNullRoleEmployeeCountForBranch(employeeRepository.countByBranchIdAndRoleIsNull(branchId));

        // Set branch-specific document counts
        dashboardResponse.setTotalDocumentsById(documentHeaderService.countDocumentHeadersByBranchId(branchId));
        dashboardResponse.setTotalPendingDocumentsById(documentHeaderService.countPendingDocumentsByBranchId(branchId));
        dashboardResponse.setTotalApprovedStatusDocById(documentHeaderService.countApprovedByBranchId(branchId));
        dashboardResponse.setTotalRejectedStatusDocById(documentHeaderService.countRejectedByBranchId(branchId));

        // Department-specific counts (with null check)
        if (departmentId != null) {
            dashboardResponse.setDepartmentUser(employeeRepository.countByDepartmentId(departmentId));
            dashboardResponse.setNullRoleEmployeeCountForDepartment(employeeRepository.countByDepartmentIdAndRoleIsNull(departmentId));

            // Department-specific document counts
            dashboardResponse.setTotalDocumentsByDepartmentId(documentHeaderService.countDocumentHeadersByDepartmentId(departmentId));
            dashboardResponse.setTotalPendingDocumentsByDepartmentId(documentHeaderService.countPendingDocumentsByDepartmentId(departmentId));
            dashboardResponse.setTotalApprovedStatusDocByDepartmentId(documentHeaderService.countApprovedByDepartmentId(departmentId));
            dashboardResponse.setTotalRejectedStatusDocByDepartmentId(documentHeaderService.countRejectedByDepartmentId(departmentId));
        } else {
            // Fallback to branch-wise counts if department is null
            dashboardResponse.setDepartmentUser(employeeRepository.countByBranchId(branchId));
            dashboardResponse.setNullRoleEmployeeCountForDepartment(employeeRepository.countByBranchIdAndRoleIsNull(branchId));

            // Fallback document counts
            dashboardResponse.setTotalDocumentsByDepartmentId(documentHeaderService.countDocumentHeadersByBranchId(branchId));
            dashboardResponse.setTotalPendingDocumentsByDepartmentId(documentHeaderService.countPendingDocumentsByBranchId(branchId));
            dashboardResponse.setTotalApprovedStatusDocByDepartmentId(documentHeaderService.countApprovedByBranchId(branchId));
            dashboardResponse.setTotalRejectedStatusDocByDepartmentId(documentHeaderService.countRejectedByBranchId(branchId));
        }

        return dashboardResponse;
    }
}