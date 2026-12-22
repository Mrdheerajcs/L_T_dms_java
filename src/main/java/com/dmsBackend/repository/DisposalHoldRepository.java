package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentLegalHold;
import com.dmsBackend.entity.LegalHoldStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Read-only queries on YOUR existing legal hold table. Your own repository is not touched. */
public interface DisposalHoldRepository extends JpaRepository<DocumentLegalHold, Long> {

    /** rows of [headerId, holdId, caseReference, reason, placedOn] */
    @Query("SELECT h.documentHeader.id, h.id, h.caseReference, h.reason, h.placedOn " +
            "FROM DocumentLegalHold h WHERE h.status = :status")
    List<Object[]> findRowsByStatus(@Param("status") LegalHoldStatus status);

    /** rows of [holdId, caseReference, reason, placedOn, placedBy, releasedOn, releasedBy, status] */
    @Query("SELECT h.id, h.caseReference, h.reason, h.placedOn, h.placedBy, h.releasedOn, h.releasedBy, h.status " +
            "FROM DocumentLegalHold h WHERE h.documentHeader.id = :headerId ORDER BY h.placedOn ASC")
    List<Object[]> findHistory(@Param("headerId") Integer headerId);
}
