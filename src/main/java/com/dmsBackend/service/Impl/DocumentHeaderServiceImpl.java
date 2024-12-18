package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceConflictException;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.*;
import com.dmsBackend.service.BranchMasterService;
import com.dmsBackend.service.DocumentDetailsService;
import com.dmsBackend.service.DocumentHeaderService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class DocumentHeaderServiceImpl implements DocumentHeaderService {

    private final DocumentHeaderRepository documentHeaderRepository;
    private final CategoryMasterRepository categoryMasterRepository;

    @Autowired
    private PDFGenerator pdfGenerator;

    @Autowired
    private ExcelsGenerator excelGenerator;

    private final YearMasterRepository yearMasterRepository;
    private final EmployeeRepository employeeRepository;
    @Autowired
    private BranchMasterService branchMasterService;

    @Autowired
    private DocumentDetailsService documentDetailsService;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final DepartmentMasterRepository departmentMasterRepository;
    private final BranchMasterRepository branchMasterRepository;

    @Autowired
    private QRCodeGenerator qrCodeGenerator;

    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    @Autowired
    public DocumentHeaderServiceImpl(DocumentHeaderRepository documentHeaderRepository,
                                     DepartmentMasterRepository departmentMasterRepository,
                                     BranchMasterRepository branchMasterRepository,
                                     CategoryMasterRepository categoryMasterRepository,
                                     YearMasterRepository yearMasterRepository,
                                     EmployeeRepository employeeRepository,
                                     DocumentDetailsRepository documentDetailsRepository) {
        this.documentHeaderRepository = documentHeaderRepository;
        this.departmentMasterRepository = departmentMasterRepository;
        this.branchMasterRepository =branchMasterRepository;
        this.categoryMasterRepository = categoryMasterRepository;
        this.yearMasterRepository = yearMasterRepository;
        this.employeeRepository = employeeRepository;
        this.documentDetailsRepository = documentDetailsRepository;
    }


    // =============================================== Document Post, Put & Delete Operations =================================================== //

    //Save Document
    public DocumentHeader saveDocumentHeader(DocumentHeader documentHeader) {
        // Check for existing document
        Optional<DocumentHeader> existingDocument = documentHeaderRepository.findByFileNo(documentHeader.getFileNo());
        if (existingDocument.isPresent()) {
            throw new ResourceConflictException("Document with fileNo " + documentHeader.getFileNo() + " already exists");
        }

        // Validate and set CategoryMaster
        if (documentHeader.getCategoryMaster() != null && documentHeader.getCategoryMaster().getId() != null) {
            CategoryMaster categoryMaster = categoryMasterRepository.findById(documentHeader.getCategoryMaster().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("CategoryMaster not found with id " + documentHeader.getCategoryMaster().getId()));
            documentHeader.setCategoryMaster(categoryMaster);
        } else {
            throw new IllegalArgumentException("CategoryMaster ID must not be null");
        }

        // Validate and set YearMaster
        if (documentHeader.getYearMaster() != null && documentHeader.getYearMaster().getId() != null) {
            YearMaster yearMaster = yearMasterRepository.findById(documentHeader.getYearMaster().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("YearMaster not found with id " + documentHeader.getYearMaster().getId()));
            documentHeader.setYearMaster(yearMaster);
        } else {
            throw new IllegalArgumentException("YearMaster ID must not be null");
        }

        // Set default values
        Timestamp now = new Timestamp(System.currentTimeMillis());
        documentHeader.setCreatedOn(now);
        documentHeader.setUpdatedOn(now);
        documentHeader.setActive(true);
        documentHeader.setApprovalStatus(DocApprovalStatus.PENDING);
        documentHeader.setRejectionReason(null);
        documentHeader.setApprovalStatusOn(null);
        documentHeader.setEmployeeBy(null);

        // Save DocumentHeader temporarily to get the ID
        DocumentHeader savedDocumentHeader = documentHeaderRepository.save(documentHeader);

        try {
            // Generate and set QR code path
            String qrCodePath = qrCodeGenerator.generateQRCodeForDocument(savedDocumentHeader);
            savedDocumentHeader.setQrPath(qrCodePath);
        } catch (RuntimeException e) {
            System.err.println("QR Code generation failed: " + e.getMessage());
            savedDocumentHeader.setQrPath(null);
        }

        // Save the updated DocumentHeader with QR path
        return documentHeaderRepository.save(savedDocumentHeader);
    }


    @Override
    public Optional<DocumentHeader> getDocumentByQrPath(String qrPath) {
        return documentHeaderRepository.findByQrPath(qrPath);
    }

    @Override
    public byte[] downloadQrCode(String qrPath) throws Exception {
        Path path = Paths.get(qrPath);
        if (!Files.exists(path)) {
            throw new Exception("QR Code file not found at path: " + qrPath);
        }
        return Files.readAllBytes(path);
    }

    //Update Document
//    @Override
//    public DocumentHeader updateDocumentHeader(Integer id, DocumentHeader updatedDocument) {
//        DocumentHeader existingDocument = documentHeaderRepository.findById(id)
//                .orElseThrow(() -> new ResourceNotFoundException("DocumentHeader not found with id " + id));
//
//        existingDocument.setFileNo(updatedDocument.getFileNo());
//        existingDocument.setTitle(updatedDocument.getTitle());
//        existingDocument.setSubject(updatedDocument.getSubject());
//        existingDocument.setVersion(updatedDocument.getVersion());
//        existingDocument.setCategoryMaster(updatedDocument.getCategoryMaster());
//        existingDocument.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
//
//        return documentHeaderRepository.save(existingDocument);
//    }


    @Override
    @Transactional
    public ApiResponse<MessageResponse> updateDocumentHeader(DocumentHeader documentHeader, List<String> filePaths) {
        MessageResponse msg = new MessageResponse();


        // Check if the document exists
        DocumentHeader existingDocument = documentHeaderRepository.findById(documentHeader.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id " + documentHeader.getId()));

        // Update `updatedOn` timestamp
        existingDocument.setUpdatedOn(Timestamp.from(Instant.now()));

        // Validate and set CategoryMaster
        if (documentHeader.getCategoryMaster() == null || documentHeader.getCategoryMaster().getId() == null) {
            throw new IllegalArgumentException("CategoryMaster ID must not be null");
        }

        // Fetch and set CategoryMaster
        CategoryMaster categoryMaster = categoryMasterRepository.findById(documentHeader.getCategoryMaster().getId())
                .orElseThrow(() -> new ResourceNotFoundException("CategoryMaster not found with id " + documentHeader.getCategoryMaster().getId()));

        existingDocument.setCategoryMaster(categoryMaster);

//year
        if (documentHeader.getYearMaster() == null || documentHeader.getYearMaster().getId() == null) {
            throw new IllegalArgumentException("CategoryMaster ID must not be null");
        }

        // Fetch and set CategoryMaster
        YearMaster yearMaster = yearMasterRepository.findById(documentHeader.getYearMaster().getId())
                .orElseThrow(() -> new ResourceNotFoundException("CategoryMaster not found with id " + documentHeader.getYearMaster().getId()));

        existingDocument.setYearMaster(yearMaster);

        // Update other fields
        existingDocument.setFileNo(documentHeader.getFileNo());
        existingDocument.setTitle(documentHeader.getTitle());
        existingDocument.setSubject(documentHeader.getSubject());
        existingDocument.setVersion(documentHeader.getVersion());
        List<DocumentDetails> files=documentDetailsService.updateFileDetails(categoryMaster, yearMaster,  existingDocument, filePaths);
      existingDocument.setDocumentDetails(files);
      existingDocument.setApprovalStatus(DocApprovalStatus.PENDING);
//        documentDetailsRepository.deleteByDocumentHeader(existingDocument);
//        // Handle file paths
//        if (filePaths != null) {
//            List<DocumentDetails> files=new ArrayList<>();
//            for(String path:filePaths){
//                DocumentDetails file=new DocumentDetails();
//                file.setPath(path);
//                file.setDocName(path.substring(path.lastIndexOf("/")+1));
//                file.setUpdatedOn(Timestamp.from(Instant.now()));
//                file.setDocumentHeader(existingDocument);
//                file.setCreatedOn(Timestamp.from(Instant.now()));
//                documentDetailsRepository.save(file);
//                files.add(file);
//            }
//
//        }

        // Save updated document and handle possible exceptions
        try {
            documentHeaderRepository.save(existingDocument);
        } catch (Exception ex) {
            msg.setMsg("Update Document Unsuccessful");
            return ResponseUtils.createFailureResponse(msg, new TypeReference<>() {}, ex.getMessage(), HttpStatus.CONFLICT.value());
        }

        // Successfully updated the document
        msg.setMsg("Update Document Successful");
        return ResponseUtils.createSuccessResponse(msg, new TypeReference<>() {});
    }

    //Update Document Active Status (Soft Delete)
    @Override
    public DocumentHeader updateActiveStatus(Integer id, boolean isActive) {
        DocumentHeader documentHeader = findDocumentHeaderById(id);
        documentHeader.setActive(isActive);
        documentHeader.setUpdatedOn(new Timestamp(System.currentTimeMillis()));

        return documentHeaderRepository.save(documentHeader);
    }

    //Update Document Approval Status (Pending, Reject, Approve)
    @Override
    public DocumentHeader updateApprovalStatus(Integer id, DocApprovalStatus status, String rejectionReason, Integer employeeId) {
        DocumentHeader documentHeader = findDocumentHeaderById(id);

        documentHeader.setApprovalStatus(status);

        if (status == DocApprovalStatus.REJECTED) {
            documentHeader.setRejectionReason(rejectionReason);
        } else {
            documentHeader.setRejectionReason(null);
        }

        if (status != null) {
            Employee employee = employeeRepository.findById(employeeId)
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

            documentHeader.setEmployeeBy(employee);
            documentHeader.setApprovalStatusOn(new Timestamp(System.currentTimeMillis()));
        }

        return documentHeaderRepository.save(documentHeader);
    }

    //Delete Document
    @Override
    public void deleteByIdDocumentHeader(Integer id) {
        if (!documentHeaderRepository.existsById(id)) {
            throw new ResourceNotFoundException("DocumentHeader not found with id " + id);
        }
        documentHeaderRepository.deleteById(id);
    }

    // ========================================================= Document Get Operations ========================================================= //

    //Find Document By Document Id
    @Override
    public DocumentHeader findDocumentHeaderById(Integer id) {
        return documentHeaderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("DocumentHeader", "id", id));
    }


    //Find All Document
    @Override
    public List<DocumentHeader> findAllDocumentHeaders() {
        return documentHeaderRepository.findAll();
    }

    //Find All Approved Document
    @Override
    public List<DocumentHeader> getAllApproved() {
        return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.APPROVED);
    }

    //Find All Reject Document
    @Override
    public List<DocumentHeader> getAllRejected() {
        return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.REJECTED);
    }

    //Find All Pending Document
    @Override
    public List<DocumentHeader> getAllPending() {
        try {
            return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.PENDING);
        } catch (Exception e) {
            // Log the error for debugging
            throw new RuntimeException("Failed to fetch pending documents", e);
        }
    }

    //========================================== USER ==========================================

    //Find All Document For User
    @Override
    public List<DocumentHeader> findAllDocumentHeadersByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.findAllByEmployeeId(employeeId);
    }

    //Find All Approved Document For User
    @Override
    public List<DocumentHeader> getAllApprovedByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.findAllByEmployeeIdAndApprovalStatus(employeeId, DocApprovalStatus.APPROVED);
    }

    //Find All Reject Document For User
    @Override
    public List<DocumentHeader> getAllRejectedByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.findAllByEmployeeIdAndApprovalStatus(employeeId, DocApprovalStatus.REJECTED);
    }

    //Find All Pending Document For User
    @Override
    public List<DocumentHeader> getAllPendingByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.findAllByEmployeeIdAndApprovalStatus(employeeId, DocApprovalStatus.PENDING);
    }

    //========================================== ADMIN ==========================================

    @Override
    public List<DocumentHeader> findAllRejectedByActionEmployeeId(Integer employeeId) {
        // Fetch the employee to check their role
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found with ID: " + employeeId));

        // Check the employee's role to determine document access
        if (employee.getRole().getRole().equalsIgnoreCase("ADMIN")) {
            // If Admin, fetch all rejected documents
            return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.REJECTED);
        } else if (employee.getRole().getRole().equalsIgnoreCase("BRANCH ADMIN")) {
            // If Branch Admin, fetch rejected documents in the branch
            return documentHeaderRepository.findAllRejectedByBranch(employee.getBranch(), DocApprovalStatus.REJECTED);
        } else if (employee.getRole().getRole().equalsIgnoreCase("DEPARTMENT ADMIN")) {
            // If Department Admin, fetch rejected documents in the department
            return documentHeaderRepository.findAllRejectedByDepartment(employee.getDepartment(), DocApprovalStatus.REJECTED);
        } else {
            throw new IllegalArgumentException("Unauthorized role for fetching rejected documents.");
        }
    }


    @Override
    public List<DocumentHeader> findAllApprovedByActionEmployeeId(Integer employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found with ID: " + employeeId));

        if ("ADMIN".equalsIgnoreCase(employee.getRole().getRole())) {
            return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.APPROVED);
        } else if ("BRANCH ADMIN".equalsIgnoreCase(employee.getRole().getRole())) {
            return documentHeaderRepository.findAllApprovedInBranch(employee.getBranch(), DocApprovalStatus.APPROVED);
        } else if ("DEPARTMENT ADMIN".equalsIgnoreCase(employee.getRole().getRole())) {
            return documentHeaderRepository.findAllApprovedInDepartment(employee.getDepartment(), DocApprovalStatus.APPROVED);
        } else {
            throw new IllegalArgumentException("Unauthorized role for fetching approved documents.");
        }
    }


    // ========================================================= Document Count Operations ========================================================= //

    //Count All Approved Document
    @Override
    public long countApprovedDocuments() {
        return documentHeaderRepository.countByApprovalStatus(DocApprovalStatus.APPROVED);
    }

    //Count All Reject Document
    @Override
    public long countRejectedDocuments() {
        return documentHeaderRepository.countByApprovalStatus(DocApprovalStatus.REJECTED);
    }

    //Count All Pending Document
    @Override
    public long countPendingDocuments() {
        return documentHeaderRepository.countByApprovalStatus(DocApprovalStatus.PENDING);
    }

    //========================================== USER ==========================================

    //Count All Document By Employee ID (User)
    @Override
    public long countDocumentHeadersByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByEmployeeId(employeeId);
    }

    //Count All Approve Document By Employee ID (User)
    @Override
    public long countApprovedDocumentsByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByApprovalStatusAndEmployeeId(DocApprovalStatus.APPROVED, employeeId);
    }

    //Count All Reject Document By Employee ID (User)
    @Override
    public long countRejectedDocumentsByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByApprovalStatusAndEmployeeId(DocApprovalStatus.REJECTED, employeeId);
    }

    //Count All Pending Document By Employee ID (User)
    @Override
    public long countPendingDocumentsByEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByApprovalStatusAndEmployeeId(DocApprovalStatus.PENDING, employeeId);
    }

    //========================================== ADMIN ==========================================


    @Override
    public long countRejectedByActionEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByEmployeeByAndApprovalStatus(employeeId, DocApprovalStatus.REJECTED);
    }

    @Override
    public long countApprovedByActionEmployeeId(Integer employeeId) {
        return documentHeaderRepository.countByEmployeeByAndApprovalStatus(employeeId, DocApprovalStatus.APPROVED);
    }


    // =================================================== Document Count For Graph Operations =================================================== //

    @Override
    public Map<String, Object> countAllDocumentsByIdWithMonth(Integer employeeId, Timestamp startDate, Timestamp endDate) {
        List<DocumentHeader> approvedDocuments = documentHeaderRepository.findAllByEmployeeIdAndApprovalStatusAndUpdatedOnBetween(
                employeeId, DocApprovalStatus.APPROVED, startDate, endDate);

        List<DocumentHeader> rejectedDocuments = documentHeaderRepository.findAllByEmployeeIdAndApprovalStatusAndUpdatedOnBetween(
                employeeId, DocApprovalStatus.REJECTED, startDate, endDate);

        Map<String, Object> approvedDocumentsMap = groupDocumentsByMonth(approvedDocuments);
        Map<String, Object> rejectedDocumentsMap = groupDocumentsByMonth(rejectedDocuments);

        Map<String, Object> response = new HashMap<>();
        response.put("approvedDocuments", approvedDocumentsMap.get("totalDocumentsByMonth"));
        response.put("rejectedDocuments", rejectedDocumentsMap.get("totalDocumentsByMonth"));
        response.put("months", approvedDocumentsMap.get("months")); // both maps will have the same months list

        return response;
    }

    private Map<String, Object> groupDocumentsByMonth(List<DocumentHeader> documents) {
        // List of all 12 months in order
        List<String> allMonths = Arrays.asList("JAN", "FEB", "MAR", "APR", "MAY", "JUN",
                "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");

        // Count documents grouped by month
        Map<String, Long> monthCountMap = documents.stream()
                .collect(Collectors.groupingBy(doc -> {
                    LocalDateTime updatedOn = doc.getUpdatedOn().toLocalDateTime();
                    return updatedOn.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH).toUpperCase(); // ensure uppercase
                }, Collectors.counting()));

        // Prepare result lists
        List<Long> totalDocumentsByMonth = new ArrayList<>();

        // Ensure all months are present with their counts (or zero if absent)
        for (String month : allMonths) {
            totalDocumentsByMonth.add(monthCountMap.getOrDefault(month, 0L));
        }

        Map<String, Object> groupedResult = new HashMap<>();
        groupedResult.put("months", allMonths); // all 12 months
        groupedResult.put("totalDocumentsByMonth", totalDocumentsByMonth);

        return groupedResult;
    }

    @Override
    public List<DocumentHeader> getPendingDocumentsByBranch(Integer branchId) {
        return documentHeaderRepository.findPendingByBranch(branchId);

    }



    @Override
    public List<DocumentHeader> findApprovedDocumentsByBranchAdmin(Integer employeeId) {
        // Fetch documents approved by the branch admin
        DocApprovalStatus approvalStatus = DocApprovalStatus.APPROVED;
        return documentHeaderRepository.findByEmployeeByIdAndApprovalStatus(employeeId, approvalStatus);
    }

    @Override
    public List<DocumentHeader> getAllPendingDocuments() {
        // Pass the enum value here
        return documentHeaderRepository.findAllByApprovalStatus(DocApprovalStatus.PENDING);
    }

