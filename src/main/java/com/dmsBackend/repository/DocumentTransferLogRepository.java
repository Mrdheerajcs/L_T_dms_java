package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentTransferLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocumentTransferLogRepository
        extends JpaRepository<DocumentTransferLog, Long>,
        JpaSpecificationExecutor<DocumentTransferLog> {

    List<DocumentTransferLog> findByDocumentHeaderId(Integer documentHeaderId);

    List<DocumentTransferLog> findByDocumentDetailsId(Integer documentDetailsId);

    List<DocumentTransferLog> findByJobId(String jobId);

    List<DocumentTransferLog> findByRetentionPolicyId(Long retentionPolicyId);
}