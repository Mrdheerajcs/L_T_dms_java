package com.dmsBackend.ArchiveCodes;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArchiveServicesImpl implements ArchiveService {


    private final RetentionPolicyRepository retentionPolicyRepository;
    private final ArchiveJobRepository archiveJobRepository;
    private final DocumentHeaderRepository documentHeaderRepository;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final DocumentArchiveRepository documentArchiveRepository;
    private final RestTemplate restTemplate;

    @Value("${archive.api.login-url}")
    private String loginUrl;

    @Value("${archive.api.archive-url}")
    private String archiveUrl;

    @Value("${archive.api.username}")
    private String apiUsername;

    @Value("${archive.api.password}")
    private String apiPassword;

    @Value("${archive.api.media}")
    private String media;

    @Value("${archive.api.priority}")
    private Integer priority;

    @Value("${archive.api.qos}")
    private Integer qos;

    @Value("${archive.api.source-server}")
    private String sourceServer;

    @Value("${archive.api.options}")
    private String options;

    @Value("${document.storage.path}")
    private String storagePath;

    private String authToken;
    private LocalDateTime tokenExpiry;


    @Override
    @Transactional
    public void executeDueArchives() {
        List<RetentionPolicy> policies = retentionPolicyRepository.findAllActive();
        log.info("Found {} active policies", policies.size());

        for (RetentionPolicy policy : policies) {
            try {
                LocalDateTime retentionDateTime = policy.getRetentionDateTime();
                if (retentionDateTime != null && retentionDateTime.isBefore(LocalDateTime.now())) {
                    log.info("✅ Policy {} is due for archiving", policy.getId());

                    Optional<ArchiveJob> jobOpt = archiveJobRepository.findByRetentionPolicy(policy);
                    if (jobOpt.isPresent()) {
                        processArchive(policy, jobOpt.get());
                    } else {
                        log.warn("⚠️ No ArchiveJob found for Policy {}", policy.getId());
                    }
                }
            } catch (Exception e) {
                log.error("❌ Error processing policy {}: {}", policy.getId(), e.getMessage(), e);
            }
        }
    }

    private void processArchive(RetentionPolicy policy, ArchiveJob job) {
        try {
            job.setStatus(ArchiveJob.Status.IN_PROGRESS);
            archiveJobRepository.save(job);

            Integer branchId = (policy.getBranch() != null) ? policy.getBranch().getId() : null;
            Integer deptId = (policy.getDepartment() != null) ? policy.getDepartment().getId() : null;
            Integer categoryId = (policy.getCategory() != null) ? policy.getCategory().getId() : null;

            List<DocumentHeader> headers = documentHeaderRepository.findApprovedDocsWithinPeriod(
                    policy.getFromdate(), policy.getTodate(), branchId, deptId, categoryId);

            headers = headers.stream()
                    .filter(header -> !header.isArchive() &&
                            header.getApprovalStatus() == DocApprovalStatus.APPROVED)
                    .collect(Collectors.toList());

            if (headers.isEmpty()) {
                log.info("No documents to archive for policy {}", policy.getId());
                job.setStatus(ArchiveJob.Status.ARCHIVED);
                job.setArchivedOn(LocalDateTime.now());
                archiveJobRepository.save(job);
                return;
            }

            // initialize header + details counts
            job.setTotalFiles(headers.size());
            job.setArchivedFiles(0);
            job.setFailedFiles(0);

            int totalDocs = headers.stream()
                    .mapToInt(h -> h.getDocumentDetails().size())
                    .sum();
            job.setTotalDocuments(totalDocs);
            job.setArchivedDocuments(0);
            job.setFailedDocuments(0);

            archiveJobRepository.save(job);

            ensureValidToken();

            int archivedHeaders = 0;
            int failedHeaders = 0;
            int archivedDocs = 0;
            int failedDocs = 0;
            List<String> failureReasons = new ArrayList<>();

            for (DocumentHeader header : headers) {
                try {
                    ArchiveResult result = processSingleHeader(header, job);

                    if (result.headerArchived) {
                        archivedHeaders++;
                        archivedDocs += result.archivedDocs;
                    } else {
                        failedHeaders++;
                        failedDocs += result.failedDocs;
                        failureReasons.add("Failed to archive header: " + header.getId());
                    }
                } catch (Exception e) {
                    failedHeaders++;
                    failedDocs += header.getDocumentDetails().size();
                    failureReasons.add("Error archiving header " + header.getId() + ": " + e.getMessage());
                    log.error("❌ Failed to archive header {}: {}", header.getId(), e.getMessage(), e);
                }

                // update counts progressively
                job.setArchivedFiles(archivedHeaders);
                job.setFailedFiles(failedHeaders);
                job.setArchivedDocuments(archivedDocs);
                job.setFailedDocuments(failedDocs);
                archiveJobRepository.save(job);
            }

            // final status
            if (failedHeaders == 0 && archivedHeaders > 0) {
                job.setStatus(ArchiveJob.Status.ARCHIVED);
                policy.setIsActive(false);
                retentionPolicyRepository.save(policy);
                log.info("✅ Successfully archived {} headers and {} documents for policy {}",
                        archivedHeaders, archivedDocs, policy.getId());
            } else if (archivedHeaders > 0) {
                job.setStatus(ArchiveJob.Status.PARTIAL_SUCCESS);
                job.setFailedReason(String.join("; ",
                        failureReasons.subList(0, Math.min(5, failureReasons.size()))));
                log.warn("⚠️ Partially archived {} out of {} headers for policy {}",
                        archivedHeaders, headers.size(), policy.getId());
            } else {
                job.setStatus(ArchiveJob.Status.FAILED);
                job.setFailedReason(String.join("; ",
                        failureReasons.subList(0, Math.min(5, failureReasons.size()))));
                log.error("❌ Failed to archive any headers for policy {}", policy.getId());
            }

            job.setArchivedOn(LocalDateTime.now());
            archiveJobRepository.save(job);

        } catch (Exception e) {
            log.error("❌ Archiving failed for Policy {}: {}", policy.getId(), e.getMessage(), e);
            job.setStatus(ArchiveJob.Status.FAILED);
            job.setFailedReason(e.getMessage());
            archiveJobRepository.save(job);
        }
    }

    private static class ArchiveResult {
        boolean headerArchived;
        int archivedDocs;
        int failedDocs;
    }

    private ArchiveResult processSingleHeader(DocumentHeader header, ArchiveJob job) {
        ArchiveResult result = new ArchiveResult();
        try {
            DocumentArchive archive = new DocumentArchive();
            archive.setDocumentHeader(header);
            archive.setCollectionName(header.getCategoryMaster().getName());
            archive.setDocName(header.getTitle());
            archive.setObjectName(header.getFileNo());
            archive.setCreatedAt(LocalDateTime.now());
            archive.setStatus("PENDING");
            archive.setArchiveJob(job);
            documentArchiveRepository.save(archive);

            List<String> filePaths = header.getDocumentDetails().stream()
                    .map(detail -> Paths.get(storagePath, detail.getPath()).toString())
                    .collect(Collectors.toList());

            DocumentArchiveRequest request = DocumentArchiveRequest.builder()
                    .collectionName(header.getCategoryMaster().getName())
                    .comments(header.getTitle())
                    .components(filePaths)
                    .filePathRoot(storagePath)
                    .media(media)
                    .objectName(header.getFileNo())
                    .options(options)
                    .priority(priority)
                    .qos(qos)
                    .sourceServer(sourceServer)
                    .build();

            HttpHeaders httpHeaders = new HttpHeaders();
            httpHeaders.setContentType(MediaType.APPLICATION_JSON);
            httpHeaders.set("Authorization", getValidToken());

            HttpEntity<DocumentArchiveRequest> entity = new HttpEntity<>(request, httpHeaders);

            log.info("Sending archive request for header {}: {}", header.getId(), request);

            ResponseEntity<DocumentArchiveResponse> response = restTemplate.exchange(
                    archiveUrl, HttpMethod.POST, entity, DocumentArchiveResponse.class);

            log.info("Archive API response for header {}: {}", header.getId(), response.getBody());

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                DocumentArchiveResponse archiveResponse = response.getBody();

                if ("ok".equalsIgnoreCase(archiveResponse.getStatusName())) {
                    // ✅ success
                    result.headerArchived = true;
                    result.archivedDocs = header.getDocumentDetails().size();
                    result.failedDocs = 0;

                    archive.setStatus("ARCHIVED");
                    archive.setRequestId(archiveResponse.getRequestId());
                    documentArchiveRepository.save(archive);

                    header.setRequestId(Long.valueOf(archiveResponse.getRequestId()));
                    header.setArchive(true);
                    header.setArchiveJob(job);
                    documentHeaderRepository.save(header);

                    for (DocumentDetails detail : header.getDocumentDetails()) {
                        detail.setArchive(true);
                        detail.setRequestId(Long.valueOf(archiveResponse.getRequestId()));
                    }
                    documentDetailsRepository.saveAll(header.getDocumentDetails());

                } else {
                    // ❌ failed
                    result.headerArchived = false;
                    result.archivedDocs = 0;
                    result.failedDocs = header.getDocumentDetails().size();

                    archive.setStatus("FAILED");
                    archive.setFailedReason(archiveResponse.getStatusDescription());
                    documentArchiveRepository.save(archive);
                }
            } else {
                // ❌ HTTP failure
                result.headerArchived = false;
                result.archivedDocs = 0;
                result.failedDocs = header.getDocumentDetails().size();

                archive.setStatus("FAILED");
                archive.setFailedReason("HTTP Status: " + response.getStatusCode());
                documentArchiveRepository.save(archive);
            }
        } catch (Exception e) {
            result.headerArchived = false;
            result.archivedDocs = 0;
            result.failedDocs = header.getDocumentDetails().size();
            log.error("❌ API call failed for header {}: {}", header.getId(), e.getMessage(), e);
        }
        return result;
    }

    private synchronized String getValidToken() {
        if (authToken == null || tokenExpiry == null || tokenExpiry.isBefore(LocalDateTime.now().minusMinutes(5))) {
            loginAndFetchToken();
        }
        return authToken;
    }

    private synchronized void ensureValidToken() {
        if (authToken == null || tokenExpiry == null || tokenExpiry.isBefore(LocalDateTime.now().minusMinutes(5))) {
            loginAndFetchToken();
        }
    }

    private void loginAndFetchToken() {
        try {
            LoginRequest loginRequest = new LoginRequest(apiUsername, apiPassword);
            ResponseEntity<LoginResponse> response = restTemplate.postForEntity(
                    loginUrl, loginRequest, LoginResponse.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                this.authToken = response.getBody().getToken();
                // The API already returns "Bearer " prefix, so we don't need to add it
                this.tokenExpiry = LocalDateTime.now().plusHours(1);
                log.info("✅ Successfully obtained API token");
            } else {
                throw new RuntimeException("Login failed with status: " + response.getStatusCode());
            }
        } catch (Exception e) {
            log.error("❌ API login failed: {}", e.getMessage(), e);
            throw new RuntimeException("API authentication failed", e);
        }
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