//    @Override
//    public Long countDocumentHeadersByBranchId(Integer branch) {
//        return documentHeaderRepository.countByEmployee_BranchId(branch);
//    }

    @Override
    public Long countDocumentHeadersByBranchId(Integer branch) {
        return documentHeaderRepository.countByEmployee_BranchId(branch);
    }

    @Override
    public Long countPendingDocumentsByBranchId(Integer branch) {
        return documentHeaderRepository.countByEmployee_BranchIdAndApprovalStatus(branch, DocApprovalStatus.PENDING);
    }

    @Override
    public Long countApprovedByBranchId(Integer branch) {
        return documentHeaderRepository.countByEmployee_BranchIdAndApprovalStatus(branch, DocApprovalStatus.APPROVED);
    }

    @Override
    public Long countRejectedByBranchId(Integer branch) {
        return documentHeaderRepository.countByEmployee_BranchIdAndApprovalStatus(branch, DocApprovalStatus.REJECTED);
    }

    @Override
    public List<DocumentHeader> searchDocuments(String fileNo, String title, String subject, String version,
                                                Integer categoryId, Integer branchId, Integer departmentId,
                                                Integer yearId) {
        return documentHeaderRepository.searchDocuments(fileNo, title, subject, version, categoryId, branchId, departmentId, yearId);
    }



    @Override
    public List<DocumentHeader> getPendingDocumentsByDepartment(Integer departmentId) {
        return documentHeaderRepository.findPendingByDepartment(departmentId);
    }



    @Override
    public List<DocumentResponse> getFilteredDocuments(Integer categoryId, DocApprovalStatus approvalStatus,
                                                       Timestamp startDate, Timestamp endDate,
                                                       Integer branchId, Integer departmentId) {
        return documentHeaderRepository.findFilteredDocuments(categoryId, approvalStatus, startDate, endDate, branchId, departmentId);
    }

    @Override
    public List<DocumentResponse> getFilteredDocumentsById(Integer categoryId, DocApprovalStatus approvalStatus,
                                                           Timestamp startDate, Timestamp endDate,
                                                           Integer branchId, Integer departmentId, Integer employeeId) {
        return documentHeaderRepository.findFilteredDocumentsById(categoryId, approvalStatus, startDate, endDate, branchId, departmentId, employeeId);
    }
    @Override
    public long countDocumentHeadersByDepartmentId(Integer departmentId) {
        return documentHeaderRepository.countByEmployee_Department_Id(departmentId);
    }

    @Override
    public long countPendingDocumentsByDepartmentId(Integer departmentId) {
        return documentHeaderRepository.countByEmployee_Department_IdAndApprovalStatus(departmentId, DocApprovalStatus.PENDING);
    }

    @Override
    public long countApprovedByDepartmentId(Integer departmentId) {
        return documentHeaderRepository.countByEmployee_Department_IdAndApprovalStatus(departmentId, DocApprovalStatus.APPROVED);
    }

    @Override
    public long countRejectedByDepartmentId(Integer departmentId) {
        return documentHeaderRepository.countByEmployee_Department_IdAndApprovalStatus(departmentId, DocApprovalStatus.REJECTED);
    }



