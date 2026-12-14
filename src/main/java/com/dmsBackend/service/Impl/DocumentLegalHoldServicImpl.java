package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.DocumentLegalHoldRepository;
import com.dmsBackend.service.DocumentLegalHoldService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentLegalHoldServicImpl implements DocumentLegalHoldService {

    private final DocumentLegalHoldRepository legalHoldRepository;
    private final DocumentHeaderRepository documentHeaderRepository;

    @Override
    @Transactional
    public DocumentLegalHold placeHold(Integer headerId, String caseReference, String reason, Integer placedBy) {
        log.info("Placing legal hold | headerId={} caseRef={}", headerId, caseReference);

        DocumentHeader header = documentHeaderRepository.findById(headerId)
                .orElseThrow(() -> new ResourceNotFoundException("Document header not found"));

        // 🔥 IMPORTANT CHECK: Already archived?
        // Ek header ke andar bahut si files ho sakti hain. Agar koi bhi file archived hai, toh hold nahi lagega.
        boolean anyArchived = header.getDocumentDetails().stream()
                .anyMatch(d -> Boolean.TRUE.equals(d.getArchive()) || "ARCHIVED".equalsIgnoreCase(d.getArchivalStatus()));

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

        return legalHoldRepository.save(hold);
    }

    @Override
    @Transactional
    public DocumentLegalHold releaseHold(Long holdId, Integer releasedBy) {
        DocumentLegalHold hold = legalHoldRepository.findById(holdId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal hold not found"));

        if (hold.getStatus() == LegalHoldStatus.RELEASED) {
            throw new IllegalStateException("Legal hold is already released.");
        }

        hold.setStatus(LegalHoldStatus.RELEASED);
        hold.setReleasedBy(releasedBy);
        hold.setReleasedOn(LocalDateTime.now());

        return legalHoldRepository.save(hold);
    }


    @Override
    public boolean isUnderLegalHold(Integer headerId) {
        return legalHoldRepository.existsByDocumentHeaderIdAndStatus(headerId, LegalHoldStatus.ACTIVE);
    }
}