package com.dmsBackend.response;

import com.drew.lang.annotations.NotNull;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LegalHoldRequest {
    @NotNull
    private Integer documentHeaderId;
    private Long retentionPolicyId;
    @NotBlank
    private String caseReference;
    @NotBlank private String reason;
}
