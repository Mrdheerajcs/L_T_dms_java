package com.dmsBackend.controller;

import com.dmsBackend.entity.ArchiveReference;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.ArchiveReferenceDTO;
import com.dmsBackend.response.ArchiveRequestDTO;
import com.dmsBackend.service.ArchiveReferenceService;
import com.dmsBackend.service.ArchiveService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/archive")
@Slf4j
public class ArchiveController {
    private final ArchiveService archiveService;
    private final ArchiveReferenceService archiveReferenceService;

    // Add this field to resolve the primaryArchiveStoragePath error
    @Value("${document.archive.path}")
    private String primaryArchiveStoragePath;

    public ArchiveController(ArchiveService archiveService, ArchiveReferenceService archiveReferenceService) {
        this.archiveService = archiveService;
        this.archiveReferenceService = archiveReferenceService;
    }


    @GetMapping("/download")
    public void downloadArchive(
            @RequestParam(value = "branchId", required = false) Integer branchId,
            @RequestParam(value = "departmentId", required = false) Integer departmentId,
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            @RequestParam(value = "userRole", required = false) String userRole,
            @RequestParam(value = "fileTypes", required = false) Set<String> fileTypes,
            HttpServletResponse response) {

        try {
            // Validation
            if (branchId == null) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Branch ID is required\"}");
                return;
            }

