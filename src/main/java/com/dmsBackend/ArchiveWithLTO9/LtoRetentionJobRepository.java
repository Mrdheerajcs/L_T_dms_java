package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.RetentionPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface LtoRetentionJobRepository
        extends JpaRepository<LtoRetentionJob, Long> {

    Optional<LtoRetentionJob>
    findByRetentionPolicyAndStatusIn(
            RetentionPolicy policy,
            List<LtoRetentionJob.JobStatus> statuses
    );

    @Modifying
    @Query("update LtoRetentionJob j set j.totalHeaders = :total where j.id = :jobId")
    void updateTotalHeaders(Long jobId, Integer total);

    @Modifying
    @Query("update LtoRetentionJob j set j.archivedFiles = j.archivedFiles + 1 where j.id = :jobId")
    void incrementArchivedFiles(Long jobId);

    @Modifying
    @Query("update LtoRetentionJob j set j.failedFiles = j.failedFiles + 1 where j.id = :jobId")
    void incrementFailedFiles(Long jobId);

    @Modifying
    @Query("update LtoRetentionJob j set j.archivedHeaders = j.archivedHeaders + 1 where j.id = :jobId")
    void incrementArchivedHeaders(Long jobId);

    @Modifying
    @Query("update LtoRetentionJob j set j.failedHeaders = j.failedHeaders + 1 where j.id = :jobId")
    void incrementFailedHeaders(Long jobId);
}
