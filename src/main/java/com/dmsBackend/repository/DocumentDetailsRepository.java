package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentDetailsRepository extends JpaRepository<DocumentDetails, Integer> {

    List<DocumentDetails> findByDocumentHeader(DocumentHeader documentHeader);
    List<DocumentDetails> findByDocumentHeaderId(Integer documentHeaderId);

    DocumentDetails findByDocName (String docName);

    void deleteByDocumentHeader(DocumentHeader documentHeader);


    @Modifying
    @Query("DELETE FROM DocumentDetails d WHERE d.documentHeader = :headerId")
    void deleteByHeaderId(@Param("headerId") Integer headerId);

    Optional<DocumentDetails> findByDocNameAndDocumentHeader(String docName, DocumentHeader documentHeader);

    @Query("SELECT d FROM DocumentDetails d WHERE d.path IS NULL OR NOT d.path LIKE CONCAT(:prefix, '%')")
    List<DocumentDetails> findDocumentsNotArchived(@Param("prefix") String prefix);

}
