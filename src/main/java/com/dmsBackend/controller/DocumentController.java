package com.dmsBackend.controller;

import com.dmsBackend.ArchiveCodes.ArchiveServicesImpl;
import com.dmsBackend.P5Archive.P5RestoreApiService;
import com.dmsBackend.entity.*;

import java.io.*;

import com.dmsBackend.repository.*;
import com.dmsBackend.service.*;
import com.dmsBackend.utils.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.MalformedURLException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Timestamp;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.dmsBackend.response.*;
import com.dmsBackend.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;

import com.dmsBackend.exception.ResourceConflictException;
import com.dmsBackend.exception.ResourceNotFoundException;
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


import java.time.format.DateTimeFormatter;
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
//@CrossOrigin(origins = "http://localhost:3000")
@RestController
@Slf4j
@RequestMapping("/api/documents")
public class DocumentController {

    @Autowired
    private FileEncryptionUtil fileEncryptionUtil;
    @Autowired
    private DocumentHeaderService documentHeaderService;

    @Autowired
    private QRCodeGenerator qrCodeGenerator;

    @Autowired
    private DocumentDetailsService documentDetailsService;

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private ArchiveServicesImpl archiveServices;

    @Autowired
    private DocumentDetailsRepository documentDetailsRepository;

    @Autowired
    private CategoryMasterRepository categoryMasterRepository;

    @Autowired
    private BranchMasterRepository branchMasterRepository;

    @Autowired
    private DepartmentMasterRepository departmentMasterRepository;

    @Autowired
    private  P5RestoreApiService restoreApiService;

    @Autowired
    private BranchMasterService branchMasterService;

    @Autowired
    private AuditLogUtil auditLogUtil;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private DocumentHeaderRepository documentHeaderRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    @Value("${document.archive.path}")
    private String documentArchivePath;


    @Autowired
    DocumentsAuditLogService documentsAuditLogService;


    @Value("${document.sftp.host}") private String sftpHost;
    @Value("${document.sftp.port}") private int sftpPort;
    @Value("${document.sftp.username}") private String sftpUser;
    @Value("${document.sftp.password}") private String sftpPassword;
    @Value("${document.sftp.baseDir}") private String sftpBaseDir;


    private static final Logger logger = LoggerFactory.getLogger(DocumentController.class);

    // ================== DocumentHeader Operations ================== //


    @PostMapping("/save")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveDocumentWithFiles(@RequestBody DocumentSaveRequest documentSaveRequest, HttpServletRequest request) {
        ApiResponse<Map<String, Object>> response = documentHeaderService.saveDocumentWithFiles(documentSaveRequest,request);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PutMapping("/update")
    public ResponseEntity<ApiResponse<MessageResponse>> updateDocumentWithFiles(
            @RequestBody DocumentSaveRequest requestBody,
            @RequestParam(required = false) String version,
            HttpServletRequest request) {

        ApiResponse<MessageResponse> response =
                documentHeaderService.updateDocumentWithFiles(
                        requestBody.getDocumentHeader(),
                        requestBody.getMetadata(),
                        requestBody.getDeletedMetaDataIds(),
                        requestBody.getFilePaths(),
                        version,
                        request
                );

        return ResponseEntity.ok(response);
    }




    //get all enum
    @GetMapping("/docApprovalStatuses")
    public List<Map<String, String>> getAllDocApprovalStatuses() {
        return Arrays.stream(DocApprovalStatus.values())
                .map(status -> Map.of(status.name(), ""))
                .collect(Collectors.toList());
    }

    // Find a document by ID
    @GetMapping("findBy/{id}")
    public ResponseEntity<DocumentHeader> getDocumentHeaderById(@PathVariable Integer id) {
        try {
            DocumentHeader documentHeader = documentHeaderService.findDocumentHeaderById(id);
            return ResponseEntity.ok(documentHeader); // Return 200 OK with document data
        } catch (ResourceNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null); // Return 404 if not found
        }
    }

