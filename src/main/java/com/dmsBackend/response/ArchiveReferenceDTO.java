package com.dmsBackend.response;

import com.dmsBackend.entity.ArchiveReference;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ArchiveReferenceDTO {
    private Long id;
    private String name;
    private String fileName;
    private Long fileSize;
    private LocalDateTime archiveDate;
    private String storageType;
    private LocalDateTime lastAccessed;
    private Integer accessCount;
    private Integer branchId;
    private String branchName;
    private Integer departmentId;
    private String departmentName;
    private Integer documentDetailId;

    private ArchiveReference.ArchiveStatus status;

    // New fields for two-tier archival
    private String secondaryArchivePath;
    private LocalDateTime movedToSecondaryDate;
    private Boolean retentionPolicyApplied;
    private Long retentionPolicyId;
}
