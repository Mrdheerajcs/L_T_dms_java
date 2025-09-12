package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.DocApprovalStatus;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.service.DocumentsAuditLogService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;

@Service
@RequiredArgsConstructor
public class DocHeaderStatusService {

    private final DocumentDetailsRepository detailsRepo;
    private final DocumentsAuditLogService auditService;

    /**
     * Recalculate and update header.approvalStatus based on current detail statuses.
     */
    @Transactional
    public void recalcAndUpdateHeaderStatus(DocumentHeader header, String performedBy) {
        Integer headerId = header.getId();
        long total = detailsRepo.countByDocumentHeaderId(headerId);
        if (total == 0) {
            // No details -> default to PENDING
            updateHeaderStatusIfChanged(header, DocApprovalStatus.PENDING, performedBy);
            return;
        }

        long pending  = detailsRepo.countByDocumentHeaderIdAndStatus(headerId, DocApprovalStatus.PENDING);
        long approved = detailsRepo.countByDocumentHeaderIdAndStatus(headerId, DocApprovalStatus.APPROVED);
        long rejected = detailsRepo.countByDocumentHeaderIdAndStatus(headerId, DocApprovalStatus.REJECTED);

        DocApprovalStatus newStatus;
        if (pending == total)      newStatus = DocApprovalStatus.PENDING;
        else if (approved == total) newStatus = DocApprovalStatus.APPROVED;
        else if (rejected == total) newStatus = DocApprovalStatus.REJECTED;
        else {
            // Mixed: majority?
            if (pending > approved && pending > rejected)   newStatus = DocApprovalStatus.PARTIALLY_PENDING;
            else if (approved > pending && approved > rejected) newStatus = DocApprovalStatus.PARTIALLY_APPROVED;
            else if (rejected > approved && rejected > pending) newStatus = DocApprovalStatus.PARTIALLY_REJECT;
            else {
                // tie(s) -> priority PENDING > APPROVED > REJECTED
                if (pending == approved && pending >= rejected) newStatus = DocApprovalStatus.PARTIALLY_PENDING;
                else if (pending == rejected && pending >= approved) newStatus = DocApprovalStatus.PARTIALLY_PENDING;
                else if (approved == rejected && approved > 0) newStatus = DocApprovalStatus.PARTIALLY_APPROVED;
                else newStatus = DocApprovalStatus.PARTIALLY_PENDING; // safe default on unexpected tie
            }
        }

        updateHeaderStatusIfChanged(header, newStatus, performedBy);
    }

    private void updateHeaderStatusIfChanged(DocumentHeader header, DocApprovalStatus newStatus, String by) {
        DocApprovalStatus old = header.getApprovalStatus();
        if (old != newStatus) {
            header.setApprovalStatus(newStatus);
            header.setApprovalStatusOn(new Timestamp(System.currentTimeMillis()));
            header.setApprovalStatusBy(by);
//            auditService.log(
//                    "DocumentHeader",
//                    header.getId().longValue(),
//                    "STATUS_RECALC",
//                    old != null ? old.name() : null,
//                    newStatus.name(),
//                    by
//            );
        }
    }
}
