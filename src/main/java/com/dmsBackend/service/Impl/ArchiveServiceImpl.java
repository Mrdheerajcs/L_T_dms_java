package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.ArchiveRequestDTO;
import com.dmsBackend.service.ArchiveService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@Slf4j
public class ArchiveServiceImpl implements ArchiveService {

    private final DocumentHeaderRepository documentHeaderRepository;
    private final BranchMasterRepository branchRepository;
    private final DepartmentMasterRepository departmentRepository;

    public ArchiveServiceImpl(
            DocumentHeaderRepository documentHeaderRepository,
            BranchMasterRepository branchRepository,
            DepartmentMasterRepository departmentRepository) {
        this.documentHeaderRepository = documentHeaderRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
    }

    @Value("${document.storage.path}")
    private String baseStoragePath;

    @Override
    public void streamArchive(ArchiveRequestDTO filterDTO, HttpServletResponse response) throws IOException {
        String timestamp = LocalDateTime.now().toString().replace(":", "-");
        String fileName = "archive_" + timestamp + ".zip";

        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        try (ZipOutputStream zipOut = new ZipOutputStream(response.getOutputStream())) {
            if (filterDTO.isAllDataRequest()) {
                log.info("Starting to stream all archives for date range: {} to {}", filterDTO.getFromDate(), filterDTO.getToDate());

                List<BranchMaster> branches = branchRepository.findAll();

                for (BranchMaster branch : branches) {
                    List<DocumentHeader> branchDocuments = new ArrayList<>();
                    List<DepartmentMaster> departments = departmentRepository.findByBranchId(branch.getId());

                    for (DepartmentMaster department : departments) {
                        if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                            branchDocuments.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                                    department.getId(),
                                    filterDTO.getFromDate(),
                                    filterDTO.getToDate()
                            ));
                        } else {
                            branchDocuments.addAll(documentHeaderRepository.findByDepartment(department.getId()));
                        }
                    }

                    if (!branchDocuments.isEmpty()) {
                        streamDocumentsWithinBranch(zipOut, branchDocuments, branch.getName(), filterDTO.getFileTypes());
                        branchDocuments.clear();
                    }
                }
            } else {
                List<DocumentHeader> documents = new ArrayList<>();
                handleDepartmentRequest(filterDTO, documents);

                String branchName = filterDTO.getBranchId() != null ?
                        branchRepository.findById(filterDTO.getBranchId())
                                .map(BranchMaster::getName)
                                .orElse("Unknown Branch") :
                        "Unknown Branch";

                if (!documents.isEmpty()) {
                    streamDocumentsWithinBranch(zipOut, documents, branchName, filterDTO.getFileTypes());
                }
            }

            zipOut.finish();
            log.info("Archive successfully generated and streamed to the client.");

        } catch (IOException e) {
            log.error("Error creating archive: ", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            throw new IOException("Failed to create archive", e);
        }
    }

    private void handleDepartmentRequest(ArchiveRequestDTO filterDTO, List<DocumentHeader> documents) {
        if (filterDTO.getDepartmentId() != null) {
            log.info("Processing request for departmentId: {}", filterDTO.getDepartmentId());

            DepartmentMaster department = departmentRepository.findById(filterDTO.getDepartmentId())
                    .orElseThrow(() -> new RuntimeException("Department not found with ID: " + filterDTO.getDepartmentId()));

            if (filterDTO.getBranchId() != null && !department.getBranch().getId().equals(filterDTO.getBranchId())) {
                throw new RuntimeException("Department does not belong to the specified branch");
            }

            if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                        department.getId(),
                        filterDTO.getFromDate(),
                        filterDTO.getToDate()
                ));
            } else {
                documents.addAll(documentHeaderRepository.findByDepartment(department.getId()));
            }
        } else if (filterDTO.getBranchId() != null) {
            List<DepartmentMaster> departments = departmentRepository.findByBranchId(filterDTO.getBranchId());
            for (DepartmentMaster department : departments) {
                if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                    documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                            department.getId(),
                            filterDTO.getFromDate(),
                            filterDTO.getToDate()
                    ));
                } else {
                    documents.addAll(documentHeaderRepository.findByDepartment(department.getId()));
                }
            }
        }
    }

    private void handleAllDataRequest(ArchiveRequestDTO filterDTO, List<DocumentHeader> documents) {
        log.info("Starting to stream all archives for date range: {} to {}", filterDTO.getFromDate(), filterDTO.getToDate());

        if (filterDTO.getDepartmentId() != null) {
            if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                        filterDTO.getDepartmentId(),
                        filterDTO.getFromDate(),
                        filterDTO.getToDate()
                ));
            } else {
                documents.addAll(documentHeaderRepository.findByDepartment(filterDTO.getDepartmentId()));
            }
            return;
        }

        List<BranchMaster> branches = branchRepository.findAll();
        for (BranchMaster branch : branches) {
            List<DepartmentMaster> departments = departmentRepository.findByBranchId(branch.getId());
            for (DepartmentMaster department : departments) {
                if (filterDTO.getFromDate() != null && filterDTO.getToDate() != null) {
                    documents.addAll(documentHeaderRepository.findByDepartmentAndDateRange(
                            department.getId(),
                            filterDTO.getFromDate(),
                            filterDTO.getToDate()
                    ));
                } else {
                    documents.addAll(documentHeaderRepository.findByDepartment(department.getId()));
                }
            }
        }
    }

    private String getBranchName(Integer branchId) {
        if (branchId != null) {
            return branchRepository.findById(branchId)
                    .map(BranchMaster::getName)
                    .orElse("Unknown Branch");
        }
        return "Unknown Branch";
    }

    private boolean isFileTypeMatched(String fileName, Set<String> fileTypes) {
        if (fileTypes == null || fileTypes.isEmpty()) {
            return true; // If no file types specified, include all files
        }
        return fileTypes.stream()
                .anyMatch(type -> fileName.toLowerCase().endsWith(type.toLowerCase()));
    }

    private void streamDocumentsWithinBranch(ZipOutputStream zipOut, List<DocumentHeader> documents, String branchName, Set<String> fileTypes) throws IOException {
        for (DocumentHeader doc : documents) {
            for (DocumentDetails detail : doc.getDocumentDetails()) {
                try {
                    // Skip if file type doesn't match
                    if (!isFileTypeMatched(detail.getDocName(), fileTypes)) {
                        continue;
                    }

                    String storedPath = detail.getPath().trim();

                    Path filePath;
                    if (storedPath.matches("^[A-Za-z]:\\\\.*") || storedPath.startsWith("/")) {
                        filePath = Paths.get(storedPath.replace("\\", "/"));
                    } else {
                        filePath = Paths.get(baseStoragePath).resolve(storedPath.replace("\\", "/"));
                    }

                    log.debug("Attempting to access file at: {}", filePath.toAbsolutePath());

                    if (Files.exists(filePath)) {
                        try {
                            String deptName = doc.getEmployee() != null && doc.getEmployee().getDepartment() != null
                                    ? doc.getEmployee().getDepartment().getName()
                                    : "Unknown_Department";
                            String yearName = doc.getYearMaster() != null
                                    ? doc.getYearMaster().getName()
                                    : "Unknown_Year";
                            String categoryName = doc.getCategoryMaster() != null
                                    ? doc.getCategoryMaster().getName()
                                    : "Unknown_Category";
                            String version = detail.getVersion() != null
                                    ? detail.getVersion()
                                    : "Unknown_Version";

                            String zipPath = String.format("%s/%s/%s/%s/%s/%s",
                                    sanitizePath(branchName),
                                    sanitizePath(deptName),
                                    sanitizePath(yearName),
                                    sanitizePath(categoryName),
                                    sanitizePath(version),
                                    sanitizePath(detail.getDocName())
                            );

                            byte[] fileContent = Files.readAllBytes(filePath);
                            if (fileContent.length > 0) {
                                addToZip(zipOut, zipPath, fileContent);
                                log.info("Successfully added file to zip: {} (size: {} bytes)", zipPath, fileContent.length);
                            } else {
                                log.warn("File is empty: {}", filePath);
                            }
                        } catch (Exception e) {
                            log.error("Error processing document {}: {}", detail.getDocName(), e.getMessage(), e);
                        }
                    } else {
                        log.warn("File not found at path: {}", filePath.toAbsolutePath());
                    }
                } catch (InvalidPathException e) {
                    log.error("Invalid path for document {}: {}", detail.getDocName(), e.getMessage());
                }
            }
        }
    }

    private String sanitizePath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "Unknown";
        }
        String normalized = path.trim().replace("\\", "/");
        String sanitized = normalized
                .replaceAll("[^a-zA-Z0-9./\\-_]", "_")
                .replaceAll("\\s+", "_");
        return sanitized;
    }

    private void addToZip(ZipOutputStream zipOut, String entryPath, byte[] content) throws IOException {
        try {
            String normalizedPath = entryPath.replace("\\", "/");
            ZipEntry entry = new ZipEntry(normalizedPath);
            zipOut.putNextEntry(entry);
            zipOut.write(content);
            zipOut.closeEntry();
            log.debug("Successfully added entry to zip: {}", normalizedPath);
        } catch (IOException e) {
            log.error("Error adding entry to zip {}: {}", entryPath, e.getMessage(), e);
            throw e;
        }
    }
}