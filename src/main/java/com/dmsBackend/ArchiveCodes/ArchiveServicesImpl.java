package com.dmsBackend.ArchiveCodes;

import com.dmsBackend.entity.DocApprovalStatus;
import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.repository.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArchiveServicesImpl implements ArchiveService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final ArchiveJobRepository archiveJobRepository;
    private final DocumentHeaderRepository documentHeaderRepository;
    private final DocumentDetailsRepository documentDetailsRepository;

    @Value("${document.storage.path}")
    private String storagePath;

    @Value("${document.archive.path}")
    private String archivePath;


    @Override
    @Transactional
    public void executeDueArchives() {
        List<RetentionPolicy> policies = retentionPolicyRepository.findAllActive();
        log.info("Found {} active policies", policies.size());

        for (RetentionPolicy policy : policies) {
            log.info("➡️ Checking Policy ID={} retentionDateTime={}",
                    policy.getId(), policy.getRetentionDateTime());

            LocalDateTime retentionDateTime = policy.getRetentionDateTime();
            if (retentionDateTime != null && retentionDateTime.isBefore(LocalDateTime.now())) {
                log.info("✅ Policy {} is due for archiving", policy.getId());

                Optional<ArchiveJob> jobOpt = archiveJobRepository.findByRetentionPolicy(policy);

                if (jobOpt.isPresent()) {
                    ArchiveJob job = jobOpt.get();
                    try {
                        processArchive(policy, job);
                    } catch (Exception e) {
                        log.error("❌ Archiving failed for Policy {} - {}", policy.getId(), e.getMessage(), e);
                        job.setStatus(ArchiveJob.Status.FAILED);
                        job.setFailedReason(e.getMessage());
                        archiveJobRepository.save(job);
                    }
                } else {
                    log.warn("⚠️ No ArchiveJob found for Policy {}", policy.getId());
                }
            } else {
                log.info("⏳ Policy {} not yet due", policy.getId());
            }
        }
    }


    /**
     * Process archive for a single policy
     */
    private void processArchive(RetentionPolicy policy, ArchiveJob job) throws Exception {
        job.setStatus(ArchiveJob.Status.IN_PROGRESS);
        archiveJobRepository.save(job);

        Integer branchId = (policy.getBranch() != null) ? policy.getBranch().getId() : null;
        Integer deptId   = (policy.getDepartment() != null) ? policy.getDepartment().getId() : null;

        List<DocumentHeader> headers = documentHeaderRepository.findApprovedDocsWithinPeriod(
                policy.getFromdate(),
                policy.getTodate(),
                branchId,
                deptId
        );

        int totalFiles = 0, archivedFiles = 0, failedFiles = 0;
        List<Path> movedFiles = new java.util.ArrayList<>();

        try {
            for (DocumentHeader header : headers) {
                // ✅ Only process if APPROVED and NOT already archived
                if (header.getApprovalStatus() != DocApprovalStatus.APPROVED || header.isArchive()) {
                    continue;
                }

                header.setArchiveJob(job);
                header.setArchive(true); // mark as archived
                documentHeaderRepository.save(header);

                for (DocumentDetails details : header.getDocumentDetails()) {
                    totalFiles++;
                    Path sourceFile = Paths.get(storagePath, details.getPath());
                    Path targetFile = Paths.get(archivePath, details.getPath());

                    try {
                        Files.createDirectories(targetFile.getParent());
                        Files.move(sourceFile, targetFile, StandardCopyOption.REPLACE_EXISTING);

                        // ✅ update path relative to archive root
                        details.setPath(details.getPath());
                        documentDetailsRepository.save(details);

                        movedFiles.add(targetFile);
                        archivedFiles++;
                    } catch (Exception e) {
                        log.error("❌ Failed to move file {} : {}", sourceFile, e.getMessage());
                        failedFiles++;
                    }
                }
            }

            job.setStatus(failedFiles > 0 ? ArchiveJob.Status.FAILED : ArchiveJob.Status.ARCHIVED);
            job.setTotalFiles(totalFiles);
            job.setArchivedFiles(archivedFiles);
            job.setFailedFiles(failedFiles);
            job.setArchivedOn(LocalDateTime.now());
            archiveJobRepository.save(job);

            if (failedFiles == 0) {
                policy.setIsActive(false);
                retentionPolicyRepository.save(policy);
            }

        } catch (Exception e) {
            log.error("⚠️ Rolling back archive for Policy {}", policy.getId(), e);
            rollbackFiles(movedFiles, storagePath);
            throw e;
        }
    }

    /**
     * Rollback only moved files
     */
    private void rollbackFiles(List<Path> movedFiles, String storageRoot) {
        for (Path archivedFile : movedFiles) {
            try {
                Path relative = Paths.get(archivePath).relativize(archivedFile);
                Path restorePath = Paths.get(storageRoot).resolve(relative);
                Files.createDirectories(restorePath.getParent());
                Files.move(archivedFile, restorePath, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                log.error("Rollback failed for file {} : {}", archivedFile, ex.getMessage());
            }
        }
    }

    /**
     * Create zip for a given ArchiveJob (user download)
     */
    @Override
    public File generateArchiveZip(Long jobId) throws IOException {
        ArchiveJob job = archiveJobRepository.findById(jobId)
                .orElseThrow(() -> new RuntimeException("ArchiveJob not found"));

        List<DocumentHeader> headers = documentHeaderRepository.findByArchiveJob(job);
        if (headers.isEmpty()) {
            throw new FileNotFoundException("No documents archived for this job");
        }

        String archiveName = job.getArchiveName();
        if (archiveName == null || archiveName.isBlank()) {
            archiveName = "archive_job_" + jobId;
        }

        archiveName = archiveName.replaceAll("_[0-9]+$", "");

        File zipFile = new File(System.getProperty("java.io.tmpdir"), archiveName + ".zip");

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            for (DocumentHeader header : headers) {
                for (DocumentDetails details : header.getDocumentDetails()) {
                    Path filePath = Paths.get(archivePath, details.getPath());
                    if (Files.exists(filePath)) {
                        ZipEntry entry = new ZipEntry(details.getPath());
                        zos.putNextEntry(entry);
                        Files.copy(filePath, zos);
                        zos.closeEntry();
                    }
                }
            }
        }

        return zipFile;
    }


    @Override
    public List<ArchiveJobDTO> getArchiveJobs(Integer branch, Integer department, ArchiveJob.Status status) {
        List<ArchiveJob> jobs = archiveJobRepository.findByFilters(branch, department, status);
        return jobs.stream().map(job -> ArchiveJobDTO.builder()
                .id(job.getId())
                .policyType(job.getPolicyType())
                .fromDate(job.getFromDate())
                .toDate(job.getToDate())
                .archiveDateTime(job.getArchiveDateTime())
                .archivedDateTime(job.getArchivedOn())
                .archiveName(job.getArchiveName())
                .branchName(job.getBranch() != null ? job.getBranch().getName() : null)
                .branchId(job.getBranch() != null ? job.getBranch().getId() : null)
                .departmentName(job.getDepartment() != null ? job.getDepartment().getName() : null)
                .departmentId(job.getDepartment() != null ? job.getDepartment().getId() : null)
                .description(job.getDescription())
                .status(job.getStatus())
                .totalFiles(job.getTotalFiles())
                .archivedFiles(job.getArchivedFiles())
                .failedFiles(job.getFailedFiles())
                .build()
        ).toList();
    }

}
