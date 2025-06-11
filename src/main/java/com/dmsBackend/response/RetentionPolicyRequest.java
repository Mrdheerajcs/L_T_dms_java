package com.dmsBackend.response;


import com.dmsBackend.entity.RetentionPolicy.PolicyType;
import com.dmsBackend.entity.RetentionPolicy.TimeUnit;
import lombok.Data;

@Data
public class RetentionPolicyRequest {
    private String description;
    private Integer retentionPeriodValue;
    private TimeUnit retentionPeriodUnit;
    private Boolean isActive;
    private PolicyType policyType;
    private Long departmentId;
    private Long branchId;
}
