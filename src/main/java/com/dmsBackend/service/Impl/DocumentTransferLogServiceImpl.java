package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.DocumentTransferLogRepository;
import com.dmsBackend.response.TransferLogFilterRequest;
import com.dmsBackend.response.TransferLogResponse;
import com.dmsBackend.service.DocumentTransferLogService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DocumentTransferLogServiceImpl implements DocumentTransferLogService {

    private final DocumentTransferLogRepository repository;

    @Override
    public DocumentTransferLog logTransfer(
            DocumentHeader header,
            DocumentDetails detail,
            TransferOutletType outletType,
            String outletIdentifier,
            String sourcePath,
            String destinationPath,
            String checksum,
            Long retentionPolicyId,
            String archiveName,
            String jobId,
            String triggeredBy,
            Integer triggeredById) {

        DocumentTransferLog logEntry = new DocumentTransferLog();
        logEntry.setDocumentHeaderId(header != null ? header.getId() : null);
        if (detail != null) {
            logEntry.setDocumentDetailsId(detail.getId());
            logEntry.setFileName(detail.getDocName());
            logEntry.setVersion(detail.getVersion());
            logEntry.setFileSizeHuman(detail.getFileSizeHuman());
            try {
                if (detail.getFileSizeBytes() != null) {
                    logEntry.setFileSizeBytes(Long.parseLong(detail.getFileSizeBytes()));
                }
            } catch (Exception ignored) {}
        }

        logEntry.setOutletType(outletType);
        logEntry.setOutletIdentifier(outletIdentifier);
        logEntry.setSourcePath(sourcePath);
        logEntry.setDestinationPath(destinationPath);
        logEntry.setChecksum(checksum);

        logEntry.setRetentionPolicyId(retentionPolicyId);
        logEntry.setArchiveName(archiveName);
        logEntry.setJobId(jobId);

        logEntry.setTriggeredBy(triggeredBy);
        logEntry.setTriggeredById(triggeredById);
        logEntry.setTransferStartedOn(LocalDateTime.now());
        logEntry.setTransferStatus(DocumentTransferLog.TransferStatus.IN_PROGRESS);

        return repository.save(logEntry);
    }

    @Override
    public DocumentTransferLog markSuccess(Long logId, String remarks) {
        DocumentTransferLog entry = repository.findById(logId)
                .orElseThrow(() -> new RuntimeException("Transfer log not found: " + logId));
        entry.setTransferStatus(DocumentTransferLog.TransferStatus.SUCCESS);
        entry.setTransferCompletedOn(LocalDateTime.now());
        entry.setFailureReason(null);
        if (remarks != null) entry.setRemarks(remarks);
        return repository.save(entry);
    }

    @Override
    public DocumentTransferLog markFailed(Long logId, String failureReason) {
        DocumentTransferLog entry = repository.findById(logId)
                .orElseThrow(() -> new RuntimeException("Transfer log not found: " + logId));
        entry.setTransferStatus(DocumentTransferLog.TransferStatus.FAILED);
        entry.setTransferCompletedOn(LocalDateTime.now());
        entry.setFailureReason(failureReason);
        return repository.save(entry);
    }

    @Override
    public DocumentTransferLog markSkipped(Long logId, String reason) {
        DocumentTransferLog entry = repository.findById(logId)
                .orElseThrow(() -> new RuntimeException("Transfer log not found: " + logId));
        entry.setTransferStatus(DocumentTransferLog.TransferStatus.SKIPPED_LEGAL_HOLD);
        entry.setTransferCompletedOn(LocalDateTime.now());
        entry.setFailureReason(reason);
        return repository.save(entry);
    }

    @Override
    public List<TransferLogResponse> search(TransferLogFilterRequest req) {

        Specification<DocumentTransferLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (req.getOutletType() != null) {
                predicates.add(cb.equal(root.get("outletType"), req.getOutletType()));
            }
            if (req.getTransferStatus() != null) {
                predicates.add(cb.equal(root.get("transferStatus"), req.getTransferStatus()));
            }
            if (req.getRetentionPolicyId() != null) {
                predicates.add(cb.equal(root.get("retentionPolicyId"), req.getRetentionPolicyId()));
            }
            if (req.getDocumentHeaderId() != null) {
                predicates.add(cb.equal(root.get("documentHeaderId"), req.getDocumentHeaderId()));
            }
            if (req.getJobId() != null && !req.getJobId().isEmpty()) {
                predicates.add(cb.equal(root.get("jobId"), req.getJobId()));
            }
            if (req.getFromDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("transferStartedOn"),
                        req.getFromDate().atStartOfDay()
                ));
            }
            if (req.getToDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("transferStartedOn"),
                        req.getToDate().atTime(23, 59, 59)
                ));
            }
            if (req.getSearchText() != null && !req.getSearchText().isEmpty()) {
                String like = "%" + req.getSearchText().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fileName")), like),
                        cb.like(cb.lower(root.get("archiveName")), like),
                        cb.like(cb.lower(root.get("outletIdentifier")), like)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return repository.findAll(spec).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private TransferLogResponse mapToResponse(DocumentTransferLog r) {
        return TransferLogResponse.builder()
                .id(r.getId())
                .documentHeaderId(r.getDocumentHeaderId())
                .documentDetailsId(r.getDocumentDetailsId())
                .fileName(r.getFileName())
                .version(r.getVersion())
                .fileSizeHuman(r.getFileSizeHuman())
                .fileSizeBytes(r.getFileSizeBytes())
                .outletType(r.getOutletType())
                .outletIdentifier(r.getOutletIdentifier())
                .sourcePath(r.getSourcePath())
                .destinationPath(r.getDestinationPath())
                .checksum(r.getChecksum())
                .retentionPolicyId(r.getRetentionPolicyId())
                .archiveName(r.getArchiveName())
                .jobId(r.getJobId())
                .triggeredBy(r.getTriggeredBy())
                .triggeredById(r.getTriggeredById())
                .transferStartedOn(r.getTransferStartedOn())
                .transferCompletedOn(r.getTransferCompletedOn())
                .transferStatus(r.getTransferStatus())
                .failureReason(r.getFailureReason())
                .remarks(r.getRemarks())
                .build();
    }
}