    @GetMapping("findByBranchId/{id}")
    public ResponseEntity<?> getDocumentHeaderByBranchId(@PathVariable Integer id) {
        List<DocumentHeader> documentHeaders = documentHeaderService.findDocumentHeaderByBranchId(id);

        if (documentHeaders == null || documentHeaders.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("No documents found for branch ID: " + id);
        }

        return ResponseEntity.ok(documentHeaders);
    }

    @GetMapping("findByDepartmrntId/{id}")
    public ResponseEntity<?> getDocumentHeaderByDepartmentId(@PathVariable Integer id) {
        List<DocumentHeader> documentHeaders = documentHeaderService.findDocumentHeaderByDepartmentId(id);

        if (documentHeaders == null || documentHeaders.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("No documents found for Department ID: " + id);
        }

        return ResponseEntity.ok(documentHeaders);
    }



    // Find all documents
    @GetMapping("/getAll")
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
            @RequestParam(value = "rejectionReason", required = false) String rejectionReason,HttpServletRequest request) {

        documentDetailsService.updateDetailStatus(id, status, rejectionReason,request);

        return new ResponseEntity<>(HttpStatus.OK);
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
            List<DocumentHeader> pendingDocuments = documentHeaderService.getAllPendingDocuments();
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
    public ResponseEntity<List<DocumentHeader>> getApprovedByEmployee(
            @RequestHeader("employeeId") Integer employeeId) {

        List<DocumentHeader> approvedDocuments =
                documentHeaderService.findAllApprovedByActionEmployeeId(employeeId);

        return ResponseEntity.ok(approvedDocuments);
    }


    @GetMapping("/byDocumentHeader/{id}/{status}")
    public ResponseEntity<List<DocumentDetailsResponse>> getDocumentsByHeader(
            @PathVariable Integer id,
            @PathVariable String status) {

        DocApprovalStatus docStatus = null;

        if (!"ALL".equalsIgnoreCase(status)) {
            docStatus = DocApprovalStatus.valueOf(status.toUpperCase());
        }

        List<DocumentDetailsResponse> documents =
                documentDetailsService.findDocumentsByHeaderId(id, docStatus);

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
    public ResponseEntity<Map<String, Object>> uploadFiles(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam("category") String category,
            @RequestParam("year") String year,
            @RequestParam("branch") String branch,
            @RequestParam("department") String department,
            @RequestParam("version") String version,
            @RequestParam(value = "waitingRoomIds", required = false) List<Integer> waitingRoomIds) { // ✅ Add this
        try {
            Map<String, Object> result = documentDetailsService.uploadFiles(
                    files, branch, department, category, year, version, waitingRoomIds); // ✅ Pass it

            List<Map<String, Object>> uploadedFiles = (List<Map<String, Object>>) result.get("uploadedFiles");
            List<Map<String, String>> errors = (List<Map<String, String>>) result.get("errors");

            Map<String, Object> response = new HashMap<>();
            response.put("uploadedFiles", uploadedFiles);
            response.put("errors", errors);

            if (errors.isEmpty()) {
                return ResponseEntity.ok(response);
            } else {
                return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT).body(response);
            }
        } catch (RuntimeException e) {
            logger.error("Error occurred during file upload: {}", e.getMessage());
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("uploadedFiles", Collections.emptyList());
            errorResponse.put("errors", List.of(Map.of("file", "unknown", "error", e.getMessage())));

            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);
        }
    }


//   download with linux server

