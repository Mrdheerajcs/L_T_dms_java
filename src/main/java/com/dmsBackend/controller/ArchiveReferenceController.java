package com.dmsBackend.controller;

import com.dmsBackend.entity.ArchiveReference;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.ArchiveReferenceDTO;
import com.dmsBackend.service.ArchiveReferenceService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/archive-reference")
@Slf4j
public class ArchiveReferenceController {

    private final ArchiveReferenceService archiveReferenceService;

    public ArchiveReferenceController(ArchiveReferenceService archiveReferenceService) {
        this.archiveReferenceService = archiveReferenceService;
    }

    @PostMapping("/archive/{documentDetailId}")
    public ResponseEntity<ApiResponse<ArchiveReferenceDTO>> archiveDocument(@PathVariable Integer documentDetailId) {
        try {
            ArchiveReference reference = archiveReferenceService.archiveDocument(documentDetailId);
            ArchiveReferenceDTO dto = convertToDTO(reference);
            return ResponseEntity.ok(ResponseUtils.createSuccessResponse(dto, new TypeReference<>() {}));
        } catch (Exception e) {
            log.error("Error archiving document: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Failed to archive document: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR.value()));
        }
    }

    @GetMapping("/retrieve/{archiveReferenceId}")
    public void retrieveArchivedDocument(
            @PathVariable Long archiveReferenceId,
            HttpServletResponse response) throws IOException {
        archiveReferenceService.retrieveArchivedDocument(archiveReferenceId, response);
    }

    @GetMapping("/branch/{branchId}")
    public ResponseEntity<ApiResponse<List<ArchiveReferenceDTO>>> getByBranch(@PathVariable Integer branchId) {
        List<ArchiveReference> references = archiveReferenceService.getArchiveReferencesByBranch(branchId);
        List<ArchiveReferenceDTO> dtos = references.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(dtos, new TypeReference<>() {}));
    }

    @GetMapping("/department/{departmentId}")
    public ResponseEntity<ApiResponse<List<ArchiveReferenceDTO>>> getByDepartment(@PathVariable Integer departmentId) {
        List<ArchiveReference> references = archiveReferenceService.getArchiveReferencesByDepartment(departmentId);
        List<ArchiveReferenceDTO> dtos = references.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(dtos, new TypeReference<>() {}));
    }

    @GetMapping("/department/{departmentId}/date-range")
    public ResponseEntity<ApiResponse<List<ArchiveReferenceDTO>>> getByDepartmentAndDateRange(
            @PathVariable Integer departmentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate) {
        List<ArchiveReference> references = archiveReferenceService.getArchiveReferencesByDepartmentAndDateRange(
                departmentId, fromDate, toDate);
        List<ArchiveReferenceDTO> dtos = references.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(dtos, new TypeReference<>() {}));
    }

    @GetMapping("/all")
    public ResponseEntity<ApiResponse<List<ArchiveReferenceDTO>>> getAllArchiveReferences() {
        List<ArchiveReference> references = archiveReferenceService.getAllArchiveReferences();
        List<ArchiveReferenceDTO> dtos = references.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ResponseUtils.createSuccessResponse(dtos, new TypeReference<>() {}));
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
