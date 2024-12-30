package com.dmsBackend.controller;

import com.dmsBackend.response.ArchiveRequestDTO;
import com.dmsBackend.service.ArchiveService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import lombok.extern.slf4j.Slf4j; // Import Lombok's @Slf4j

import java.sql.Timestamp;
import java.time.LocalDate;



@RestController
@RequestMapping("/archive")
@Slf4j  // Lombok annotation for logging
public class ArchiveController {

    private final ArchiveService archiveService;

    public ArchiveController(ArchiveService archiveService) {
        this.archiveService = archiveService;
    }

    @GetMapping("/download")
    public void downloadArchive(
            @RequestParam("branchId") Integer branchId,
            @RequestParam(value = "departmentId", required = false) Integer departmentId,
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            @RequestParam("userRole") String userRole,
            HttpServletResponse response) {

        // Parsing dates with better handling
        Timestamp parsedFromDate = fromDate != null ? Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
        Timestamp parsedToDate = toDate != null ? Timestamp.valueOf(LocalDate.parse(toDate).atTime(23, 59, 59)) : null;

        // Construct filter DTO
        ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                branchId,
                departmentId,
                parsedFromDate,
                parsedToDate,
                userRole
        );

        try {
            archiveService.streamArchive(filterDTO, response);
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            log.error("Error downloading archive: ", e);
        }
    }


    @GetMapping("/download/all")
    public void downloadAllArchive(
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            HttpServletResponse response) {

        log.info("Starting download of all archives. Date range: {} to {}", fromDate, toDate);

        Timestamp parsedFromDate = fromDate != null ? Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
        Timestamp parsedToDate = toDate != null ? Timestamp.valueOf(LocalDate.parse(toDate).atStartOfDay()) : null;

        // Create DTO with null branch and department IDs to indicate all data should be fetched
        ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                null,   // branchId
                null,   // departmentId
                parsedFromDate,
                parsedToDate,
                "ADMIN"  // Use ADMIN role to ensure full access
        );

        try {
            archiveService.streamArchive(filterDTO, response);
            log.info("Successfully completed all archives download");
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            log.error("Error downloading all archives: ", e);
        }
    }

    @ExceptionHandler(Exception.class)
    public void handleException(Exception e, HttpServletResponse response) {
        log.error("Unexpected error in archive controller: ", e);
        response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

}
