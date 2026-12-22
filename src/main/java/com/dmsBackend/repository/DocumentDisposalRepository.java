package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentDisposal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DocumentDisposalRepository extends JpaRepository<DocumentDisposal, Integer> {

    Optional<DocumentDisposal> findByDocumentHeaderId(Integer documentHeaderId);

    List<DocumentDisposal> findByStatusOrderByEligibleOnAsc(String status);

    List<DocumentDisposal> findByStatusOrderByDecisionOnDesc(String status);

    List<DocumentDisposal> findByStatusAndDecisionOnBetweenOrderByDecisionOnDesc(
            String status, LocalDateTime from, LocalDateTime to);

    /** Disposed documents whose bin time is over and files are not yet deleted for good. */
    List<DocumentDisposal> findByStatusAndPurgedOnIsNullAndPurgeOnLessThanEqual(String status, LocalDateTime now);
}
