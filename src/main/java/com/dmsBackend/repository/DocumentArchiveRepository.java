package com.dmsBackend.repository;


import com.dmsBackend.ArchiveCodes.ArchiveJob;
import com.dmsBackend.entity.DocumentArchive;
import com.dmsBackend.entity.DocumentHeader;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentArchiveRepository extends JpaRepository<DocumentArchive, Integer> {
    Optional<DocumentArchive> findFirstByArchiveJobAndDocumentHeaderAndObjectName(ArchiveJob archiveJob,
                                                                                  DocumentHeader documentHeader,
                                                                                  String objectName);

    List<DocumentArchive> findByArchiveJob(ArchiveJob job);
    List<DocumentArchive> findByArchiveJobId(Long jobId);

}