//    @GetMapping("/download/{branch}/{department}/{year}/{category}/{version}/{fileName}")
//    public ResponseEntity<Resource> downloadFile(
//            @PathVariable String branch,
//            @PathVariable String department,
//            @PathVariable String year,
//            @PathVariable String category,
//            @PathVariable String version,
//            @PathVariable String fileName) {
//
//        try {
//            category = URLDecoder.decode(category, StandardCharsets.UTF_8.name());
//            fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8.name());
//
//            // Remote paths (EC2)
//            String currentFilePath = String.format("%s/%s/%s/%s/%s/%s",
//                    sftpBaseDir, branch, department, year, category, version);
//
//            String archiveFilePath = String.format("%s/%s/%s/%s/%s/%s",
//                    documentArchivePath, branch, department, year, category, version);
//
//            String actualRemoteDir = null;
//
//            // 1️⃣ Try current storage first
//            if (SftpUtil.exists(sftpHost, sftpPort, sftpUser, sftpPassword, currentFilePath + "/" + fileName)) {
//                actualRemoteDir = currentFilePath;
//                System.out.println("File found in EC2 storage: " + actualRemoteDir + "/" + fileName);
//            }
//            // 2️⃣ Try archive
//            else if (SftpUtil.exists(sftpHost, sftpPort, sftpUser, sftpPassword, archiveFilePath + "/" + fileName)) {
//                actualRemoteDir = archiveFilePath;
//                System.out.println("File found in EC2 archive: " + actualRemoteDir + "/" + fileName);
//            }
//
//            if (actualRemoteDir == null) {
//                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//            }
//
//            // Download from EC2 to temp file
//            Path tempFile = Files.createTempFile("download_", "_" + fileName);
//            try (OutputStream os = Files.newOutputStream(tempFile)) {
//                SftpUtil.download(
//                        actualRemoteDir, fileName,
//                        os,
//                        sftpHost, sftpPort, sftpUser, sftpPassword
//                );
//            }
//
//            Resource resource = new UrlResource(tempFile.toUri());
//            if (!resource.exists() || !resource.isReadable()) {
//                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//            }
//
//            String mimeType = Files.probeContentType(tempFile);
//            if (mimeType == null) {
//                mimeType = "application/octet-stream";
//            }
//
//            return ResponseEntity.ok()
//                    .contentType(MediaType.parseMediaType(mimeType))
//                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
//                    .body(resource);
//
//        } catch (Exception e) {
//            e.printStackTrace();
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
//        }
//    }


    // with surbhi media
