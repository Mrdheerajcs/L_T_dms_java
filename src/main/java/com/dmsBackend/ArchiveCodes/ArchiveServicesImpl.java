package com.dmsBackend.ArchiveCodes;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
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

    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${archive.api.login-url}") private String loginUrl;
    @Value("${archive.api.archive-url}") private String archiveUrl;
    @Value("${archive.api.base-url}") private String baseUrl;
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
                            .ifPresentOrElse(job -> processArchive(policy, job),
                                    () -> log.warn("⚠️ No ArchiveJob found for Policy {}", policy.getId()));
                }
            } catch (Exception e) {
                log.error("❌ Error processing policy {}: {}", policy.getId(), e.getMessage(), e);
            }
        }
    }

    private void processArchive(RetentionPolicy policy, ArchiveJob job) {
        try {
            // Always move to IN_PROGRESS if still waiting
            if (job.getStatus() == ArchiveJob.Status.WAITING) {
                job.setStatus(ArchiveJob.Status.IN_PROGRESS);
                archiveJobRepository.save(job);
            }

            Integer branchId   = policy.getBranch() != null ? policy.getBranch().getId() : null;
            Integer deptId     = policy.getDepartment() != null ? policy.getDepartment().getId() : null;
            Integer categoryId = policy.getCategory() != null ? policy.getCategory().getId() : null;

            List<DocumentDetails> details = documentDetailsRepository.findApprovedDetailsWithinPeriod(
                    policy.getFromDate(), policy.getToDate(), branchId, deptId, categoryId);

            if (details.isEmpty()) {
                log.info("No details to archive for policy {}", policy.getId());
                job.setArchivedOn(LocalDateTime.now());
                archiveJobRepository.save(job);
                return; // stays IN_PROGRESS
            }

            job.setTotalFiles(details.size());
            job.setArchivedFiles(0);
            job.setFailedFiles(0);
            job.setTotalDocuments((int) details.stream()
                    .map(DocumentDetails::getDocumentHeader)
                    .distinct()
                    .count());
            job.setArchivedDocuments(0);
            job.setFailedDocuments(0);
            archiveJobRepository.save(job);

            ensureValidToken();

            int archivedDocs = 0;
            int failedDocs = 0;
            int archivedFiles = 0;
            int failedFiles = 0;

            Map<DocumentHeader, List<DocumentDetails>> groupedByHeader =
                    details.stream().collect(Collectors.groupingBy(DocumentDetails::getDocumentHeader));

            for (Map.Entry<DocumentHeader, List<DocumentDetails>> headerEntry : groupedByHeader.entrySet()) {
                DocumentHeader header = headerEntry.getKey();
                List<DocumentDetails> headerDetails = headerEntry.getValue();

                try {
                    ArchiveResult ar = processHeaderDetails(header, headerDetails, job);
                    archivedDocs += ar.archivedDocs;
                    failedDocs   += ar.failedDocs;

                    if (ar.success) {
                        archivedFiles++;
                    } else {
                        failedFiles++;
                        log.warn("Header {} had failures", header.getId());
                    }
                } catch (Exception e) {
                    failedDocs += headerDetails.size();
                    failedFiles++;
                    log.error("❌ Failed processing header {}: {}", header.getId(), e.getMessage(), e);
                }

                // update counters live
                job.setArchivedDocuments(archivedDocs);
                job.setFailedDocuments(failedDocs);
                job.setArchivedFiles(archivedFiles);
                job.setFailedFiles(failedFiles);
                archiveJobRepository.save(job);
            }

            // ---------- Finalize ----------
            if (failedDocs > 0) {
                job.setStatus(ArchiveJob.Status.FAILED);
                log.error("❌ Archiving FAILED for policy {} ({} docs failed)", policy.getId(), failedDocs);
            } else {
                log.info("✅ Archiving completed for policy {} ({} docs archived) → stays IN_PROGRESS",
                        policy.getId(), archivedDocs);
            }

            job.setArchivedOn(LocalDateTime.now());
            archiveJobRepository.save(job);

        } catch (Exception e) {
            log.error("❌ Archiving crashed for Policy {}: {}", policy.getId(), e.getMessage(), e);
            job.setStatus(ArchiveJob.Status.FAILED);
            archiveJobRepository.save(job);
        }
    }

    // small helper
    private static class ArchiveResult { boolean success; int archivedDocs; int failedDocs; }


    private ArchiveResult processHeaderDetails(DocumentHeader header,
                                               List<DocumentDetails> details,
                                               ArchiveJob job) {

        ArchiveResult result = new ArchiveResult();
        int archived = 0;
        int failed = 0;

        // group by version (defensive: treat null/blank version as skip)
        Map<String, List<DocumentDetails>> byVersion = details.stream()
                .filter(d -> d.getVersion() != null && !d.getVersion().trim().isEmpty())
                .collect(Collectors.groupingBy(DocumentDetails::getVersion));

        for (Map.Entry<String, List<DocumentDetails>> verEntry : byVersion.entrySet()) {
            String version = verEntry.getKey();
            List<DocumentDetails> versionDetails = verEntry.getValue();

            if (versionDetails == null || versionDetails.isEmpty()) {
                log.warn("Skipping empty version group for header {} version {}", header.getId(), version);
                continue;
            }

            // components (filenames only)
            List<String> docNames = versionDetails.stream()
                    .map(DocumentDetails::getDocName)
                    .filter(Objects::nonNull)
                    .toList();

            if (docNames.isEmpty()) {
                log.warn("Skipping version {} for header {} because no docNames", version, header.getId());
                continue;
            }

            // calculate common file path root in a robust way
            List<String> paths = versionDetails.stream()
                    .map(DocumentDetails::getPath)
                    .filter(Objects::nonNull)
                    .toList();

            String commonRoot = computeCommonPathRoot(paths);

            // forcefully ensure that filePathRoot never contains a filename
            if (commonRoot != null && !commonRoot.isBlank()) {
                String[] segments = commonRoot.replace("\\", "/").split("/");
                if (segments.length > 0) {
                    String last = segments[segments.length - 1];
                    if (last.contains(".")) { // filename-like segment
                        commonRoot = commonRoot.substring(0, commonRoot.lastIndexOf('/'));
                    }
                }
            }

            String filePathRoot = (commonRoot == null || commonRoot.isBlank())
                    ? "/DMS_Document/" + version
                    : "/DMS_Document/" + commonRoot.replaceAll("^/+", "").replaceAll("/+$", "") + "/" + version;

            Random random = new Random();
            int ranNum = 100 + random.nextInt(900);
            // objectName = fileNo_version
            String objectName = header.getFileNo() + "_" + version + "_" + ranNum;

            // build request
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

            try {
                // Prevent duplicate archive rows: find existing by job+header+objectName
                Optional<DocumentArchive> existingOpt =
                        documentArchiveRepository.findFirstByArchiveJobAndDocumentHeaderAndObjectName(job, header, objectName);

                DocumentArchive archive = existingOpt.orElseGet(DocumentArchive::new);

                // populate archive
                archive.setDocumentHeader(header);
                archive.setCollectionName(header.getCategoryMaster().getName());
                archive.setObjectName(objectName);
                archive.setVersion(version);
                archive.setFilePathRoot(filePathRoot);
                archive.setMedia(media);
                archive.setSourceServer(sourceServer);
                archive.setPriority(priority);
                archive.setComments(header.getTitle());
                archive.setStatus("PENDING");
                archive.setArchiveJob(job);
                archive.setComponents(mapper.valueToTree(docNames));
                archive.setRequestJson(mapper.valueToTree(request));

                // save (create or update)
                archive = documentArchiveRepository.save(archive);
                log.info("Saved archive row id={} objectName={} (status=PENDING)", archive.getArchiveId(), objectName);

                // Call API
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("Authorization", getValidToken());

                HttpEntity<DocumentArchiveRequest> entity = new HttpEntity<>(request, headers);

                ResponseEntity<DocumentArchiveResponse> resp = restTemplate.exchange(
                        archiveUrl, HttpMethod.POST, entity, DocumentArchiveResponse.class);

                String returnedRequestId = null;
                if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null
                        && "ok".equalsIgnoreCase(resp.getBody().getStatusName())) {

                    returnedRequestId = resp.getBody().getRequestId();
                    archive.setStatus("ARCHIVED");
                    archive.setRequestId(returnedRequestId);
                    documentArchiveRepository.save(archive);

                    Long parsedId = null;
                    if (returnedRequestId != null) {
                        try {
                            parsedId = Long.parseLong(returnedRequestId);
                        } catch (NumberFormatException nfe) {
                            log.warn("Returned requestId is not numeric: '{}' for archive id={}", returnedRequestId, archive.getArchiveId());
                        }
                    }

                    // update details
                    for (DocumentDetails d : versionDetails) {
                        d.setArchiveJob(job);
                        d.setArchive(true);
                        if (parsedId != null) {
                            d.setRequestId(parsedId);
                            d.setDocumentArchive(archive);
                        }
                    }
                    documentDetailsRepository.saveAll(versionDetails);

                    archived += versionDetails.size();
                    log.info("✅ Archived headerId={} version={} files={} requestId={}", header.getId(), version, versionDetails.size(), returnedRequestId);

                } else {
                    // API returned failure
                    archive.setStatus("FAILED");
                    String reason = (resp == null) ? "Null response" : ("HTTP " + resp.getStatusCode());
                    archive.setFailedReason(reason);
                    documentArchiveRepository.save(archive);
                    failed += versionDetails.size();
                    log.error("❌ Archive API failed for header {} version {}: {}", header.getId(), version, reason);
                }

            } catch (Exception ex) {
                log.error("❌ Exception during archiving header {} version {}: {}", header.getId(), version, ex.getMessage(), ex);
                failed += versionDetails.size();
            }
        } // end version loop

        result.archivedDocs = archived;
        result.failedDocs = failed;
        result.success = (failed == 0);
        return result;
    }


    private String computeCommonPathRoot(List<String> paths) {
        if (paths == null || paths.isEmpty()) return "";

        // Normalize separators and split
        List<String[]> parts = paths.stream()
                .map(p -> p.replace("\\", "/").split("/"))
                .toList();

        // find minimum length
        int minLen = parts.stream().mapToInt(a -> a.length).min().orElse(0);
        int sameCount = 0;

        for (int i = 0; i < minLen; i++) {
            String seg = parts.get(0)[i];
            boolean allMatch = true;
            for (int j = 1; j < parts.size(); j++) {
                if (!seg.equals(parts.get(j)[i])) {
                    allMatch = false;
                    break;
                }
            }
            if (!allMatch) break;
            sameCount++;
        }

        if (sameCount == 0) return "";

        // build common prefix
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < sameCount; k++) {
            if (sb.length() > 0) sb.append('/');
            sb.append(parts.get(0)[k]);
        }
        String common = sb.toString();

        // If only one input path, the common will include the filename — remove last segment (parent dir)
        if (paths.size() == 1) {
            int lastSlash = common.lastIndexOf('/');
            if (lastSlash > 0) {
                return common.substring(0, lastSlash);
            } else {
                return "";
            }
        }

        // For multiple paths, if the last common segment looks like a filename (contains a dot), remove it
        String lastSegment = common.contains("/") ? common.substring(common.lastIndexOf('/') + 1) : common;
        if (lastSegment.contains(".") || lastSegment.contains(" ")) { // dot likely signals an extension; space is extra defensive
            int lastSlash = common.lastIndexOf('/');
            if (lastSlash > 0) {
                return common.substring(0, lastSlash);
            } else {
                return "";
            }
        }

        return common;
    }


    // ==================== Nightly Reconciliation ====================

    /**
     * Run every night at midnight
     */
