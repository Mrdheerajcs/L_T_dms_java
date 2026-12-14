package com.dmsBackend.response;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LegalHoldResponse {
    private Long id;
    private Integer documentHeaderId;
    private Long retentionPolicyId;
    private String caseReference;
    private String reason;
    private String status;
    private LocalDateTime placedOn;
    private Integer placedBy;
    private LocalDateTime releasedOn;
    private Integer releasedBy;
}