//    @GetMapping("/download/{branch}/{department}/{year}/{category}/{version}/{fileName}")
//    public ResponseEntity<Resource> downloadFile(
//            @PathVariable String branch,
//            @PathVariable String department,
//            @PathVariable String year,
//            @PathVariable String category,
//            @PathVariable String version,
//            @PathVariable String fileName) {
//
//        try {
//            category = URLDecoder.decode(category, StandardCharsets.UTF_8.name());
//            fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8.name());
//
//            // 🔍 Step 1: Lookup document by docName
//            DocumentDetails doc = documentDetailsRepository.findByDocName(fileName);
//
//            // ⚡ Case A: File exists on disk even if DB record missing
//            ResponseEntity<Resource> localResponse = serveFromLocal(branch, department, year, category, version, fileName);
//            if (localResponse.getStatusCode().is2xxSuccessful()) {
//                if (doc == null) {
//                    log.warn("⚠️ File '{}' not found in DB but exists locally — serving directly.", fileName);
//                }
//                return localResponse; // ✅ Serve file directly
//            }
//
//            // ⚡ Case B: DB entry present but archived → handle normally
//            if (doc != null) {
//                if (!Boolean.TRUE.equals(doc.getArchive())) {
//                    return serveFromLocal(branch, department, year, category, version, fileName);
//                }
//
//                if ("ARCHIVED".equalsIgnoreCase(doc.getArchivalStatus())) {
//                    DocumentArchive archive = doc.getDocumentArchive();
//                    if (archive == null) {
//                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//                    }
//
//                    // ✅ Check again before restoring
//                    ResponseEntity<Resource> existingResponse = serveFromLocal(branch, department, year, category, version, fileName);
//                    if (existingResponse.getStatusCode().is2xxSuccessful()) {
//                        log.info("✅ File already restored, skipping restore API call: {}", fileName);
//                        return existingResponse;
//                    }
//
//                    // 🧩 Prepare restore payload
//                    Map<String, Object> restoreRequest = new HashMap<>();
//                    restoreRequest.put("collectionName", archive.getCollectionName());
//                    restoreRequest.put("destinationServer", archive.getSourceServer());
//                    restoreRequest.put("filePathRoot", archive.getFilePathRoot());
//                    restoreRequest.put("instance", 0);
//                    restoreRequest.put("objectName", archive.getObjectName());
//                    restoreRequest.put("options", " ");
//                    restoreRequest.put("priority", archive.getPriority() != null ? archive.getPriority() : 50);
//                    restoreRequest.put("qos", 0);
//
//                    boolean restored = archiveServices.restoreFile(restoreRequest);
//
//                    if (restored) {
//                        documentDetailsRepository.markRestored(archive);
//
//                        // ⏳ Retry check until file available
//                        int maxAttempts = 5;
//                        for (int attempt = 0; attempt < maxAttempts; attempt++) {
//                            ResponseEntity<Resource> fileResponse =
//                                    serveFromLocal(branch, department, year, category, version, fileName);
//                            if (fileResponse.getStatusCode().is2xxSuccessful()) {
//                                return fileResponse;
//                            }
//                            Thread.sleep(2000);
//                        }
//
//                        return ResponseEntity.status(HttpStatus.ACCEPTED).body(null); // still processing
//                    } else {
//                        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(null);
//                    }
//                }
//            }
//
//            // ❌ If neither DB nor file found
//            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//
//        } catch (Exception e) {
//            log.error("❌ Download failed: {}", e.getMessage(), e);
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
//        }
//    }
//


//    with p5 lto

    @GetMapping("/download/{branch}/{department}/{year}/{category}/{version}/{fileName}")
    public ResponseEntity<?> downloadFile(
            @PathVariable String branch,
            @PathVariable String department,
            @PathVariable String year,
            @PathVariable String category,
            @PathVariable String version,
            @PathVariable String fileName,
            @RequestParam(defaultValue = "download") String action,
            HttpServletRequest request) {

        try {
            category = URLDecoder.decode(category, StandardCharsets.UTF_8.name());
            fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8.name());
            System.out.println("file"+fileName);
            DocumentDetails doc = documentDetailsRepository.findByDocName(fileName);

            // Try local file first
            ResponseEntity<Resource> localResponse =
                    serveFromLocal(branch, department, year, category, version, fileName);

            if (localResponse.getStatusCode().is2xxSuccessful()) {
                logAuditIfNeeded(doc, action, request); // Pass the action parameter
                return localResponse;
            }

            if (doc != null) {
                boolean isArchived = Boolean.TRUE.equals(doc.getArchive());
                boolean isRestored = Boolean.TRUE.equals(doc.getRestored());

                if (isArchived && !isRestored) {
                    restoreApiService.restoreFile(doc.getId(), documentStoragePath);

                    return ResponseEntity.status(HttpStatus.ACCEPTED)
                            .body("Restore request is accepted, please wait, it may take some time.");
                }

                ResponseEntity<Resource> response =
                        serveFromLocal(branch, department, year, category, version, fileName);

                if (response.getStatusCode().is2xxSuccessful()) {
                    logAuditIfNeeded(doc, action, request); // Pass the action parameter
                }

                return response;
            }

            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("File not found");

        } catch (Exception e) {
            log.error("Download failed for '{}'", fileName, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Internal server error");
        }
    }



    private void logAuditIfNeeded(DocumentDetails doc,
                                  String action,
                                  HttpServletRequest request) {

        if (doc == null) return;

        Employee employee = currentUser.getCurrentEmployeeOrThrow();

        DocumentDetailsResponse file = new DocumentDetailsResponse();
        file.setId(doc.getId());
        file.setDocName(doc.getDocName());

        // Use the actual action parameter passed from frontend
        String activity = action.equalsIgnoreCase("view")
                ? "View"
                : "Download"; // Default to "Download" if not "view"

        auditLogUtil.logDocumentAction(
                employee,
                "Document",
                activity, // Now this will be "View" or "Download" based on frontend action
                "Success",
                doc.getDocumentHeader().getId(),
                List.of(file),
                Map.of(
                        "action", activity,
                        "fileSize", doc.getFileSizeBytes(),
                        "version", doc.getVersion(),
                        "fileSizeHuman", doc.getFileSizeHuman()
                ),
                request
        );
    }

    //helper for download
