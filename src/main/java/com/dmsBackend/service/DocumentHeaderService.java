package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.DocApprovalStatus;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.DocFilterRequest;
import com.dmsBackend.response.DocumentResponse;
import com.dmsBackend.response.MessageResponse;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.OutputStream;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface DocumentHeaderService {

    DocumentHeader saveDocumentHeader(DocumentHeader documentHeader);

//    DocumentHeader updateDocumentHeader(Integer id, DocumentHeader updatedDocument);

    DocumentHeader findDocumentHeaderById(Integer id);

    List<DocumentHeader> findAllDocumentHeaders();

    void deleteByIdDocumentHeader(Integer id);

    DocumentHeader updateApprovalStatus(Integer id, DocApprovalStatus status, String rejectionReason, Integer employeeId);

    Optional<DocumentHeader> getDocumentByQrPath(String qrPath);

    byte[] downloadQrCode(String qrPath) throws Exception;

    ApiResponse<MessageResponse> updateDocumentHeader(DocumentHeader documentHeader, List<String> filePaths);

    DocumentHeader updateActiveStatus(Integer id, boolean isActive);

    List<DocumentHeader> getAllApproved();

    List<DocumentHeader> getAllRejected();

    List<DocumentHeader> getAllPending();

    List<DocumentHeader> getAllApprovedByEmployeeId(Integer employeeId);

    List<DocumentHeader> getAllRejectedByEmployeeId(Integer employeeId);

    List<DocumentHeader> getAllPendingByEmployeeId(Integer employeeId);

    List<DocumentHeader> findAllDocumentHeadersByEmployeeId(Integer employeeId);

    //  Admin
    List<DocumentHeader> findAllRejectedByActionEmployeeId(Integer employeeId);

    List<DocumentHeader> findAllApprovedByActionEmployeeId(Integer employeeId);



    //For Count

    long countApprovedDocuments();

    long countRejectedDocuments();

    long countPendingDocuments();

    long countApprovedDocumentsByEmployeeId(Integer employeeId);

    long countRejectedDocumentsByEmployeeId(Integer employeeId);

    long countPendingDocumentsByEmployeeId(Integer employeeId);

    long countDocumentHeadersByEmployeeId(Integer employeeId);

    long countRejectedByActionEmployeeId(Integer employeeId);

    long countApprovedByActionEmployeeId(Integer employeeId);

    //For Graph
    Map<String, Object> countAllDocumentsByIdWithMonth(Integer employeeId, Timestamp startDate, Timestamp endDate);

    Map<String, Object> getApprovalSummaryByEmployeeId(Integer employeeId);


    public List<DocumentHeader> getPendingDocumentsByBranch(Integer branchId);

    //List<DocumentHeader> getApprovedDocumentsByBranchAdmin(Integer userId);

    public List<DocumentHeader> findApprovedDocumentsByBranchAdmin(Integer employeeId);

    List<DocumentHeader> getAllPendingDocuments();

    // List<DocumentHeader> getPendingDocumentsForAllBranches();


//    DocumentHeader getDocumentHeaderById(Integer headerId);

    Long countDocumentHeadersByBranchId(Integer branch);
    Long countPendingDocumentsByBranchId(Integer branch);
    Long countApprovedByBranchId(Integer branch);
    Long countRejectedByBranchId(Integer branch);

    public List<DocumentHeader> searchDocuments(String fileNo, String title, String subject, String version,
                                                Integer categoryId, Integer branchId, Integer departmentId,
                                                Integer yearId);

    List<DocumentHeader> getPendingDocumentsByDepartment(Integer departmentId);

    List<DocumentResponse> getFilteredDocuments(Integer categoryId, DocApprovalStatus approvalStatus,
                                                Timestamp startDate, Timestamp endDate,
                                                Integer branchId, Integer departmentId);


//    void exportDocuments(DocFilterRequest request, HttpServletResponse response) throws IOException;

    List<DocumentResponse> getFilteredDocumentsById(Integer categoryId, DocApprovalStatus approvalStatus,
                                                    Timestamp startDate, Timestamp endDate,
                                                    Integer branchId, Integer departmentId, Integer employeeId);

    long countDocumentHeadersByDepartmentId(Integer departmentId);

    long countPendingDocumentsByDepartmentId(Integer departmentId);

    long countApprovedByDepartmentId(Integer departmentId);

    long countRejectedByDepartmentId(Integer departmentId);


    Map<String, Object> getMonthlyApprovalSummary(String queryType, Integer departmentOrBranchId);

    Map<String, Object> getTotalMonthlySummary();

//    void exportToPDF(
//            OutputStream outputStream,
//            List<DocumentResponse> documents,
//            String status,
//            String categoryName,
//            String department,
//            String branch,
//            String fromDate,
//            String toDate) throws Exception;

//    void exportToExcel(OutputStream outputStream, List<DocumentResponse> documents) throws Exception;

    void exportDocuments(OutputStream outputStream, DocFilterRequest filterRequest) throws Exception;

    void exportDocumentsById(OutputStream outputStream, DocFilterRequest filterRequest) throws Exception;
}
