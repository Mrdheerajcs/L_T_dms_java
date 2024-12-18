package com.dmsBackend.controller;

import com.dmsBackend.entity.*;

import java.io.File;

import com.dmsBackend.repository.BranchMasterRepository;
import com.dmsBackend.repository.DepartmentMasterRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Timestamp;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;

import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.response.*;
import com.dmsBackend.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;

import com.dmsBackend.exception.ResourceConflictException;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.service.BranchMasterService;
import com.dmsBackend.service.DocumentDetailsService;
import com.dmsBackend.service.DocumentHeaderService;
import com.dmsBackend.service.EmployeeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;


import java.util.*;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import java.nio.file.Path;
import java.nio.file.Paths;

//@CrossOrigin(origins = "https://happytyagi.github.io/DmsFrontend/")
@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    @Autowired
    private DocumentHeaderService documentHeaderService;

    @Autowired
    private DocumentDetailsService documentDetailsService;

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private CategoryMasterRepository categoryMasterRepository;

    @Autowired
    private BranchMasterRepository branchMasterRepository;

    @Autowired
    private DepartmentMasterRepository departmentMasterRepository;

    @Autowired
    private BranchMasterService branchMasterService;

    @Autowired
    private DocumentHeaderRepository documentHeaderRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    @Value("${qr.codes.storage.path}")
    private String qrCodesStoragePath;


    private static final Logger logger = LoggerFactory.getLogger(DocumentController.class);

    // ================== DocumentHeader Operations ================== //







    @PostMapping("/save")
    public ResponseEntity<?> saveDocumentWithFiles(
            @RequestBody DocumentSaveRequest documentSaveRequest) {
        try {
            // Extract DocumentHeader and file paths from the request
            DocumentHeader documentHeader = documentSaveRequest.getDocumentHeader();
            List<String> filePaths = documentSaveRequest.getFilePaths();

            // Save DocumentHeader
            DocumentHeader savedDocumentHeader = documentHeaderService.saveDocumentHeader(documentHeader);

            // Save file details associated with the saved document header
            documentDetailsService.saveFileDetails(savedDocumentHeader, filePaths);

            return ResponseEntity.ok("Document and files saved successfully");

        } catch (ResourceConflictException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (ResourceNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving document and files");
        }
    }



    @PostMapping("/update")
    @Transactional
    public ResponseEntity<ApiResponse<MessageResponse>> updateDocument(@RequestBody DocumentSaveRequest documentSaveRequest) {
        // Extract DocumentHeader and file paths from the request
        DocumentHeader requestDocumentHeader = documentSaveRequest.getDocumentHeader();
        List<String> filePaths = documentSaveRequest.getFilePaths();

        // Fetch the existing DocumentHeader from the database
        DocumentHeader existingDocumentHeader = documentHeaderRepository.findById(requestDocumentHeader.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id " + requestDocumentHeader.getId()));

        // Update file details


        // Update other details of DocumentHeader
        ApiResponse<MessageResponse> updatedDocumentHeader = documentHeaderService.updateDocumentHeader(requestDocumentHeader, filePaths);

        // Return the updated response with status OK
        return new ResponseEntity<>(updatedDocumentHeader, HttpStatus.OK);
    }


    //get all enum
    @GetMapping("/docApprovalStatuses")
    public List<Map<String, String>> getAllDocApprovalStatuses() {
        return Arrays.stream(DocApprovalStatus.values())
                .map(status -> Map.of(status.name(), ""))
                .collect(Collectors.toList());
    }

    // Find a document by ID
    @GetMapping("/{id}")
    public ResponseEntity<DocumentHeader> getDocumentHeaderById(@PathVariable Integer id) {
        DocumentHeader documentHeader = documentHeaderService.findDocumentHeaderById(id);
        return new ResponseEntity<>(documentHeader, HttpStatus.OK);
    }

    // Find all documents
    @GetMapping
    public ResponseEntity<List<DocumentHeader>> getAllDocumentHeaders() {
        List<DocumentHeader> documentHeaders = documentHeaderService.findAllDocumentHeaders();
        return new ResponseEntity<>(documentHeaders, HttpStatus.OK);
    }

    // Delete a document by ID
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteDocumentHeader(@PathVariable Integer id) {
        documentHeaderService.deleteByIdDocumentHeader(id);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    // Update the approval status of a document
    @PatchMapping("/{id}/approval-status")
    public ResponseEntity<DocumentHeader> updateApprovalStatus(
            @PathVariable Integer id,
            @RequestParam("status") DocApprovalStatus status,
            @RequestParam(value = "rejectionReason", required = false) String rejectionReason,
            @RequestHeader("employeeId") Integer employeeId) {  // Extract employeeId from header

        // Call the service method to update approval status
        DocumentHeader updatedDocument = documentHeaderService.updateApprovalStatus(id, status, rejectionReason, employeeId);

        return new ResponseEntity<>(updatedDocument, HttpStatus.OK);
    }


    // Update the active status of a document
    @PatchMapping("/{id}/active-status")
    public ResponseEntity<DocumentHeader> updateActiveStatus(
            @PathVariable Integer id, @RequestParam("isActive") boolean isActive) {
        DocumentHeader updatedDocument = documentHeaderService.updateActiveStatus(id, isActive);
        return new ResponseEntity<>(updatedDocument, HttpStatus.OK);
    }

    // Get all approved documents
    @GetMapping("/approved")
    public ResponseEntity<List<DocumentHeader>> getAllApproved() {
        List<DocumentHeader> approvedDocuments = documentHeaderService.getAllApproved();
        return new ResponseEntity<>(approvedDocuments, HttpStatus.OK);
    }

    // Get all rejected documents
    @GetMapping("/rejected")
    public ResponseEntity<List<DocumentHeader>> getAllRejected() {
        List<DocumentHeader> rejectedDocuments = documentHeaderService.getAllRejected();
        return new ResponseEntity<>(rejectedDocuments, HttpStatus.OK);
    }

    // Get all pending documents
    @GetMapping("/pending")
    public ResponseEntity<?> getAllPending() {
        try {
            List<DocumentHeader> pendingDocuments = documentHeaderService.getAllPending();
            return new ResponseEntity<>(pendingDocuments, HttpStatus.OK);
        } catch (RuntimeException e) {
            // Log the error
            System.err.println("Error fetching pending documents: " + e.getMessage());
            // Return meaningful error response
            return new ResponseEntity<>("Failed to fetch pending documents. Please try again later.", HttpStatus.INTERNAL_SERVER_ERROR);
        } catch (Exception e) {
            // Catch unexpected errors
            System.err.println("Unexpected error: " + e.getMessage());
            return new ResponseEntity<>("An unexpected error occurred. Please contact support.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    // Get all approved documents for a specific employee
    @GetMapping("/approved/employee/{employeeId}")
    public ResponseEntity<List<DocumentHeader>> getAllApprovedByEmployeeId(@PathVariable Integer employeeId) {
        List<DocumentHeader> approvedDocuments = documentHeaderService.getAllApprovedByEmployeeId(employeeId);
        return new ResponseEntity<>(approvedDocuments, HttpStatus.OK);
    }

    // Get all rejected documents for a specific employee
    @GetMapping("/rejected/employee/{employeeId}")
    public ResponseEntity<List<DocumentHeader>> getAllRejectedByEmployeeId(@PathVariable Integer employeeId) {
        List<DocumentHeader> rejectedDocuments = documentHeaderService.getAllRejectedByEmployeeId(employeeId);
        return new ResponseEntity<>(rejectedDocuments, HttpStatus.OK);
    }

    // Get all pending documents for a specific employee
    @GetMapping("/pending/employee/{employeeId}")
    public ResponseEntity<List<DocumentHeader>> getAllPendingByEmployeeId(@PathVariable Integer employeeId) {
        List<DocumentHeader> pendingDocuments = documentHeaderService.getAllPendingByEmployeeId(employeeId);
        return new ResponseEntity<>(pendingDocuments, HttpStatus.OK);
    }

    // Get all documents for a specific employee
    @GetMapping("/employee/{employeeId}")
    public ResponseEntity<List<DocumentHeader>> getAllDocumentHeadersByEmployeeId(@PathVariable Integer employeeId) {
        List<DocumentHeader> employeeDocuments = documentHeaderService.findAllDocumentHeadersByEmployeeId(employeeId);
        return new ResponseEntity<>(employeeDocuments, HttpStatus.OK);
    }

    // Get all rejected documents updated by an employee
    @GetMapping("/rejectedByEmp")
    public ResponseEntity<List<DocumentHeader>> getRejectedByEmployee(@RequestHeader("employeeId") Integer employeeId) {
        List<DocumentHeader> rejectedDocuments = documentHeaderService.findAllRejectedByActionEmployeeId(employeeId);
        return new ResponseEntity<>(rejectedDocuments, HttpStatus.OK);
    }

    // Get all approved documents updated by an employee
    @GetMapping("/approvedByEmp")
    public ResponseEntity<List<DocumentHeader>> getApprovedByEmployee(@RequestHeader("employeeId") Integer employeeId) {
        List<DocumentHeader> approvedDocuments = documentHeaderService.findAllApprovedByActionEmployeeId(employeeId);
        return new ResponseEntity<>(approvedDocuments, HttpStatus.OK);
    }


    @GetMapping("/byDocumentHeader/{id}")
    public ResponseEntity<List<DocumentDetails>> getDocumentsByHeader(@PathVariable Long id) {
        List<DocumentDetails> documents = documentDetailsService.findDocumentsByHeaderId(id);
        return ResponseEntity.ok(documents);
    }


    //for graph
    @GetMapping("/documents-summary/{employeeId}")
    public ResponseEntity<Map<String, Object>> getDocumentsSummaryByEmployeeId(
            @PathVariable Integer employeeId,
            @RequestParam("startDate") Timestamp startDate,
            @RequestParam("endDate") Timestamp endDate) {
        Map<String, Object> result = documentHeaderService.countAllDocumentsByIdWithMonth(employeeId, startDate, endDate);
        return ResponseEntity.ok(result);
    }


    // ================== DocumentDetails (File Upload) Operations ================== //

    @PostMapping("/upload")
    public ResponseEntity<List<String>> uploadFiles(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam("category") String category,
            @RequestParam("year") String year,
            @RequestParam("branch") String branch,
            @RequestParam("department") String department,
            @RequestParam("version") String version) {
        try {
            List<String> filePaths = documentDetailsService.uploadFiles(files, branch, department, category, year, version);
            return ResponseEntity.ok(filePaths);
        } catch (RuntimeException e) {
            logger.error("Error occurred during file upload: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Collections.singletonList("Error uploading files: " + e.getMessage()));
        }
    }


    @GetMapping("/download/{branch}/{department}/{year}/{category}/{version}/{fileName}")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable String branch,
            @PathVariable String department,
            @PathVariable String year,
            @PathVariable String category,
            @PathVariable String version,
            @PathVariable String fileName) {

        try {
            // Decode category and fileName to handle special characters
            category = URLDecoder.decode(category, StandardCharsets.UTF_8.name());
            fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8.name());

            // Construct the full file path
            String filePath = String.format("%s/%s/%s/%s/%s/%s/%s",
                    documentStoragePath,
                    branch,
                    department,
                    year,
                    category,
                    version,
                    fileName);
            Path path = Paths.get(filePath);

            System.out.println("Requested File Path: " + filePath);

            // Check if the file exists and is readable
            if (!Files.exists(path)) {
                System.err.println("File does not exist: " + filePath);
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
            }
            if (!Files.isReadable(path)) {
                System.err.println("File is not readable: " + filePath);
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(null);
            }

            // Create a Resource for the file
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                System.err.println("Resource is not accessible: " + path.toUri());
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
            }

            // Detect MIME type
            String mimeType = Files.probeContentType(path);
            if (mimeType == null) {
                mimeType = "application/octet-stream";
            }

            System.out.println("MIME Type: " + mimeType);

            // Return the file as a response
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(mimeType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                    .body(resource);

        } catch (MalformedURLException e) {
            System.err.println("Malformed URL: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
        } catch (IOException e) {
            System.err.println("I/O error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
        } catch (Exception e) {
            System.err.println("Unexpected error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
        }
    }



    // You can add more endpoints for retrieving DocumentDetails if needed

    @GetMapping("/pendingByBranch/{branchId}/{departmentId}")
    public ResponseEntity<List<DocumentHeader>> getPendingDocumentsByBranch(
            @PathVariable Integer branchId,
            @PathVariable(required = false) Integer departmentId,  // Allow departmentId to be optional
            @AuthenticationPrincipal UserDetails userDetails) {
        List<DocumentHeader> pendingDocuments = new ArrayList<>(); // Default to empty list

        // Check if the user has the 'admin' role
        if (userDetails.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("ADMIN"))) {
            // Admin can view all pending documents for all branches
            pendingDocuments = documentHeaderService.getAllPendingDocuments();
        } else if (userDetails.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("BRANCH ADMIN"))) {
            // Branch admins can view all pending documents for their branch
            pendingDocuments = documentHeaderService.getPendingDocumentsByBranch(branchId);
        } else if (userDetails.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("DEPARTMENT ADMIN"))) {
            // Department admins can only view pending documents for their department within their branch
            if (departmentId != null) {
                pendingDocuments = documentHeaderService.getPendingDocumentsByDepartment(departmentId);
            } else {
                // Handle case where departmentId is null, depending on your use case
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Collections.emptyList());
            }
        } else {
            // Other users are unauthorized to view pending documents
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Collections.emptyList());
        }

        return ResponseEntity.ok(pendingDocuments);
    }


    @GetMapping("/pendingByBranch/{branchId}")
    public ResponseEntity<List<DocumentHeader>> getPendingDocumentsByBranchOnly(
            @PathVariable Integer branchId,
            @AuthenticationPrincipal UserDetails userDetails) {

        List<DocumentHeader> pendingDocuments = new ArrayList<>();

        if (userDetails.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("ADMIN"))) {
            pendingDocuments = documentHeaderService.getAllPendingDocuments();
        } else if (userDetails.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("BRANCH ADMIN"))) {
            pendingDocuments = documentHeaderService.getPendingDocumentsByBranch(branchId);
        } else {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Collections.emptyList());
        }

        return ResponseEntity.ok(pendingDocuments);
    }



    @GetMapping("/approvedByBranch/{employeeId}")
    public ResponseEntity<List<DocumentHeader>> getApprovedDocumentsByBranchAdmin(@PathVariable Integer employeeId) {
        // Call the service method to fetch the approved documents for this employee
        List<DocumentHeader> approvedDocuments = documentHeaderService.findApprovedDocumentsByBranchAdmin(employeeId);
        return ResponseEntity.ok(approvedDocuments);
    }


    @PostMapping("/search")
    public List<DocumentHeader> searchDocuments(@RequestBody SearchCriteria searchCriteria) {
        return documentHeaderService.searchDocuments(
                searchCriteria.getFileNo(),
                searchCriteria.getTitle(),
                searchCriteria.getSubject(),
                searchCriteria.getVersion(),
                searchCriteria.getCategoryId(),
                searchCriteria.getBranchId(),
                searchCriteria.getDepartmentId(),
                searchCriteria.getYearId()
        );
    }

