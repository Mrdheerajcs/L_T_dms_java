
package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcType;
import org.hibernate.type.descriptor.jdbc.VarcharJdbcType;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "document_transfer_log",
        indexes = {
                @Index(name = "idx_transfer_header", columnList = "document_header_id"),
                @Index(name = "idx_transfer_detail", columnList = "document_details_id"),
                @Index(name = "idx_transfer_outlet", columnList = "outlet_type"),
                @Index(name = "idx_transfer_status", columnList = "transfer_status"),
                @Index(name = "idx_transfer_date", columnList = "transfer_started_on"),
                @Index(name = "idx_transfer_policy", columnList = "retention_policy_id"),
                @Index(name = "idx_transfer_job", columnList = "job_id")
        }
)
@Getter
@Setter
public class DocumentTransferLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // -------- Document References --------

    @Column(name = "document_header_id", nullable = false)
    private Integer documentHeaderId;

    @Column(name = "document_details_id")
    private Integer documentDetailsId;

    @Column(name = "file_name", length = 500)
    private String fileName;

    @Column(name = "version", length = 50)
    private String version;

    @Column(name = "file_size_human", length = 50)
    private String fileSizeHuman;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    // -------- Outlet Info --------

    @Enumerated(EnumType.STRING)
    @JdbcType(VarcharJdbcType.class)
    @Column(name = "outlet_type", nullable = false, length = 30)
    private TransferOutletType outletType;

    @Column(name = "outlet_identifier", length = 500)
    private String outletIdentifier;

    @Column(name = "source_path", length = 1500)
    private String sourcePath;

    @Column(name = "destination_path", length = 1500)
    private String destinationPath;

    @Column(name = "checksum", length = 255)
    private String checksum;

    // -------- Policy / Job Info --------

    @Column(name = "retention_policy_id")
    private Long retentionPolicyId;

    @Column(name = "archive_name", length = 500)
    private String archiveName;

    @Column(name = "job_id", length = 100)
    private String jobId;

    // -------- Who / When --------

    @Column(name = "triggered_by", length = 255)
    private String triggeredBy;

    @Column(name = "triggered_by_id")
    private Integer triggeredById;

    @Column(name = "transfer_started_on", nullable = false)
    private LocalDateTime transferStartedOn;

    @Column(name = "transfer_completed_on")
    private LocalDateTime transferCompletedOn;

    // -------- Status --------

    @Enumerated(EnumType.STRING)
    @JdbcType(VarcharJdbcType.class)
    @Column(name = "transfer_status", nullable = false, length = 30)
    private TransferStatus transferStatus;

    @Column(name = "failure_reason", length = 1500)
    private String failureReason;

    // -------- Extra --------

    @Column(name = "remarks", length = 2000)
    private String remarks;

    @PrePersist
    protected void onCreate() {
        if (transferStartedOn == null) {
            transferStartedOn = LocalDateTime.now();
        }
    }

    public enum TransferStatus {
        IN_PROGRESS,
        SUCCESS,
        FAILED,
        SKIPPED_LEGAL_HOLD
    }
}
