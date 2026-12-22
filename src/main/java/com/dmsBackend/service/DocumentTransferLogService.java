package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.DocumentTransferLog;
import com.dmsBackend.entity.TransferOutletType;
import com.dmsBackend.response.TransferLogFilterRequest;
import com.dmsBackend.response.TransferLogResponse;

import java.util.List;

public interface DocumentTransferLogService {

    DocumentTransferLog logTransfer(
            DocumentHeader header,
            DocumentDetails detail,
            TransferOutletType outletType,
            String outletIdentifier,
            String sourcePath,
            String destinationPath,
            String checksum,
            Long retentionPolicyId,
            String archiveName,
            String jobId,
            String triggeredBy,
            Integer triggeredById
    );

    DocumentTransferLog markSuccess(Long logId, String remarks);
    DocumentTransferLog markFailed(Long logId, String failureReason);
    DocumentTransferLog markSkipped(Long logId, String reason);

    List<TransferLogResponse> search(TransferLogFilterRequest request);
}