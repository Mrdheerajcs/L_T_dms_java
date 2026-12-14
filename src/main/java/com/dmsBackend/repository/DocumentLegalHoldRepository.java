package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentLegalHold;
import com.dmsBackend.entity.LegalHoldStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentLegalHoldRepository extends JpaRepository<DocumentLegalHold, Long> {

    // Active hold check for a header
    Optional<DocumentLegalHold> findByDocumentHeaderIdAndStatus(Integer documentHeaderId, LegalHoldStatus status);

    // List all holds for a header (active + released)
    List<DocumentLegalHold> findByDocumentHeaderId(Integer documentHeaderId);

    // Check if any active hold exists for a header
    boolean existsByDocumentHeaderIdAndStatus(Integer documentHeaderId, LegalHoldStatus status);
}