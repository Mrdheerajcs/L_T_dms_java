package com.dmsBackend.ArchiveCodes;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
@Slf4j
public class ArchiveServicesImpl implements ArchiveService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final ArchiveJobRepository archiveJobRepository;
    private final DocumentDetailsRepository documentDetailsRepository;
    private final DocumentArchiveRepository documentArchiveRepository;
    private final RestTemplate restTemplate;

    @Value("${archive.api.login-url}") private String loginUrl;
    @Value("${archive.api.archive-url}") private String archiveUrl;
    @Value("${archive.api.username}") private String apiUsername;
    @Value("${archive.api.password}") private String apiPassword;
    @Value("${archive.api.media}") private String media;
    @Value("${archive.api.priority}") private Integer priority;
    @Value("${archive.api.qos}") private Integer qos;
    @Value("${archive.api.source-server}") private String sourceServer;
    @Value("${archive.api.options}") private String options;

    private String authToken;
    private LocalDateTime tokenExpiry;

    @Override
    @Transactional
    public void executeDueArchives() {
        List<RetentionPolicy> policies = retentionPolicyRepository.findAllActive();
        log.info("Found {} active policies", policies.size());

        for (RetentionPolicy policy : policies) {
            try {
                if (policy.getRetentionDateTime() != null &&
                        policy.getRetentionDateTime().isBefore(LocalDateTime.now())) {

                    log.info("✅ Policy {} is due for archiving", policy.getId());
                    archiveJobRepository.findByRetentionPolicy(policy)
                            .ifPresentOrElse(
                                    job -> processArchive(policy, job),
                                    () -> log.warn("⚠️ No ArchiveJob found for Policy {}", policy.getId())
                            );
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

            Integer branchId   = policy.getBranch() != null ? policy.getBranch().getId() : null;
            Integer deptId     = policy.getDepartment() != null ? policy.getDepartment().getId() : null;
            Integer categoryId = policy.getCategory() != null ? policy.getCategory().getId() : null;

            // ✅ Fetch APPROVED & archive=false details
            List<DocumentDetails> details = documentDetailsRepository.findApprovedDetailsWithinPeriod(
                    policy.getFromdate(), policy.getTodate(), branchId, deptId, categoryId);

            if (details.isEmpty()) {
                log.info("No details to archive for policy {}", policy.getId());
                job.setStatus(ArchiveJob.Status.ARCHIVED);
                job.setArchivedOn(LocalDateTime.now());
                archiveJobRepository.save(job);
                return;
            }

            job.setTotalDocuments(details.size());
            job.setArchivedDocuments(0);
            job.setFailedDocuments(0);
            archiveJobRepository.save(job);

            ensureValidToken();

            int archivedDocs = 0;
            int failedDocs = 0;
            List<String> failureReasons = new ArrayList<>();

            // ✅ Group by Header
            Map<DocumentHeader, List<DocumentDetails>> grouped = details.stream()
                    .collect(Collectors.groupingBy(DocumentDetails::getDocumentHeader));

            for (Map.Entry<DocumentHeader, List<DocumentDetails>> entry : grouped.entrySet()) {
                DocumentHeader header = entry.getKey();
                List<DocumentDetails> headerDetails = entry.getValue();

                try {
                    ArchiveResult result = processHeaderDetails(header, headerDetails, job);

                    archivedDocs += result.archivedDocs;
                    failedDocs   += result.failedDocs;

                    if (!result.success) {
                        failureReasons.add("Failed to archive header: " + header.getId());
                    }

                } catch (Exception e) {
                    failedDocs += headerDetails.size();
                    failureReasons.add("Error archiving header " + header.getId() + ": " + e.getMessage());
                    log.error("❌ Failed header {}: {}", header.getId(), e.getMessage(), e);
                }

                job.setArchivedDocuments(archivedDocs);
                job.setFailedDocuments(failedDocs);
                archiveJobRepository.save(job);
            }

            // ✅ Final Job Status
            if (failedDocs == 0 && archivedDocs > 0) {
                job.setStatus(ArchiveJob.Status.ARCHIVED);
                policy.setIsActive(false);
                retentionPolicyRepository.save(policy);
                log.info("✅ Archived {} docs for policy {}", archivedDocs, policy.getId());
            } else if (archivedDocs > 0) {
                job.setStatus(ArchiveJob.Status.PARTIAL_SUCCESS);
                job.setFailedReason(String.join("; ", failureReasons));
            } else {
                job.setStatus(ArchiveJob.Status.FAILED);
                job.setFailedReason(String.join("; ", failureReasons));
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
        boolean success;
        int archivedDocs;
        int failedDocs;
    }

    /**
     * ✅ Handles grouping by version under each header
     */
    private ArchiveResult processHeaderDetails(DocumentHeader header, List<DocumentDetails> details, ArchiveJob job) {
        ArchiveResult result = new ArchiveResult();
        int archived = 0, failed = 0;

        // Group details by version
        Map<String, List<DocumentDetails>> versionGroups = details.stream()
                .collect(Collectors.groupingBy(DocumentDetails::getVersion));

        for (Map.Entry<String, List<DocumentDetails>> versionEntry : versionGroups.entrySet()) {
            String version = versionEntry.getKey();
            List<DocumentDetails> versionDetails = versionEntry.getValue();

            try {
                List<String> docNames = versionDetails.stream()
                        .map(DocumentDetails::getDocName).toList();

                // ✅ Build filePathRoot from first doc
                String path = versionDetails.get(0).getPath();
                String filePathRoot = "/DMS_Document/" + path.substring(0, path.lastIndexOf('/'));

                // ✅ ObjectName = fileNo_version
                String objectName = header.getFileNo() + "_" + version;

                DocumentArchiveRequest request = DocumentArchiveRequest.builder()
                        .collectionName(header.getCategoryMaster().getName())
                        .comments(header.getTitle())
                        .components(docNames)
                        .filePathRoot(filePathRoot)
                        .media(media)
                        .objectName(objectName)
                        .options(options)
                        .priority(priority)
                        .qos(qos)
                        .sourceServer(sourceServer)
                        .build();

                // Persist before sending
                DocumentArchive archive = new DocumentArchive();
                archive.setDocumentHeader(header);
                archive.setCollectionName(header.getCategoryMaster().getName());
                archive.setDocName(header.getTitle());
                archive.setObjectName(objectName);
                archive.setFilePathRoot(filePathRoot);
                archive.setMedia(media);
                archive.setSourceServer(sourceServer);
                archive.setPriority(priority);
                archive.setComments(header.getTitle());
                archive.setStatus("PENDING");
                archive.setArchiveJob(job);
                archive.setComponents(new ObjectMapper().valueToTree(docNames));
                archive.setRequestJson(new ObjectMapper().valueToTree(request));
                documentArchiveRepository.save(archive);

                // Call API
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("Authorization", getValidToken());

                HttpEntity<DocumentArchiveRequest> entity = new HttpEntity<>(request, headers);
                ResponseEntity<DocumentArchiveResponse> response =
                        restTemplate.exchange(archiveUrl, HttpMethod.POST, entity, DocumentArchiveResponse.class);

                if (response.getStatusCode().is2xxSuccessful() &&
                        response.getBody() != null &&
                        "ok".equalsIgnoreCase(response.getBody().getStatusName())) {

                    archive.setStatus("ARCHIVED");
                    archive.setRequestId(response.getBody().getRequestId());
                    documentArchiveRepository.save(archive);

                    for (DocumentDetails d : versionDetails) {
                        d.setArchive(true);
                        d.setRequestId(Long.valueOf(response.getBody().getRequestId()));
                    }
                    documentDetailsRepository.saveAll(versionDetails);

                    archived += versionDetails.size();

                } else {
                    archive.setStatus("FAILED");
                    archive.setFailedReason("API error: " + response.getStatusCode());
                    documentArchiveRepository.save(archive);
                    failed += versionDetails.size();
                }

            } catch (Exception e) {
                log.error("❌ Error archiving header {} version {}: {}", header.getId(), version, e.getMessage(), e);
                failed += versionDetails.size();
            }
        }

        result.archivedDocs = archived;
        result.failedDocs = failed;
        result.success = failed == 0;
        return result;
    }

    private synchronized String getValidToken() {
        if (authToken == null || tokenExpiry == null || tokenExpiry.isBefore(LocalDateTime.now().minusMinutes(5))) {
            loginAndFetchToken();
        }
        return authToken;
    }

    private void ensureValidToken() {
        getValidToken();
    }

    private void loginAndFetchToken() {
        try {
            LoginRequest loginRequest = new LoginRequest(apiUsername, apiPassword);
            ResponseEntity<LoginResponse> response = restTemplate.postForEntity(loginUrl, loginRequest, LoginResponse.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                this.authToken = response.getBody().getToken();
                this.tokenExpiry = LocalDateTime.now().plusHours(1);
                log.info("✅ Obtained API token");
            } else {
                throw new RuntimeException("Login failed: " + response.getStatusCode());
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

