package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;

@Service
public class LtoHeaderDetailProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(LtoHeaderDetailProcessor.class);

    private final DocumentHeaderRepository headerRepo;
    private final DocumentDetailsRepository detailRepo;
    private final LtoRetentionJobRepository jobRepo;
    private final P5LtoTransferService p5Service;

    public LtoHeaderDetailProcessor(
            DocumentHeaderRepository headerRepo,
            DocumentDetailsRepository detailRepo,
            LtoRetentionJobRepository jobRepo,
            P5LtoTransferService p5Service) {

        this.headerRepo = headerRepo;
        this.detailRepo = detailRepo;
        this.jobRepo = jobRepo;
        this.p5Service = p5Service;
    }

    @Transactional
    public void processHeader(Integer headerId, Long jobId) {

        DocumentHeader header = headerRepo.findById(headerId).orElseThrow();
        boolean headerFailed = false;

        for (DocumentDetails detail : header.getDocumentDetails()) {
            try {
                String p5JobId = p5Service.archive(detail);

                detail.setLtoArchived(true);
                detail.setLtoStatus("ARCHIVED");
                detail.setLtoArchivedOn(new Timestamp(System.currentTimeMillis()));

                jobRepo.incrementArchivedFiles(jobId);

            } catch (Exception ex) {
                log.error("❌ P5 archive failed", ex);

                detail.setLtoStatus("FAILED");
                detail.setLtoFailureReason(ex.getMessage());

                jobRepo.incrementFailedFiles(jobId);
                headerFailed = true;
            }

            detailRepo.save(detail);
        }

        if (headerFailed) {
            jobRepo.incrementFailedHeaders(jobId);
        } else {
            header.setLtoArchived(true);
            header.setLtoArchivedOn(new Timestamp(System.currentTimeMillis()));
            jobRepo.incrementArchivedHeaders(jobId);
        }

        headerRepo.save(header);
    }
}
