package com.dmsBackend.controller;

import com.dmsBackend.response.ArchiveRequestDTO;
import com.dmsBackend.service.ArchiveService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import lombok.extern.slf4j.Slf4j; // Import Lombok's @Slf4j

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Set;


@RestController
@RequestMapping("/archive")
@Slf4j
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
            @RequestParam("fileTypes") Set<String> fileTypes,
            HttpServletResponse response) {

        Timestamp parsedFromDate = fromDate != null ?
                Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
        Timestamp parsedToDate = toDate != null ?
                Timestamp.valueOf(LocalDate.parse(toDate).atTime(23, 59, 59)) : null;

        ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                branchId,
                departmentId,
                parsedFromDate,
                parsedToDate,
                userRole,
                fileTypes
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
            @RequestParam("fileTypes") Set<String> fileTypes,
            HttpServletResponse response) {

        log.info("Starting download of all archives. Date range: {} to {}", fromDate, toDate);

        Timestamp parsedFromDate = fromDate != null ?
                Timestamp.valueOf(LocalDate.parse(fromDate).atStartOfDay()) : null;
        Timestamp parsedToDate = toDate != null ?
                Timestamp.valueOf(LocalDate.parse(toDate).atStartOfDay()) : null;

        ArchiveRequestDTO filterDTO = new ArchiveRequestDTO(
                null,
                null,
                parsedFromDate,
                parsedToDate,
                "ADMIN",
                fileTypes
        );

        try {
            archiveService.streamArchive(filterDTO, response);
            log.info("Successfully completed all archives download");
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            log.error("Error downloading all archives: ", e);
        }
    }
}
