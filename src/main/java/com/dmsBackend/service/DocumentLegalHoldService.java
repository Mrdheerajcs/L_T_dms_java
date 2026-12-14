package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentLegalHold;
import org.springframework.transaction.annotation.Transactional;

public interface DocumentLegalHoldService {
    @Transactional
    DocumentLegalHold placeHold(Integer headerId, String caseReference, String reason, Integer placedBy);

    @Transactional
    DocumentLegalHold releaseHold(Long holdId, Integer releasedBy);

    boolean isUnderLegalHold(Integer headerId);
}
