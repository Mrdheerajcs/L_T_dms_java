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

import java.util.List;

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

    @Autowired
    FilesTypeMasterRepository filesTypeMasterRepository;

    @Autowired
    private UserApplicationRepository userApplicationRepository;

    @Autowired
    private MasTemplateRepo masTemplateRepo;

    @Autowired
    private  LanguageMasterRepository languageMasterRepository;

    @Override
    public DashboardResponse getAllUsers(String employeeId) {
        DashboardResponse dashboardResponse = new DashboardResponse();

        // Convert employeeId from String to Integer
        Integer empId = Integer.parseInt(employeeId);

        // Find employee
        Employee employee = employeeRepository.findById(empId).orElseThrow(() -> new RuntimeException("Employee not found"));

        // Extract branch and department IDs (nullable)
        Integer branchId = employee.getBranch() != null ? employee.getBranch().getId() : null;
        Integer departmentId = employee.getDepartment() != null ? employee.getDepartment().getId() : null;

        // Set general counts (unchanged)
        dashboardResponse.setTotalUser(employeeRepository.count());
        dashboardResponse.setTotalDocument(documentHeaderRepository.count());
        dashboardResponse.setPendingDocument(documentDetailRepository.count());
        dashboardResponse.setStorageUsed(documentDetailRepository.count());
        dashboardResponse.setTotalBranches(branchMasterRepository.count());
        dashboardResponse.setTotalFilesType(filesTypeMasterRepository.count());
        dashboardResponse.setTotalDepartment(departmentMasterRepository.count());
        dashboardResponse.setTotalRoles(roleMasterRepository.count());
        dashboardResponse.setDocumentType(typeMasterRepository.count());
        dashboardResponse.setAnnualYear(yearMasterRepository.count());
        dashboardResponse.setTotalCategories(categoryMasterRepository.count());
        dashboardResponse.setTotalApprovedDocuments(documentHeaderService.countApprovedDocuments());//
        dashboardResponse.setTotalRejectedDocuments(documentHeaderService.countRejectedDocuments());//
        dashboardResponse.setTotalPendingDocuments(documentHeaderService.countPendingDocuments());//
        dashboardResponse.setTotalNullEmployeeType(employeeService.countEmployeesByRoleNull());
        dashboardResponse.setTotalLanguage(languageMasterRepository.count());

        dashboardResponse.setTotalUserApplications(userApplicationRepository.count());
        dashboardResponse.setTotalTemplate(masTemplateRepo.count());

        // User-specific counts
        long createdByCount = employeeRepository.countByCreatedById(empId);
        dashboardResponse.setCreatedByCount(createdByCount);

        long pendingCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatusIn(empId, List.of(DocApprovalStatus.PENDING,DocApprovalStatus.PARTIALLY_PENDING));//
        long approvedCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatusIn(empId, List.of(DocApprovalStatus.APPROVED,DocApprovalStatus.PARTIALLY_APPROVED));//
        long rejectedCount = documentHeaderRepository.countByEmployeeIdAndApprovalStatusIn(empId, List.of(DocApprovalStatus.REJECTED,DocApprovalStatus.PARTIALLY_REJECT));//

        dashboardResponse.setPendingDocsbyid(pendingCount);
        dashboardResponse.setApprovedDocsbyid(approvedCount);
        dashboardResponse.setRejectedDocsbyid(rejectedCount);

        List<DocApprovalStatus> approvalStatuses = List.of(
                DocApprovalStatus.APPROVED,
                DocApprovalStatus.PARTIALLY_APPROVED
        );

        long approvedActiveByEmp =
                documentHeaderRepository
                        .countDistinctByEmployee_IdAndApprovalStatusInAndDocumentDetails_IsDeletedFalse(
                                empId,
                                approvalStatuses
                        );

        long approvedTrashByEmp =
                documentHeaderRepository
                        .countDistinctByEmployee_IdAndApprovalStatusInAndDocumentDetails_IsDeletedTrue(
                                empId,
                                approvalStatuses
                        );

        dashboardResponse.setApprovedDocsbyid(approvedActiveByEmp);
        dashboardResponse.setTrashApprovedDocsById(approvedTrashByEmp);


        // Determine which counts to set based on branch and department
        if (branchId != null) {
            // Branch-specific counts
            dashboardResponse.setBranchUser(employeeRepository.countByBranchId(branchId));
            dashboardResponse.setDepartmentCountForBranch(departmentMasterRepository.countByBranchId(branchId));
            dashboardResponse.setNullRoleEmployeeCountForBranch(employeeRepository.countByBranchIdAndRoleIsNull(branchId));

            // Branch-specific document counts
            dashboardResponse.setTotalDocumentsById(documentHeaderService.countDocumentHeadersByBranchId(branchId));
            dashboardResponse.setTotalPendingDocumentsById(documentHeaderService.countPendingDocumentsByBranchId(branchId));//
            dashboardResponse.setTotalApprovedStatusDocById(documentHeaderService.countApprovedByBranchId(branchId));//
            dashboardResponse.setTotalRejectedStatusDocById(documentHeaderService.countRejectedByBranchId(branchId));//
            if (branchId != null) {

                dashboardResponse.setBranchUser(
                        employeeRepository.countByBranchId(branchId)
                );

                dashboardResponse.setDepartmentCountForBranch(
                        departmentMasterRepository.countByBranchId(branchId)
                );

                dashboardResponse.setNullRoleEmployeeCountForBranch(
                        employeeRepository.countByBranchIdAndRoleIsNull(branchId)
                );

                long branchApprovedActive =
                        documentHeaderRepository
                                .countDistinctByEmployee_BranchAndApprovalStatusInAndDocumentDetails_IsDeletedFalse(
                                        employee.getBranch(),
                                        approvalStatuses
                                );

                long branchApprovedTrash =
                        documentHeaderRepository
                                .countDistinctByEmployee_BranchAndApprovalStatusInAndDocumentDetails_IsDeletedTrue(
                                        employee.getBranch(),
                                        approvalStatuses
                                );

                dashboardResponse.setTotalApprovedStatusDocById(branchApprovedActive);
                dashboardResponse.setTrashApprovedDocsByBranch(branchApprovedTrash);
            }

        }

        if (departmentId != null) {
            // Department-specific counts
            dashboardResponse.setDepartmentUser(employeeRepository.countByDepartmentId(departmentId));
            dashboardResponse.setNullRoleEmployeeCountForDepartment(employeeRepository.countByDepartmentIdAndRoleIsNull(departmentId));

            // Department-specific document counts
            dashboardResponse.setTotalDocumentsByDepartmentId(documentHeaderService.countDocumentHeadersByDepartmentId(departmentId));
            dashboardResponse.setTotalPendingDocumentsByDepartmentId(documentHeaderService.countPendingDocumentsByDepartmentId(departmentId));//
            dashboardResponse.setTotalApprovedStatusDocByDepartmentId(documentHeaderService.countApprovedByDepartmentId(departmentId));//
            dashboardResponse.setTotalRejectedStatusDocByDepartmentId(documentHeaderService.countRejectedByDepartmentId(departmentId));//

            if (departmentId != null) {

                dashboardResponse.setDepartmentUser(
                        employeeRepository.countByDepartmentId(departmentId)
                );

                dashboardResponse.setNullRoleEmployeeCountForDepartment(
                        employeeRepository.countByDepartmentIdAndRoleIsNull(departmentId)
                );

                long deptApprovedActive =
                        documentHeaderRepository
                                .countDistinctByEmployee_DepartmentAndApprovalStatusInAndDocumentDetails_IsDeletedFalse(
                                        employee.getDepartment(),
                                        approvalStatuses
                                );

                long deptApprovedTrash =
                        documentHeaderRepository
                                .countDistinctByEmployee_DepartmentAndApprovalStatusInAndDocumentDetails_IsDeletedTrue(
                                        employee.getDepartment(),
                                        approvalStatuses
                                );

                dashboardResponse.setTotalApprovedStatusDocByDepartmentId(deptApprovedActive);
                dashboardResponse.setTrashApprovedDocsByDepartment(deptApprovedTrash);
            }

        }


        // If both branch and department are null, set total counts
        if (branchId == null && departmentId == null) {
            // Total user counts
            dashboardResponse.setBranchUser(employeeRepository.count());
            dashboardResponse.setDepartmentUser(employeeRepository.count());
            dashboardResponse.setNullRoleEmployeeCountForBranch(employeeRepository.countByRoleIsNull());
            dashboardResponse.setNullRoleEmployeeCountForDepartment(employeeRepository.countByRoleIsNull());

            // Total document counts
            dashboardResponse.setTotalDocumentsById(documentHeaderRepository.count());
            dashboardResponse.setTotalDocumentsByDepartmentId(documentHeaderRepository.count());
            dashboardResponse.setTotalPendingDocumentsById(documentHeaderService.countPendingDocuments());//
            dashboardResponse.setTotalPendingDocumentsByDepartmentId(documentHeaderService.countPendingDocuments());//
            dashboardResponse.setTotalApprovedStatusDocById(documentHeaderService.countApprovedDocuments());//
            dashboardResponse.setTotalApprovedStatusDocByDepartmentId(documentHeaderService.countApprovedDocuments());//
            dashboardResponse.setTotalRejectedStatusDocById(documentHeaderService.countRejectedDocuments());//
            dashboardResponse.setTotalRejectedStatusDocByDepartmentId(documentHeaderService.countRejectedDocuments());//

            if (branchId == null && departmentId == null) {

                long adminApprovedActive =
                        documentHeaderRepository
                                .countDistinctByApprovalStatusInAndDocumentDetails_IsDeletedFalse(
                                        approvalStatuses
                                );

                long adminApprovedTrash =
                        documentHeaderRepository
                                .countDistinctByApprovalStatusInAndDocumentDetails_IsDeletedTrue(
                                        approvalStatuses
                                );

                dashboardResponse.setTotalApprovedDocuments(adminApprovedActive);
                dashboardResponse.setTrashApprovedDocsById(adminApprovedTrash);
            }

        }

        return dashboardResponse;
    }
}