//    @Scheduled(cron = "0 0 0 * * ?")
    @Scheduled(cron = "0 09 18 * * ?")
    @Transactional
    public void reconcileInProgressJobs() {
        log.info("🔔 Starting nightly reconciliation...");



        List<ArchiveJob> jobs = archiveJobRepository.findByStatus(ArchiveJob.Status.IN_PROGRESS);
        log.info("📊 Found {} IN_PROGRESS jobs", jobs.size());

        if (jobs.isEmpty()) {
            log.info("No jobs to reconcile today.");
        }

        for (ArchiveJob job : jobs) {
            log.info("➡ Processing job id={} status={}", job.getId(), job.getStatus());
            try {
                processJobStatus(job);
            } catch (Exception e) {
                log.error("❌ Reconciliation failed for job {}: {}", job.getId(), e.getMessage(), e);
            }
        }

        log.info("✅ Nightly reconciliation finished.");
    }

    private void processJobStatus(ArchiveJob job) {
        log.info("   🔹 Reconciling job {}...", job.getId());

        int archivedDocs = 0;
        int failedDocs = 0;

        List<DocumentArchive> archives = documentArchiveRepository.findByArchiveJob(job);
        log.info("   Found {} archives for job {}", archives.size(), job.getId());

        for (DocumentArchive archive : archives) {
            log.info("      🔸 Processing archive id={} docHeaderId={}", archive.getArchiveId(),
                    archive.getDocumentHeader() != null ? archive.getDocumentHeader().getId() : null);

            try {
                String reqUrl = baseUrl + "/requests/" + archive.getRequestId();
                String objUrl = baseUrl + "/objects/info?objectName=" + archive.getObjectName()
                        + "&collectionName=" + archive.getCollectionName();

                log.info("         Request URL: {}", reqUrl);
                log.info("         Object URL: {}", objUrl);

                HttpHeaders headers = new HttpHeaders();
                headers.set("Authorization", getValidToken());
                HttpEntity<Void> entity = new HttpEntity<>(headers);

                ResponseEntity<RequestResponse> reqResp =
                        restTemplate.exchange(reqUrl, HttpMethod.GET, entity, RequestResponse.class);
                ResponseEntity<ObjectResponse> objResp =
                        restTemplate.exchange(objUrl, HttpMethod.GET, entity, ObjectResponse.class);

                log.info("         API responses → reqStatus={}, objStatus={}",
                        reqResp.getBody() != null ? reqResp.getBody().getStatusName() : "null",
                        objResp.getBody() != null ? objResp.getBody().getStatusName() : "null");

                boolean success = isArchiveSuccess(reqResp.getBody(), objResp.getBody());
                log.info("         Archive success? {}", success);

                if (success) {
                    archive.setStatus("ARCHIVED");
                    updateDetails(archive, "ARCHIVED", null);
                    archivedDocs += archive.getComponents().size();
                    log.info("         Archive id={} marked as ARCHIVED, components={}", archive.getArchiveId(),
                            archive.getComponents().size());
                } else {
                    String reason = extractFailureReason(reqResp.getBody(), objResp.getBody());
                    archive.setStatus("FAILED");
                    archive.setFailedReason(reason);
                    updateDetails(archive, "FAILED", reason);
                    failedDocs += archive.getComponents().size();
                    log.info("         Archive id={} FAILED: {}, components={}", archive.getArchiveId(), reason,
                            archive.getComponents().size());
                }

                documentArchiveRepository.save(archive);
                log.info("         Archive id={} saved to DB", archive.getArchiveId());

            } catch (Exception e) {
                log.error("         ❌ API error for archive {}: {}", archive.getArchiveId(), e.getMessage(), e);
                archive.setStatus("FAILED");
                archive.setFailedReason("API call error: " + e.getMessage());
                documentArchiveRepository.save(archive);
                updateDetails(archive, "FAILED", "API call error");
                failedDocs += archive.getComponents().size();
            }
        }

        // update job counters
        job.setArchivedFiles(archivedDocs);
        job.setFailedFiles(failedDocs);
        job.setTotalFiles(archivedDocs + failedDocs);

        if (failedDocs == 0 && archivedDocs > 0) {
            job.setStatus(ArchiveJob.Status.ARCHIVED);
        } else if (archivedDocs > 0 && failedDocs > 0) {
            job.setStatus(ArchiveJob.Status.PARTIAL_SUCCESS);
        } else {
            job.setStatus(ArchiveJob.Status.FAILED);
        }
        job.setArchivedOn(LocalDateTime.now());
        archiveJobRepository.save(job);

        log.info("   🔹 Job {} reconciled → status={} (archived={}, failed={})",
                job.getId(), job.getStatus(), archivedDocs, failedDocs);
    }

    private boolean isArchiveSuccess(RequestResponse req, ObjectResponse obj) {
        return req != null
                && "ok".equalsIgnoreCase(req.getStatusName())
                && obj != null
                && "ok".equalsIgnoreCase(obj.getStatusName())
                && obj.isInserted();
    }

    private String extractFailureReason(RequestResponse req, ObjectResponse obj) {
        if (req != null && !"ok".equalsIgnoreCase(req.getStatusName())) {
            return "Request failed: " + req.getStatusDescription();
        }
        if (obj != null && !"ok".equalsIgnoreCase(obj.getStatusName())) {
            return "Object check failed: " + obj.getStatusDescription();
        }
        return "Unknown error";
    }


    private void updateDetails(DocumentArchive archive, String status, String reason) {
        List<DocumentDetails> details =
                documentDetailsRepository.findByArchiveJobAndDocumentHeader(archive.getArchiveJob(),
                        archive.getDocumentHeader());

        log.info("         Updating {} document details for archive id={}", details.size(), archive.getArchiveId());

        for (DocumentDetails d : details) {
            d.setArchivalStatus(status);
            d.setFailedReason(reason);
        }

        documentDetailsRepository.saveAll(details);
        log.info("         Document details saved for archive id={}", archive.getArchiveId());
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
                .archivedDocuments(job.getArchivedDocuments())
                .archivedFiles(job.getArchivedFiles())
                .failedFiles(job.getFailedFiles())
                .build()
        ).toList();
    }
}