//    @PostMapping("/export")
//    public void exportDocuments(@RequestBody DocFilterRequest request, HttpServletResponse response) throws IOException {
//        try {
//            documentHeaderService.exportDocuments(request, response);
//        } catch (Exception e) {
//            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Error exporting documents");
//        }
//    }

//    @GetMapping("/generate")
//    public ResponseEntity<?> generateFile(@RequestParam String docType) {
//        try {
//            Map<String, Object> response = documentHeaderService.generateFile(docType);
//            return ResponseEntity.ok(response);
//        } catch (IllegalArgumentException e) {
//            return ResponseEntity.badRequest().body(e.getMessage());
//        } catch (IOException e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("File generation failed");
//        }
//    }



//    @PostMapping("/export")
//    public void exportDocuments(@RequestBody DocFilterRequest request, HttpServletResponse response) throws IOException {
//        // Fetch the filtered documents based on the request
//        List<DocumentResponse> filteredDocuments = documentHeaderService.getFilteredDocuments(
//                request.getCategoryId(),
//                request.getApprovalStatus(),
//                request.getStartDate(),
//                request.getEndDate(),
//                request.getBranchId(),
//                request.getDepartmentId()
//        );
//
//        // Assuming you have methods in `DocumentResponse` to get the category and branch name
//        String categoryName = filteredDocuments.isEmpty() ? "Sample Category" : filteredDocuments.get(0).getCategoryName();
//        String branch = filteredDocuments.isEmpty() ? "Sample Branch" : filteredDocuments.get(0).getBranchName();
//        String department = filteredDocuments.isEmpty() ? "Sample department" : filteredDocuments.get(0).getDepartmentName();
//        String status = filteredDocuments.isEmpty()? "status" : filteredDocuments.get(0).getApprovalStatus().toString();
//
//        String fromDate = request.getStartDate().toString();  // Adjust formatting as needed
//        String toDate = request.getEndDate().toString();  // Adjust formatting as needed
//
//        try (OutputStream outputStream = response.getOutputStream()) {
//            // Handle PDF generation
//            if ("PDF".equalsIgnoreCase(request.getDocType())) {
//                response.setContentType("application/pdf");
//                response.setHeader("Content-Disposition", "attachment; filename=documents.pdf");
//                try {
//                    // Pass status as enum
//                    PDFGenerator.generate(outputStream, filteredDocuments, status, categoryName, department, branch, fromDate, toDate);
//                } catch (Exception e) {
//                    // Handle exception gracefully (log or rethrow)
//                    throw new IOException("Error generating PDF", e);
//                }
//            }
//            // Handle Excel generation
//            else if ("EXCEL".equalsIgnoreCase(request.getDocType())) {
//                response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
//                response.setHeader("Content-Disposition", "attachment; filename=documents.xlsx");
//                try {
//                    ExcelGenerator.generate(outputStream, filteredDocuments, categoryName, branch, fromDate, toDate);
//                } catch (Exception e) {
//                    // Handle exception gracefully (log or rethrow)
//                    throw new IOException("Error generating Excel", e);
//                }
//            } else {
//                throw new IllegalArgumentException("Invalid document type specified: " + request.getDocType());
//            }
//        }
//    }




    //for user
    @GetMapping("/document/summary/by/{employeeId}")
    public ResponseEntity<Map<String, Object>> getDocumentSummaryByEmployee(@PathVariable Integer employeeId) {
        Map<String, Object> summary = documentHeaderService.getApprovalSummaryByEmployeeId(employeeId);
        return ResponseEntity.ok(summary);
    }

    //branch and department
    @GetMapping("/branch/{branchId}")
    public ResponseEntity<Map<String, Object>> getMonthlySummaryByBranch(@PathVariable Integer branchId) {
        Map<String, Object> response = documentHeaderService.getMonthlyApprovalSummary("branch", branchId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/department/{departmentId}")
    public ResponseEntity<Map<String, Object>> getMonthlySummaryByDepartment(@PathVariable Integer departmentId) {
        Map<String, Object> response = documentHeaderService.getMonthlyApprovalSummary("department", departmentId);
        return ResponseEntity.ok(response);
    }

    //system admin

    @GetMapping("/monthly-total")
    public ResponseEntity<Map<String, Object>> getMonthlyTotalSummary() {
        Map<String, Object> response = documentHeaderService.getTotalMonthlySummary();
        return ResponseEntity.ok(response);
    }




    @PostMapping("/export")
    public ResponseEntity<Void> exportDocuments(@RequestBody DocFilterRequest filterRequest, HttpServletResponse response) throws Exception {
        // Determine content type and file extension based on request
        String contentType = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "application/pdf" : "application/vnd.ms-excel";
        String fileExtension = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "pdf" : "xlsx";

        // Dynamically determine the file name
        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("UnknownBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("UnknownDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("UnknownCategory");

        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
        } else {
            String fromDate = filterRequest.getStartDate() != null ? filterRequest.getStartDate().toString() : "Start";
            String toDate = filterRequest.getEndDate() != null ? filterRequest.getEndDate().toString() : "End";
            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx", branchName, departmentName, categoryName, filterRequest.getApprovalStatus(), fromDate, toDate);
        }

        // Set response headers
        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");


        //        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");




        // Delegate export logic to the service
        documentHeaderService.exportDocuments(response.getOutputStream(), filterRequest);

        // Return the file name in a custom header
        return ResponseEntity.ok()
                .header("Exported-File-Name", fileName)
                .build();
    }

    @PostMapping("/export/ById")
    public ResponseEntity<Void> exportDocumentsById(@RequestBody DocFilterRequest filterRequest, HttpServletResponse response) throws Exception {
        // Determine content type and file extension based on request
        String contentType = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "application/pdf" : "application/vnd.ms-excel";
        String fileExtension = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "pdf" : "xlsx";

        // Dynamically determine the file name
        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("UnknownBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("UnknownDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("UnknownCategory");

        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
        } else {
            String fromDate = filterRequest.getStartDate() != null ? filterRequest.getStartDate().toString() : "Start";
            String toDate = filterRequest.getEndDate() != null ? filterRequest.getEndDate().toString() : "End";
            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx", branchName, departmentName, categoryName, filterRequest.getApprovalStatus(), fromDate, toDate);
        }

        // Set response headers
        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");


        //        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");




        // Delegate export logic to the service
        documentHeaderService.exportDocumentsById(response.getOutputStream(), filterRequest);

        // Return the file name in a custom header
        return ResponseEntity.ok()
                .header("Exported-File-Name", fileName)
                .build();
    }

    //============================QR Codes=======================================
    // View QR Code details


//    @GetMapping("/documents/download/qr/{documentId}")
//    public ResponseEntity<byte[]> downloadQRCode(@PathVariable Integer documentId) throws IOException {
//        // Fetch DocumentHeader to get qrPath
//        DocumentHeader documentHeader = documentHeaderRepository.findById(documentId)
//                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id " + documentId));
//
//        String qrPath = documentHeader.getQrPath();
//        if (qrPath == null || qrPath.isEmpty()) {
//            throw new ResourceNotFoundException("QR Code not found for document with id " + documentId);
//        }
//
//        // Construct the full path for the QR code
//        File qrCodeFile = new File(qrCodesStoragePath + "/" + qrPath);
//
//        if (!qrCodeFile.exists()) {
//            throw new ResourceNotFoundException("QR Code file not found at path: " + qrCodeFile.getAbsolutePath());
//        }
//
//        // Read the file as bytes
//        byte[] qrCodeBytes = Files.readAllBytes(qrCodeFile.toPath());
//
//        // Return the file as response
//        return ResponseEntity.ok()
//                .contentType(MediaType.IMAGE_PNG)  // Set the content type for image
//                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + qrCodeFile.getName())
//                .body(qrCodeBytes);
//    }


    @GetMapping("/documents/download/qr/{documentId}")
    public ResponseEntity<byte[]> downloadQRCode(@PathVariable Integer documentId) throws IOException {
        // Fetch the DocumentHeader from the database to get qrPath
        DocumentHeader documentHeader = documentHeaderRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id " + documentId));

        String qrPath = documentHeader.getQrPath();  // Get the relative path of the QR code image
        if (qrPath == null || qrPath.isEmpty()) {
            throw new ResourceNotFoundException("QR Code not found for document with id " + documentId);
        }

        // Directly use the qrPath to locate the file (qrPath already contains the full path in your case)
        Path qrCodeFilePath = Paths.get(qrPath);  // Using the stored qrPath as the full file path

        // Check if the QR code file exists
        if (!Files.exists(qrCodeFilePath)) {
            throw new ResourceNotFoundException("QR Code file not found at path: " + qrCodeFilePath.toString());
        }

        // Read the file as bytes
        byte[] qrCodeBytes = Files.readAllBytes(qrCodeFilePath);

        // Return the file as a response, setting it as a downloadable PNG image
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)  // Set content type to PNG image
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + qrCodeFilePath.getFileName())  // Set filename in the response header
                .body(qrCodeBytes);
    }


}