//===========================================================================================================================================================================================

    @Override
    public Map<String, Object> getApprovalSummaryByEmployeeId(Integer employeeId) {
        // Fetch counts grouped by month and status
        List<Object[]> results = documentHeaderRepository.countByEmployeeGroupedByStatusAndMonth(employeeId);

        // Initialize month names
        String[] months = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};

        // Initialize document counts for each status (12 months each)
        int[] pendingDocuments = new int[12];
        int[] rejectedDocuments = new int[12];
        int[] approvedDocuments = new int[12];

        // Populate the counts based on query results
        for (Object[] row : results) {
            Integer month = (Integer) row[0]; // Month (1-12)
            DocApprovalStatus status = (DocApprovalStatus) row[1]; // Approval status
            Long count = (Long) row[2]; // Document count

            int index = month - 1; // Convert month to 0-based index
            switch (status) {
                case PENDING -> pendingDocuments[index] = count.intValue();
                case REJECTED -> rejectedDocuments[index] = count.intValue();
                case APPROVED -> approvedDocuments[index] = count.intValue();
            }
        }

        // Construct the response map
        Map<String, Object> response = new HashMap<>();
        response.put("months", months);
        response.put("pendingDocuments", pendingDocuments);
        response.put("rejectedDocuments", rejectedDocuments);
        response.put("approvedDocuments", approvedDocuments);

        return response;
    }


    @Override
    public Map<String, Object> getMonthlyApprovalSummary(String queryType, Integer departmentOrBranchId) {
        String[] months = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        int[] pendingDocuments = new int[12];
        int[] rejectedDocuments = new int[12];
        int[] approvedDocuments = new int[12];

        // Choose query based on the type
        List<Object[]> results;
        if ("department".equals(queryType)) {
            results = documentHeaderRepository.countByDepartment(departmentOrBranchId);
        } else if ("branch".equals(queryType)) {
            results = documentHeaderRepository.countByBranch(departmentOrBranchId);
        } else {
            throw new IllegalArgumentException("Invalid query type.");
        }

        // Populate counts from query results
        for (Object[] row : results) {
            Integer month = (Integer) row[0]; // 1-12
            DocApprovalStatus status = (DocApprovalStatus) row[1]; // Cast to the enum
            Long count = (Long) row[2];

            int index = month - 1; // Convert to 0-based index
            switch (status) {
                case PENDING -> pendingDocuments[index] = count.intValue();
                case REJECTED -> rejectedDocuments[index] = count.intValue();
                case APPROVED -> approvedDocuments[index] = count.intValue();
            }
        }

        // Construct the JSON response
        Map<String, Object> response = new HashMap<>();
        response.put("months", months);
        response.put("pendingDocuments", pendingDocuments);
        response.put("rejectedDocuments", rejectedDocuments);
        response.put("approvedDocuments", approvedDocuments);

        return response;
}

    @Override
    public Map<String, Object> getTotalMonthlySummary() {
        // Month names for the response
        String[] months = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        int[] pendingDocuments = new int[12];
        int[] rejectedDocuments = new int[12];
        int[] approvedDocuments = new int[12];

        // Fetch results from repository
        List<Object[]> results = documentHeaderRepository.countTotalByMonth();

        // Populate counts from query results
        for (Object[] row : results) {
            int month = ((Number) row[0]).intValue(); // Extract month (1-based index)
            String status = (String) row[1];          // Extract status ("PENDING", "REJECTED", "APPROVED")
            long count = ((Number) row[2]).longValue(); // Extract count

            int index = month - 1; // Convert to 0-based index for arrays
            switch (status) {
                case "PENDING" -> pendingDocuments[index] = (int) count;
                case "REJECTED" -> rejectedDocuments[index] = (int) count;
                case "APPROVED" -> approvedDocuments[index] = (int) count;
            }
        }

        // Construct response map
        Map<String, Object> response = new HashMap<>();
        response.put("months", months);
        response.put("pendingDocuments", pendingDocuments);
        response.put("rejectedDocuments", rejectedDocuments);
        response.put("approvedDocuments", approvedDocuments);

        return response;
    }

    @Override
    public void exportDocuments(OutputStream outputStream, DocFilterRequest filterRequest) throws Exception {
        // Filter documents based on the request
        List<DocumentResponse> filteredDocuments = getFilteredDocuments(filterRequest);

        // Fetch dynamic names for the file
        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("UnknownBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("UnknownDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("UnknownCategory");

        // Prepare the dynamic file name
        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
            pdfGenerator.generate(outputStream, filteredDocuments, filterRequest, fileName);
        } else if ("EXCEL".equalsIgnoreCase(filterRequest.getDocType())) {
            String fromDate = filterRequest.getStartDate() != null
                    ? filterRequest.getStartDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "Start";

            String toDate = filterRequest.getEndDate() != null
                    ? filterRequest.getEndDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "End";
            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx", branchName, departmentName, categoryName, filterRequest.getApprovalStatus(), fromDate, toDate);
            excelGenerator.generateExcel(outputStream, filteredDocuments, filterRequest, fileName);
        } else {
            throw new IllegalArgumentException("Unsupported document type: " + filterRequest.getDocType());
        }

        // You can log or return the filename for debugging or further use
        System.out.println("Generated file: " + fileName);
    }


    private List<DocumentResponse> getFilteredDocuments(DocFilterRequest filterRequest) {
        return documentHeaderRepository.findFilteredDocuments(
                filterRequest.getCategoryId(),
                filterRequest.getApprovalStatus(),
                filterRequest.getStartDate(),
                filterRequest.getEndDate(),
                filterRequest.getBranchId(),
                filterRequest.getDepartmentId()
        );
    }

    private List<DocumentResponse> getFilteredDocumentsById(DocFilterRequest filterRequest) {
        return documentHeaderRepository.findFilteredDocumentsById(
                filterRequest.getCategoryId(),
                filterRequest.getApprovalStatus(),
                filterRequest.getStartDate(),
                filterRequest.getEndDate(),
                filterRequest.getBranchId(),
                filterRequest.getDepartmentId(),
                filterRequest.getEmployeeId()
        );
    }

    @Override
    public void exportDocumentsById(OutputStream outputStream, DocFilterRequest filterRequest) throws Exception {
        // Filter documents based on the request
        List<DocumentResponse> filteredDocuments = getFilteredDocumentsById(filterRequest);

        // Fetch dynamic names for the file
        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("UnknownBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("UnknownDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("UnknownCategory");

        // Prepare the dynamic file name
        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
            pdfGenerator.generate(outputStream, filteredDocuments, filterRequest, fileName);
        } else if ("EXCEL".equalsIgnoreCase(filterRequest.getDocType())) {
            String fromDate = filterRequest.getStartDate() != null
                    ? filterRequest.getStartDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "Start";

            String toDate = filterRequest.getEndDate() != null
                    ? filterRequest.getEndDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "End";
            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx", branchName, departmentName, categoryName, filterRequest.getApprovalStatus(), fromDate, toDate);
            excelGenerator.generateExcel(outputStream, filteredDocuments, filterRequest, fileName);
        } else {
            throw new IllegalArgumentException("Unsupported document type: " + filterRequest.getDocType());
        }

        // You can log or return the filename for debugging or further use
        System.out.println("Generated file: " + fileName);
    }



}

