package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.RetentionPolicy;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "lto_retention_jobs")
@Data
public class LtoRetentionJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "retention_policy_id", nullable = false, unique = true)
    private RetentionPolicy retentionPolicy;


    private Integer totalHeaders;
    private Integer archivedHeaders;
    private Integer failedHeaders;

    private Integer totalFiles;
    private Integer archivedFiles;
    private Integer failedFiles;

    private LocalDateTime startedOn;
    private LocalDateTime completedOn;

    private String failureReason;

    @Column(nullable = false)
    private JobStatus status;


    public enum JobStatus {
        WAITING,
        IN_PROGRESS,
        COMPLETED,
        FAILED,
        PARTIAL_SUCCESS
    }
}
