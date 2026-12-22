package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentTransferLog;
import com.dmsBackend.entity.TransferOutletType;
import lombok.Data;

import java.time.LocalDate;

@Data
public class TransferLogFilterRequest {
    private TransferOutletType outletType;
    private DocumentTransferLog.TransferStatus transferStatus;
    private Integer branchId;
    private Integer departmentId;
    private Integer categoryId;
    private Integer employeeId;
    private Long retentionPolicyId;
    private Integer documentHeaderId;
    private String jobId;
    private LocalDate fromDate;
    private LocalDate toDate;
    private String searchText; // file name / archive name / outlet identifier
}