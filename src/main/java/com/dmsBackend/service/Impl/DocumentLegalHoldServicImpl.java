package com.dmsBackend.service.Impl;

import com.dmsBackend.ArchiveWithLTO9.LtoRetentionJob;
import com.dmsBackend.ArchiveWithLTO9.LtoRetentionJobRepository;
import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.DocumentLegalHoldRepository;
import com.dmsBackend.repository.RetentionPolicyRepository;
import com.dmsBackend.response.DocumentsAuditLogRequest;
import com.dmsBackend.service.DocumentLegalHoldService;
import com.dmsBackend.service.DocumentsAuditLogService;
import com.dmsBackend.utils.CurrentUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentLegalHoldServicImpl implements DocumentLegalHoldService {

    private final DocumentLegalHoldRepository legalHoldRepository;
    private final DocumentHeaderRepository documentHeaderRepository;

    private final DocumentDetailsRepository documentDetailsRepository;

    private final RetentionPolicyRepository retentionPolicyRepository;

    private final LtoRetentionJobRepository ltoRetentionJobRepository;

    @Autowired
    private DocumentsAuditLogService documentsAuditLogService;

    private final CurrentUser currentUser;


    @Override
    @Transactional
    public DocumentLegalHold placeHold(Integer headerId, String caseReference, String reason, Integer placedBy) {
        log.info("Placing legal hold | headerId={} caseRef={}", headerId, caseReference);

        DocumentHeader header = documentHeaderRepository.findById(headerId)
                .orElseThrow(() -> new ResourceNotFoundException("Document header not found"));

        // 🔥 IMPORTANT CHECK: Already archived?
        boolean anyArchived = header.getDocumentDetails().stream()
                .anyMatch(d -> Boolean.TRUE.equals(d.getArchive())
                        || "ARCHIVED".equalsIgnoreCase(d.getArchivalStatus())
                        || Boolean.TRUE.equals(d.getLtoArchived()));

        if (anyArchived) {
            throw new IllegalStateException("Document is already archived. Please restore it before placing a legal hold.");
        }

        // Already hold active?
        if (legalHoldRepository.existsByDocumentHeaderIdAndStatus(headerId, LegalHoldStatus.ACTIVE)) {
            throw new IllegalStateException("An active legal hold already exists for this document.");
        }

        DocumentLegalHold hold = new DocumentLegalHold();
        hold.setDocumentHeader(header);
        hold.setCaseReference(caseReference);
        hold.setReason(reason);
        hold.setStatus(LegalHoldStatus.ACTIVE);
        hold.setPlacedBy(placedBy);
        hold.setPlacedOn(LocalDateTime.now());

        DocumentLegalHold saved = legalHoldRepository.save(hold);

        // 🔥 AUDIT LOG — Legal Hold placed
        try {
            Employee actor = currentUser.getCurrentEmployeeOrThrow();

            DocumentsAuditLogRequest req = new DocumentsAuditLogRequest();
            req.setFormName("Approved Document");
            req.setActivity("Place Legal Hold");
            req.setStatus("Success");
            req.setDocumentId(headerId);
            req.setDocumentName(header.getFileNo());
            req.setDocumentDetailsId(null);
            req.setEmployeeId(actor.getId());

            Map<String, Object> details = new HashMap<>();
            details.put("holdId", saved.getId());
            details.put("caseReference", caseReference);
            details.put("reason", reason);
            details.put("headerTitle", header.getTitle());
            details.put("status", LegalHoldStatus.ACTIVE.name());

            req.setDetailsJson(details);
            documentsAuditLogService.createLog(req);

            log.info("📊 Audit log created for legal hold placement | holdId={}", saved.getId());
        } catch (Exception e) {
            log.warn("Audit log write failed (non-fatal) | placeHold | reason={}", e.getMessage());
        }

        return saved;
    }


    @Override
    @Transactional
    public DocumentLegalHold releaseHold(Long holdId, Integer releasedBy) {
        DocumentLegalHold hold = legalHoldRepository.findById(holdId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal hold not found"));

        if (hold.getStatus() == LegalHoldStatus.RELEASED) {
            throw new IllegalStateException("Legal hold is already released.");
        }

        Integer headerId = hold.getDocumentHeader().getId();
        String caseReference = hold.getCaseReference();

        hold.setStatus(LegalHoldStatus.RELEASED);
        hold.setReleasedBy(releasedBy);
        hold.setReleasedOn(LocalDateTime.now());
        DocumentLegalHold saved = legalHoldRepository.save(hold);

        // 🔥 Catch-up job create karein
        createCatchUpJobIfNeeded(headerId);

        // 🔥 AUDIT LOG — Legal Hold released
        try {
            DocumentHeader header = documentHeaderRepository.findById(headerId).orElse(null);
            Employee actor = currentUser.getCurrentEmployeeOrThrow();

            DocumentsAuditLogRequest req = new DocumentsAuditLogRequest();
            req.setFormName("Approved Document");
            req.setActivity("Release Legal Hold");
            req.setStatus("Success");
            req.setDocumentId(headerId);
            req.setDocumentName(header != null ? header.getFileNo() : null);
            req.setDocumentDetailsId(null);
            req.setEmployeeId(actor.getId());

            Map<String, Object> details = new HashMap<>();
            details.put("holdId", saved.getId());
            details.put("caseReference", caseReference);
            details.put("releasedBy", releasedBy);
            details.put("releasedOn", saved.getReleasedOn());
            details.put("status", LegalHoldStatus.RELEASED.name());

            req.setDetailsJson(details);
            documentsAuditLogService.createLog(req);

            log.info("📊 Audit log created for legal hold release | holdId={}", saved.getId());
        } catch (Exception e) {
            log.warn("Audit log write failed (non-fatal) | releaseHold | reason={}", e.getMessage());
        }

        return saved;
    }
    private void createCatchUpJobIfNeeded(Integer headerId) {
        log.info("🔍 Checking catch-up archive eligibility for headerId={}", headerId);

        // 1. Header ke unarchived approved files dhoondhein
        List<DocumentDetails> unarchived = documentDetailsRepository
                .findByDocumentHeaderId(headerId).stream()
                .filter(d -> d.getStatus() == DocApprovalStatus.APPROVED)
                .filter(d -> !Boolean.TRUE.equals(d.getArchive()))
                .filter(d -> !Boolean.TRUE.equals(d.getLtoArchived()))
                .collect(Collectors.toList());

        if (unarchived.isEmpty()) {
            log.info("No unarchived approved documents for headerId={} — skip", headerId);
            return;
        }

        // 2. Har file ke approvedOn ke liye policy dhoondhein
        Map<RetentionPolicy, List<DocumentDetails>> policyGrouped = new HashMap<>();

        for (DocumentDetails doc : unarchived) {
            if (doc.getApprovedOn() == null) {
                log.warn("Skipping docId={} — approvedOn is null", doc.getId());
                continue;
            }

//            LocalDateTime approvedOn = doc.getApprovedOn().toLocalDateTime();

            LocalDateTime approvedOn = doc.getApprovedOn() != null
                    ? doc.getApprovedOn().toLocalDateTime()
                    : null;
            List<RetentionPolicy> policies = retentionPolicyRepository.findAllPoliciesByApprovedOn(approvedOn);

            if (policies.isEmpty()) {
                log.info("No policy covers approvedOn={} for docId={} — skip this file", approvedOn, doc.getId());
                continue;
            }

            // Latest policy use karein
            RetentionPolicy policy = policies.get(0);
            policyGrouped.computeIfAbsent(policy, k -> new ArrayList<>()).add(doc);
        }

        if (policyGrouped.isEmpty()) {
            log.info("No applicable policies for headerId={} — no catch-up job needed", headerId);
            return;
        }

        // 3. Har policy ke liye catch-up job banayein
        for (Map.Entry<RetentionPolicy, List<DocumentDetails>> entry : policyGrouped.entrySet()) {
            RetentionPolicy policy = entry.getKey();
            List<DocumentDetails> policyFiles = entry.getValue();

            // Duplicate check
            boolean existingPending = ltoRetentionJobRepository
                    .findByRetentionPolicyIdAndStatus(policy.getId(), LtoRetentionJob.JobStatus.PENDING)
                    .stream()
                    .anyMatch(j -> headerId.equals(j.getSpecificDocumentHeaderId()));

            if (existingPending) {
                log.info("Catch-up job already exists for headerId={} policyId={}", headerId, policy.getId());
                continue;
            }

            // Naya catch-up job banayein
            LtoRetentionJob job = new LtoRetentionJob();
            job.setRetentionPolicy(policy);
            job.setStatus(LtoRetentionJob.JobStatus.PENDING);
            job.setStartedOn(LocalDateTime.now());
            job.setSpecificDocumentHeaderId(headerId);
            job.setTotalFiles(0);
            job.setArchivedFiles(0);
            job.setFailedFiles(0);
            job.setTotalHeaders(0);
            job.setArchivedHeaders(0);
            job.setFailedHeaders(0);

            ltoRetentionJobRepository.save(job);
            log.info("✅ Catch-up job created | jobId={} policyId={} headerId={} fileCount={}",
                    job.getId(), policy.getId(), headerId, policyFiles.size());
        }
    }

    @Override
    public boolean isUnderLegalHold(Integer headerId) {
        return legalHoldRepository.existsByDocumentHeaderIdAndStatus(headerId, LegalHoldStatus.ACTIVE);
    }
}