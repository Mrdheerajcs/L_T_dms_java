package com.dmsBackend.response;

import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.entity.RetentionPolicy.TimeUnit;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
public class RetentionPolicyDTO {
    private Long id;
    private String description;
    private Integer retentionPeriodValue;
    private TimeUnit retentionPeriodUnit;
    private Integer retentionPeriodDays;
    private Boolean isActive;
    private RetentionPolicy.PolicyType policyType;
    private Integer departmentId;
    private Integer branchId;
    private LocalDateTime createdOn;
    private LocalDateTime updatedOn;
}