            if (fileTypes == null || fileTypes.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"At least one file type must be selected\"}");
                return;
            }

            Timestamp parsedFromDate = fromDate != null ?
                    Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
            Timestamp parsedToDate = toDate != null ?
                    Timestamp.valueOf(LocalDate.parse(toDate).atTime(23, 59, 59)) : null;

            ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                    branchId,
                    departmentId,
                    parsedFromDate,
                    parsedToDate,
                    userRole != null ? userRole : "USER",
                    fileTypes
            );

            // Set proper headers
            response.setContentType("application/zip");
            response.setHeader("Content-Disposition",
                    "attachment; filename=archive_" + LocalDate.now() + ".zip");

            archiveService.streamArchive(filterDTO, response);
            log.info("Successfully completed archive download for branchId: {}", branchId);

        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            log.error("Error downloading archive: ", e);
        }
    }

    @GetMapping("/download/all")
    public void downloadAllArchive(
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            @RequestParam(value = "fileTypes", required = false) Set<String> fileTypes,
            HttpServletResponse response) {

        try {
            log.info("Starting download of all archives. Date range: {} to {}", fromDate, toDate);

            // Validation
            if (fileTypes == null || fileTypes.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"At least one file type must be selected\"}");
                return;
            }

            Timestamp parsedFromDate = fromDate != null ?
                    Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
            Timestamp parsedToDate = toDate != null ?
                    Timestamp.valueOf(LocalDate.parse(toDate).atTime(23, 59, 59)) : null;

            // Create DTO with null branchId and departmentId for "all data" request
            ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                    null, // branchId = null for all data
                    null, // departmentId = null for all data
                    parsedFromDate,
                    parsedToDate,
                    "ADMIN",
                    fileTypes
            );

            // Set proper headers
            response.setContentType("application/zip");
            response.setHeader("Content-Disposition",
                    "attachment; filename=all_archives_" + LocalDate.now() + ".zip");

            archiveService.streamArchive(filterDTO, response);
            log.info("Successfully completed all archives download");

        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            log.error("Error downloading all archives: ", e);
        }
    }



    @GetMapping("/status")
    public ApiResponse<List<ArchiveReferenceDTO>> getArchiveStatus() {
        try {
            List<ArchiveReference> references = archiveReferenceService.getAllArchiveReferences();
            List<ArchiveReferenceDTO> dtos = references.stream()
                    .map(this::convertToDTO)
                    .collect(Collectors.toList());

            return ResponseUtils.createSuccessResponse(dtos, new TypeReference<List<ArchiveReferenceDTO>>() {});
        } catch (Exception e) {
            log.error("Error fetching archive status: ", e);
            return ResponseUtils.createFailureResponse(null, new TypeReference<List<ArchiveReferenceDTO>>() {},
                    "Failed to fetch archive status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    @GetMapping("/status/primary")
    public ApiResponse<List<ArchiveReferenceDTO>> getPrimaryArchiveStatus() {
        try {
            List<ArchiveReference> references = archiveReferenceService.getPrimaryArchiveReferences();
            List<ArchiveReferenceDTO> dtos = references.stream()
                    .map(this::convertToDTO)
                    .collect(Collectors.toList());

            return ResponseUtils.createSuccessResponse(dtos, new TypeReference<List<ArchiveReferenceDTO>>() {});
        } catch (Exception e) {
            log.error("Error fetching primary archive status: ", e);
            return ResponseUtils.createFailureResponse(null, new TypeReference<List<ArchiveReferenceDTO>>() {},
                    "Failed to fetch primary archive status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    @GetMapping("/status/secondary")
    public ApiResponse<List<ArchiveReferenceDTO>> getSecondaryArchiveStatus() {
        try {
            List<ArchiveReference> references = archiveReferenceService.getSecondaryArchiveReferences();
            List<ArchiveReferenceDTO> dtos = references.stream()
                    .map(this::convertToDTO)
                    .collect(Collectors.toList());

            return ResponseUtils.createSuccessResponse(dtos, new TypeReference<List<ArchiveReferenceDTO>>() {});
        } catch (Exception e) {
            log.error("Error fetching secondary archive status: ", e);
            return ResponseUtils.createFailureResponse(null, new TypeReference<List<ArchiveReferenceDTO>>() {},
                    "Failed to fetch secondary archive status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    @GetMapping("/retrieve/{name}")
    public ResponseEntity<InputStreamResource> retrieveArchivedDocument(@PathVariable String name) {
        try {
            ResponseEntity<InputStreamResource> response = archiveReferenceService.retrieveArchivedDocument(name);
            log.info("Successfully retrieved archived document with name: {}", name);
            return response;
        } catch (Exception e) {
            log.error("Error retrieving archived document with name: {}", name, e);
            return ResponseEntity.internalServerError().build();
        }
    }


    @PostMapping("/archive/{documentDetailId}")
    public ApiResponse<ArchiveReferenceDTO> archiveDocument(@PathVariable Integer documentDetailId) {
        try {
            ArchiveReference reference = archiveReferenceService.archiveDocument(documentDetailId);
            ArchiveReferenceDTO dto = convertToDTO(reference);
            return ResponseUtils.createSuccessResponse(dto, new TypeReference<ArchiveReferenceDTO>() {});
        } catch (Exception e) {
            log.error("Error archiving document: ", e);
            return ResponseUtils.createFailureResponse(null, new TypeReference<ArchiveReferenceDTO>() {},
                    "Failed to archive document: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    @PostMapping("/process-retention")
    public ApiResponse<String> processRetentionPolicy() {
        try {
            archiveReferenceService.processRetentionPolicyForArchives();
            return ResponseUtils.createSuccessResponse("Retention policy processing completed successfully",
                    new TypeReference<String>() {});
        } catch (Exception e) {
            log.error("Error processing retention policy: ", e);
            return ResponseUtils.createFailureResponse(null, new TypeReference<String>() {},
                    "Failed to process retention policy: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    @PostMapping("/store")
    public ResponseEntity<Map<String, Object>> storeArchive(
            @RequestParam(required = false) Integer branchId,
            @RequestParam(required = false) Integer departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Set<String> fileTypes,
            @RequestParam(required = false, defaultValue = "false") boolean allDataRequest,
            @RequestParam(required = false) String userRole) {

        Map<String, Object> response = new HashMap<>();

        try {
            log.info("Received archive storage request - branchId: {}, departmentId: {}, fromDate: {}, toDate: {}, fileTypes: {}, allDataRequest: {}",
                    branchId, departmentId, fromDate, toDate, fileTypes, allDataRequest);

            // Convert LocalDate to Timestamp for ArchiveRequestDTO
            Timestamp parsedFromDate = fromDate != null ?
                    Timestamp.valueOf(fromDate.atStartOfDay()) : null;
            Timestamp parsedToDate = toDate != null ?
                    Timestamp.valueOf(toDate.atTime(23, 59, 59)) : null;

            // Create ArchiveRequestDTO - assuming constructor or setters exist
            ArchiveRequestDTO filterDTO = new ArchiveRequestDTO();
            filterDTO.setBranchId(branchId);
            filterDTO.setDepartmentId(departmentId);
            filterDTO.setFromDate(parsedFromDate);
            filterDTO.setToDate(parsedToDate);
            filterDTO.setFileTypes(fileTypes);
            filterDTO.setUserRole(userRole);

            // Set allDataRequest if the setter exists, otherwise handle appropriately
            // You might need to add this field and setter to your ArchiveRequestDTO class
            if (hasSetAllDataRequestMethod()) {
                setAllDataRequestReflectively(filterDTO, allDataRequest);
            }

            // Store the archive and get the file path
            String archiveFilePath = archiveService.createAndStoreArchive(filterDTO);

            response.put("success", true);
            response.put("message", "Archive created and stored successfully");
            response.put("archiveFilePath", archiveFilePath);
            response.put("fileName", Paths.get(archiveFilePath).getFileName().toString());

            log.info("Archive successfully stored at: {}", archiveFilePath);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error storing archive: ", e);
            response.put("success", false);
            response.put("message", "Failed to create and store archive: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    @GetMapping("/download-stored/{fileName}")
    public void downloadStoredArchive(@PathVariable String fileName, HttpServletResponse response) throws IOException {
        try {
            Path archiveFilePath = Paths.get(primaryArchiveStoragePath).resolve(fileName);

            if (!Files.exists(archiveFilePath)) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }

            response.setContentType("application/zip");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            Files.copy(archiveFilePath, response.getOutputStream());
            response.getOutputStream().flush();

            log.info("Successfully downloaded stored archive: {}", fileName);

        } catch (IOException e) {
            log.error("Error downloading stored archive: ", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            throw e;
        }
    }

    // Helper methods for reflection-based setAllDataRequest (temporary solution)
    private boolean hasSetAllDataRequestMethod() {
        try {
            ArchiveRequestDTO.class.getMethod("setAllDataRequest", boolean.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private void setAllDataRequestReflectively(ArchiveRequestDTO dto, boolean allDataRequest) {
        try {
            dto.getClass().getMethod("setAllDataRequest", boolean.class).invoke(dto, allDataRequest);
        } catch (Exception e) {
            log.warn("Could not set allDataRequest field: {}", e.getMessage());
            // Handle gracefully - maybe set a different field or ignore
        }
    }

    private ArchiveReferenceDTO convertToDTO(ArchiveReference reference) {
        ArchiveReferenceDTO dto = new ArchiveReferenceDTO();
        dto.setId(reference.getId());
        dto.setFileName(reference.getFileName());
        dto.setFileSize(reference.getFileSize());
        dto.setArchiveDate(reference.getArchiveDate());
        dto.setStorageType(reference.getStorageType());
        dto.setLastAccessed(reference.getLastAccessed());
        dto.setAccessCount(reference.getAccessCount());
        dto.setSecondaryArchivePath(reference.getSecondaryArchivePath());
        dto.setMovedToSecondaryDate(reference.getMovedToSecondaryDate());
        dto.setRetentionPolicyApplied(reference.getRetentionPolicyApplied());

        if (reference.getBranch() != null) {
            dto.setBranchId(reference.getBranch().getId());
            dto.setBranchName(reference.getBranch().getName());
        }

        if (reference.getDepartment() != null) {
            dto.setDepartmentId(reference.getDepartment().getId());
            dto.setDepartmentName(reference.getDepartment().getName());
        }

        if (reference.getDocumentDetail() != null) {
            dto.setDocumentDetailId(reference.getDocumentDetail().getId());
        }

        return dto;
    }
}