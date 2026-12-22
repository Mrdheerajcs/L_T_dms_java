package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentTransferLog;
import com.dmsBackend.entity.TransferOutletType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class TransferLogResponse {
    private Long id;
    private Integer documentHeaderId;
    private Integer documentDetailsId;
    private String fileName;
    private String version;
    private String fileSizeHuman;
    private Long fileSizeBytes;

    private TransferOutletType outletType;
    private String outletIdentifier;
    private String sourcePath;
    private String destinationPath;
    private String checksum;

    private Long retentionPolicyId;
    private String archiveName;
    private String jobId;

    private String triggeredBy;
    private Integer triggeredById;
    private LocalDateTime transferStartedOn;
    private LocalDateTime transferCompletedOn;

    private DocumentTransferLog.TransferStatus transferStatus;
    private String failureReason;
    private String remarks;
}