//Without Decryption
//    private ResponseEntity<Resource> serveFromLocal(String branch, String department,
//                                                    String year, String category,
//                                                    String version, String fileName) throws IOException {
//        String currentFilePath = String.format("%s/%s/%s/%s/%s/%s/%s",
//                documentStoragePath, branch, department, year, category, version, fileName);
//
//        Path filePath = Paths.get(currentFilePath);
//
//        if (!Files.exists(filePath)) {
//            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//        }
//
//        Resource resource = new UrlResource(filePath.toUri());
//        if (!resource.exists() || !resource.isReadable()) {
//            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
//        }
//
//        String mimeType = Files.probeContentType(filePath);
//        if (mimeType == null) mimeType = "application/octet-stream";
//
//        return ResponseEntity.ok()
//                .contentType(MediaType.parseMediaType(mimeType))
//                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
//                .body(resource);
//    }

    //Send Decrypted file
    private ResponseEntity<Resource> serveFromLocal(String branch, String department,
                                                    String year, String category,
                                                    String version, String fileName) throws IOException {

        Path filePath = Paths.get(
                documentStoragePath, branch, department, year, category, version, fileName
        );

        if (!Files.exists(filePath)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
        }

        InputStream encryptedStream = Files.newInputStream(filePath);
        InputStream decryptedStream;
        try {
            decryptedStream = fileEncryptionUtil.decrypt(encryptedStream);
        } catch (Exception e) {
            throw new IOException("Decryption failed", e);
        }

        Resource resource = new InputStreamResource(decryptedStream);

        String mimeType = Files.probeContentType(filePath);
        if (mimeType == null) mimeType = "application/octet-stream";

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mimeType))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + fileName + "\""
                )
                .body(resource);
    }



    @GetMapping("/pendingByBranch/{branchId}/{departmentId}")
    public ResponseEntity<List<DocumentHeader>> getPendingDocumentsByScope(
            @PathVariable Integer branchId,
            @PathVariable(required = false) Integer departmentId,
            @AuthenticationPrincipal UserDetails userDetails) {

        if (hasRole(userDetails, "ADMIN")) {
            return ResponseEntity.ok(
                    documentHeaderService.getAllPendingDocuments()
            );

        } else if (hasRole(userDetails, "BRANCH ADMIN")) {
            return ResponseEntity.ok(
                    documentHeaderService.getPendingDocumentsByBranch(branchId)
            );

        } else if (hasRole(userDetails, "DEPARTMENT ADMIN")) {
            if (departmentId == null) {
                return ResponseEntity.badRequest().body(Collections.emptyList());
            }
            return ResponseEntity.ok(
                    documentHeaderService.getPendingDocumentsByDepartment(departmentId)
            );
        }

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Collections.emptyList());
    }


    private boolean hasRole(UserDetails userDetails, String role) {
        return userDetails.getAuthorities()
                .stream()
                .anyMatch(a -> a.getAuthority().equalsIgnoreCase(role));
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
        List<DocumentHeader> approvedDocuments = documentHeaderService.findApprovedDocumentsByBranchAdmin(employeeId);
        return ResponseEntity.ok(approvedDocuments);
    }


    @PostMapping("/search")
    public List<DocumentHeader> searchDocuments(
            @RequestBody SearchCriteria searchCriteria) {

        return documentHeaderService.searchDocuments(searchCriteria);
    }


    //for user
    @GetMapping("/document/summary/by/{employeeId}")
    public ResponseEntity<Map<String, Object>> getDocumentSummaryByEmployee(
            @PathVariable Integer employeeId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endDate) {
        Map<String, Object> summary = documentHeaderService.getApprovalSummaryByEmployeeId(employeeId, startDate, endDate);
        return ResponseEntity.ok(summary);
    }

    //branch and department
    @GetMapping("/branch/{branchId}")
    public ResponseEntity<Map<String, Object>> getMonthlySummaryByBranch(
            @PathVariable Integer branchId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endDate) {

        Map<String, Object> response = documentHeaderService.getMonthlyApprovalSummary("branch", branchId, startDate, endDate);
        return ResponseEntity.ok(response);
    }


    @GetMapping("/department/{departmentId}")
    public ResponseEntity<Map<String, Object>> getMonthlySummaryByDepartment(
            @PathVariable Integer departmentId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endDate) {
        Map<String, Object> response = documentHeaderService.getMonthlyApprovalSummary("department", departmentId, startDate, endDate);
        return ResponseEntity.ok(response);
    }

    //system admin

    @GetMapping("/monthly-total")
    public ResponseEntity<Map<String, Object>> getMonthlyTotalSummary(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endDate) {

        Map<String, Object> response = documentHeaderService.getTotalMonthlySummary(startDate, endDate);
        return ResponseEntity.ok(response);
    }


    @GetMapping("/top-branches-summary")
    public ResponseEntity<Map<String, Object>> getTopBranchSummary(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endDate) {

        Map<String, Object> response = documentHeaderService.getTotalSummaryByTopBranches(startDate, endDate);
        return ResponseEntity.ok(response);
    }




    @PostMapping("/export")
    public ResponseEntity<Void> exportDocuments(@RequestBody DocFilterRequest filterRequest, HttpServletResponse response) throws Exception {
        String contentType = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "application/pdf" : "application/vnd.ms-excel";
        String fileExtension = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "pdf" : "xlsx";

        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("AllBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("AllDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("AllCategory");

        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
        } else {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");

            String fromDate = filterRequest.getStartDate() != null
                    ? filterRequest.getStartDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "Start";

            String toDate = filterRequest.getEndDate() != null
                    ? filterRequest.getEndDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "End";

            String approvalStatus = filterRequest.getApprovalStatus() != null
                    ? filterRequest.getApprovalStatus().toString()
                    : "AllStatus";

            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx",
                    branchName, departmentName, categoryName, approvalStatus, fromDate, toDate);
        }

        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");
        documentHeaderService.exportDocuments(response.getOutputStream(), filterRequest);
        return ResponseEntity.ok()
                .header("Exported-File-Name", fileName)
                .build();
    }

    @PostMapping("/export/ById")
    public ResponseEntity<Void> exportDocumentsById(@RequestBody DocFilterRequest filterRequest, HttpServletResponse response) throws Exception {
        // Determine content type and file extension based on request
        String contentType = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "application/pdf" : "application/vnd.ms-excel";
        String fileExtension = "PDF".equalsIgnoreCase(filterRequest.getDocType()) ? "pdf" : "xlsx";

        String branchName = branchMasterRepository.findNameById(filterRequest.getBranchId()).orElse("AllBranch");
        String departmentName = departmentMasterRepository.findNameById(filterRequest.getDepartmentId()).orElse("AllDepartment");
        String categoryName = categoryMasterRepository.findNameById(filterRequest.getCategoryId()).orElse("AllCategory");

        String fileName;
        if ("PDF".equalsIgnoreCase(filterRequest.getDocType())) {
            fileName = String.format("%s_%s_%s.pdf", branchName, departmentName, categoryName);
        } else {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");

            String fromDate = filterRequest.getStartDate() != null
                    ? filterRequest.getStartDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "Start";

            String toDate = filterRequest.getEndDate() != null
                    ? filterRequest.getEndDate().toLocalDateTime().toLocalDate().format(formatter)
                    : "End";

            String approvalStatus = filterRequest.getApprovalStatus() != null
                    ? filterRequest.getApprovalStatus().toString()
                    : "AllStatus";

            fileName = String.format("%s_%s_%s_%s_%s_To_%s.xlsx",
                    branchName, departmentName, categoryName, approvalStatus, fromDate, toDate);
        }

        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");

        documentHeaderService.exportDocumentsById(response.getOutputStream(), filterRequest);

        return ResponseEntity.ok()
                .header("Exported-File-Name", fileName)
                .build();
    }

    //============================QR Codes=======================================
    // View QR Code details


    @GetMapping("/documents/download/qr/{documentId}")
    public ResponseEntity<byte[]> downloadQRCode(@PathVariable Integer documentId) throws IOException {

        DocumentHeader documentHeader = documentHeaderRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id " + documentId));

        String qrPath = documentHeader.getQrPath();
        if (qrPath == null || qrPath.isEmpty()) {
            throw new ResourceNotFoundException("QR Code not found for document with id " + documentId);
        }

        Path qrCodeFilePath = Paths.get(documentStoragePath, qrPath);

        if (!Files.exists(qrCodeFilePath)) {
            throw new ResourceNotFoundException("QR Code file not found at path: " + qrCodeFilePath.toString());
        }

        byte[] qrCodeBytes = Files.readAllBytes(qrCodeFilePath);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + qrCodeFilePath.getFileName()) // Set filename in the response header
                .body(qrCodeBytes);
    }


    //read
    @PostMapping("/read")
    public ResponseEntity<Map<String, String>> readQRCode(@RequestParam("file") MultipartFile file) {
        Path tempFile = null;

        try {
            if (file.isEmpty()) {
                throw new IllegalArgumentException("Uploaded file is empty.");
            }

            tempFile = Files.createTempFile("uploaded-qr", ".png");
            Files.write(tempFile, file.getBytes());

            String qrContent = qrCodeGenerator.readQRCode(tempFile.toString());

            Map<String, String> response = new HashMap<>();
            response.put("qrContent", qrContent);

            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }


    @GetMapping("/findByDocName/{docName}")
    public ResponseEntity<ApiResponse<DocumentHeader>> findProjectByDocName(@PathVariable String docName) {
        ApiResponse<DocumentHeader> response = documentHeaderService.findProjectByDocName(docName);
        HttpStatus status = response.getStatus() == HttpStatus.OK.value() ? HttpStatus.OK : HttpStatus.NOT_FOUND;
        return new ResponseEntity<>(response, status);
    }


    @GetMapping("/top-file-types")
    public List<FileTypeCountDTO> getTopFileTypesYearWise() {
        return documentDetailsService.getTop10FileTypesByYear();
    }

    @GetMapping("/getFile/{fileNo}")
    public ResponseEntity<DocumentResponse2> getDocuments(@PathVariable String fileNo) {
        return ResponseEntity.ok(documentHeaderService.getDocumentsByFileNo(fileNo));
    }

    @GetMapping("/getAllDocument")
    public ResponseEntity<List<DocumentHeader>> getAllDocumentHeaders(@AuthenticationPrincipal Employee currentEmployee) {
        List<DocumentHeader> documentHeaders = documentHeaderService.findAllFilterDocumentHeaders();
        return new ResponseEntity<>(documentHeaders, HttpStatus.OK);
    }


    @PostMapping("/compare")
    public ResponseEntity<ApiResponse<FileCompareResponse>> compareFiles(@RequestBody FileCompareRequest request) {
        logger.info("Comparing files with IDs: {} vs {}", request.getFirstFileId(), request.getSecondFileId());
        ApiResponse<FileCompareResponse> response = documentDetailsService.compareFiles(request);
        return ResponseEntity.status(response.getStatus()).body(response);
    }


    @GetMapping("/getAllDocumentsAuditLog")
    public ResponseEntity<List<DocumentsAuditLog>> getAllDocumentsAuditLog() {
        List<DocumentsAuditLog> documentsAuditLog = documentsAuditLogService.findAllDocumentsAuditLog();
        return new ResponseEntity<>(documentsAuditLog, HttpStatus.OK);
    }

    @PostMapping("/createDocumentsAuditLog")
    public ResponseEntity<ApiResponse<DocumentsAuditLog>> compareFiles(@RequestBody DocumentsAuditLogRequest  request) {
        ApiResponse<DocumentsAuditLog> response = documentsAuditLogService.createLog(request);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @GetMapping("/dateRangeBetween/{start}/{end}")
    public ResponseEntity<ApiResponse<List<DocumentsAuditLog>>> getLogsBetween(
            @PathVariable("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @PathVariable("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {

        LocalDateTime startDateTime = start.atStartOfDay();
        LocalDateTime endDateTime = end.plusDays(1).atStartOfDay().minusNanos(1);
        ApiResponse<List<DocumentsAuditLog>> response = documentsAuditLogService.getLogsBetweenDates(startDateTime, endDateTime);
        return ResponseEntity.ok(response);
    }


    @PutMapping("/delete-status/{id}")
    public ResponseEntity<DocumentDetails> updateDeleteStatus(
            @PathVariable Integer id,
            @RequestParam Boolean isDeleted,
            HttpServletRequest request) {

        return ResponseEntity.ok(
                documentDetailsService.updateDeleteStatus(id, isDeleted, request)
        );
    }

    @GetMapping("/approvedTrashByEmp")
    public ResponseEntity<List<DocumentHeader>> getApprovedTrashByEmployee(
            @RequestHeader("employeeId") Integer employeeId) {

        List<DocumentHeader> trashDocuments =
                documentHeaderService.findAllTrashApprovedByEmployeeId(employeeId);

        return ResponseEntity.ok(trashDocuments);
    }





        // GET: Get all duplicate documents
        @GetMapping("/duplicates")
        public ResponseEntity<ApiResponse<List<DuplicateDocumentResponse>>> getDuplicateDocuments() {
            List<DuplicateDocumentResponse> duplicates = documentHeaderService.getDuplicateDocuments();

            ApiResponse<List<DuplicateDocumentResponse>> response = new ApiResponse<>();
            response.setStatus(HttpStatus.OK.value());
            response.setMessage("Duplicate documents retrieved successfully");
            response.setResponse(duplicates);

            return ResponseEntity.ok(response);
        }

        // DELETE: Delete a single duplicate file
        @DeleteMapping("/duplicates/{duplicateId}")
        public ResponseEntity<ApiResponse<MessageResponse>> deleteDuplicateFile(
                @PathVariable Integer duplicateId,
                HttpServletRequest request) {

            ApiResponse<MessageResponse> response = documentHeaderService.deleteDuplicateFile(duplicateId, request);
            return ResponseEntity.status(response.getStatus()).body(response);
        }

        // DELETE: Delete all duplicates for an original document
        @DeleteMapping("/duplicates/original/{originalId}")
        public ResponseEntity<ApiResponse<MessageResponse>> deleteAllDuplicatesForOriginal(
                @PathVariable Integer originalId,
                HttpServletRequest request) {

            ApiResponse<MessageResponse> response = documentHeaderService.deleteAllDuplicatesForOriginal(originalId, request);
            return ResponseEntity.status(response.getStatus()).body(response);
        }





}
