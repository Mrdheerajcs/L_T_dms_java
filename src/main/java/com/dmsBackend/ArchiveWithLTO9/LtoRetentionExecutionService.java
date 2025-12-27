package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.RetentionPolicyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@EnableAsync
@EnableScheduling
public class LtoRetentionExecutionService {

    private static final Logger log =
            LoggerFactory.getLogger(LtoRetentionExecutionService.class);

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final DocumentHeaderRepository documentHeaderRepository;
    private final LtoRetentionJobRepository jobRepository;
    private final LtoHeaderDetailProcessor headerProcessor;

    public LtoRetentionExecutionService(
            RetentionPolicyRepository retentionPolicyRepository,
            DocumentHeaderRepository documentHeaderRepository,
            LtoRetentionJobRepository jobRepository,
            LtoHeaderDetailProcessor headerProcessor) {

        this.retentionPolicyRepository = retentionPolicyRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.jobRepository = jobRepository;
        this.headerProcessor = headerProcessor;
    }

    @Scheduled(cron = "*/20 * * * * *")
    public void executeRetentionJobs() {

        log.info("🔄 Retention scheduler triggered");

        List<RetentionPolicy> policies =
                retentionPolicyRepository.findAll().stream()
                        .filter(RetentionPolicy::getIsActive)
                        .filter(p -> {
                            LocalDateTime dt = p.getRetentionDateTime();
                            return dt == null || !dt.isAfter(LocalDateTime.now());
                        })
                        .toList();

        for (RetentionPolicy policy : policies) {
            startJob(policy);
        }
    }

    @Transactional
    public void startJob(RetentionPolicy policy) {

        boolean running =
                jobRepository.findByRetentionPolicyAndStatusIn(
                        policy,
                        List.of(LtoRetentionJob.JobStatus.IN_PROGRESS)
                ).isPresent();

        if (running) {
            log.warn("⚠ Job already running for policy {}", policy.getId());
            return;
        }

        LtoRetentionJob job = new LtoRetentionJob();
        job.setRetentionPolicy(policy);
        job.setStatus(LtoRetentionJob.JobStatus.IN_PROGRESS);
        job.setStartedOn(LocalDateTime.now());

        job.setTotalHeaders(0);
        job.setArchivedHeaders(0);
        job.setFailedHeaders(0);
        job.setTotalFiles(0);
        job.setArchivedFiles(0);
        job.setFailedFiles(0);

        jobRepository.saveAndFlush(job);

        processJobAsync(job.getId());
    }

    @Async
    public void processJobAsync(Long jobId) {

        log.info("🚀 Processing job async id={}", jobId);

        try {
            LtoRetentionJob job = jobRepository.findById(jobId).orElseThrow();

            List<DocumentHeader> headers =
                    documentHeaderRepository.findEligibleForRetention(
                            job.getRetentionPolicy().getFromDate(),
                            job.getRetentionPolicy().getToDate(),
                            job.getRetentionPolicy().getBranch(),
                            job.getRetentionPolicy().getDepartment(),
                            job.getRetentionPolicy().getCategory()
                    );

            jobRepository.updateTotalHeaders(jobId, headers.size());

            for (DocumentHeader header : headers) {
                headerProcessor.processHeader(header.getId(), jobId);
            }

            finalizeJob(jobId);

        } catch (Exception ex) {
            log.error("❌ Job failed", ex);
            markJobFailed(jobId, ex.getMessage());
        }
    }

    @Transactional
    public void finalizeJob(Long jobId) {

        LtoRetentionJob job = jobRepository.findById(jobId).orElseThrow();

        if (job.getFailedFiles() == 0) {
            job.setStatus(LtoRetentionJob.JobStatus.COMPLETED);
        } else if (job.getArchivedFiles() > 0) {
            job.setStatus(LtoRetentionJob.JobStatus.PARTIAL_SUCCESS);
        } else {
            job.setStatus(LtoRetentionJob.JobStatus.FAILED);
        }

        job.setCompletedOn(LocalDateTime.now());
        jobRepository.save(job);

        log.info("✅ Job {} finished with {}", jobId, job.getStatus());
    }

    @Transactional
    public void markJobFailed(Long jobId, String reason) {
        LtoRetentionJob job = jobRepository.findById(jobId).orElseThrow();
        job.setStatus(LtoRetentionJob.JobStatus.FAILED);
        job.setFailureReason(reason);
        job.setCompletedOn(LocalDateTime.now());
        jobRepository.save(job);
    }
}
