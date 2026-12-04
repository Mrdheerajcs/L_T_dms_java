package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.response.OperatorManualResponse;
import com.dmsBackend.service.OperatorManualService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class OperatorManualServiceImpl implements OperatorManualService {

    @Autowired
    private DocumentHeaderRepository documentHeaderRepository;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private AuditLogUtil auditLogUtil;

    // ------------------------------------------------------------------
    // Operator side: list published manuals
    // ------------------------------------------------------------------
    @Override
    @Transactional(readOnly = true)
    public List<OperatorManualResponse> listPublishedManuals() {
        log.info("API CALL → List Operator Manuals");

        List<OperatorManualResponse> result = documentHeaderRepository
                .findByOperatorManualTrueOrderByOperatorManualOnDesc()
                .stream()
                .map(this::toResponse)
                // a manual with no approved file left has nothing to show
                .filter(r -> !r.getFiles().isEmpty())
                .collect(Collectors.toList());

        log.info("SUCCESS → {} operator manuals visible", result.size());
        return result;
    }

    // ------------------------------------------------------------------
    // Owner side: publish / unpublish
    // ------------------------------------------------------------------
    @Override
    @Transactional
    public OperatorManualResponse publish(Integer headerId, HttpServletRequest request) {
        log.info("API CALL → Publish Operator Manual | headerId={}", headerId);

        Employee actor = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader header = findHeader(headerId);

        if (approvedFiles(header).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This document has no approved files yet. "
                            + "Approve at least one file before publishing it to operators.");
        }

        if (Boolean.TRUE.equals(header.getOperatorManual())) {
            log.info("Manual already published | headerId={}", headerId);
            return toResponse(header);
        }

        header.setOperatorManual(true);
        header.setOperatorManualOn(new Timestamp(System.currentTimeMillis()));
        header.setOperatorManualBy(actor.getName());
        documentHeaderRepository.save(header);

        audit(actor, header, "Publish", request);
        log.info("SUCCESS → Manual published | headerId={} by={}", headerId, actor.getName());
        return toResponse(header);
    }

    @Override
    @Transactional
    public void unpublish(Integer headerId, HttpServletRequest request) {
        log.info("API CALL → Unpublish Operator Manual | headerId={}", headerId);

        Employee actor = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader header = findHeader(headerId);

        header.setOperatorManual(false);
        header.setOperatorManualOn(null);
        header.setOperatorManualBy(null);
        documentHeaderRepository.save(header);

        audit(actor, header, "Unpublish", request);
        log.info("SUCCESS → Manual unpublished | headerId={} by={}", headerId, actor.getName());
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------
    private DocumentHeader findHeader(Integer headerId) {
        return documentHeaderRepository.findById(headerId)
                .orElseThrow(() -> new ResourceNotFoundException("DocumentHeader", "id", headerId));
    }

    /** Only APPROVED, not-trashed, not-duplicate files are ever shown to operators. */
    private List<DocumentDetails> approvedFiles(DocumentHeader header) {
        if (header.getDocumentDetails() == null) {
            return List.of();
        }
        return header.getDocumentDetails().stream()
                .filter(d -> d.getStatus() == DocApprovalStatus.APPROVED
                        && !Boolean.TRUE.equals(d.getIsDeleted())
                        && !Boolean.TRUE.equals(d.getIsDuplicate()))
                .collect(Collectors.toList());
    }

    private OperatorManualResponse toResponse(DocumentHeader h) {
        OperatorManualResponse r = new OperatorManualResponse();
        r.setHeaderId(h.getId());
        r.setFileNo(h.getFileNo());
        r.setTitle(h.getTitle());
        r.setSubject(h.getSubject());
        r.setCategory(h.getCategoryMaster() != null ? h.getCategoryMaster().getName() : null);
        r.setPublishedOn(h.getOperatorManualOn());
        r.setPublishedBy(h.getOperatorManualBy());

        for (DocumentDetails d : approvedFiles(h)) {
            OperatorManualResponse.ManualFile f = new OperatorManualResponse.ManualFile();
            f.setDetailId(d.getId());
            f.setFileName(d.getDocName());
            f.setVersion(d.getVersion());
            f.setYear(d.getYearMaster() != null ? d.getYearMaster().getName() : null);
            f.setFileType(d.getFileType());
            f.setFileSizeHuman(d.getFileSizeHuman());
            f.setPageCounts(d.getPageCounts());
            f.setApprovedOn(d.getApprovedOn());
            r.getFiles().add(f);
        }
        return r;
    }

    private void audit(Employee actor, DocumentHeader header, String activity, HttpServletRequest request) {
        try {
            Map<String, Object> details = new HashMap<>();
            details.put("action", activity);
            details.put("title", header.getTitle());
            details.put("fileNo", header.getFileNo());
            auditLogUtil.logDocumentAction(
                    actor, "OperatorManual", activity, "Success",
                    header.getId(), null, details, request);
        } catch (Exception e) {
            log.warn("Audit log failed (non-fatal) | activity={} reason={}", activity, e.getMessage());
        }
    }
}
