package com.dmsBackend.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorageStatusDTO {
    private String label;
    private String path;

    // Folder ka actual data size
    private long folderSizeBytes;

    // Drive level info (jis drive mein folder hai)
    private String driveName;        // e.g. "C:"
    private long driveTotalBytes;
    private long driveFreeBytes;
    private long driveUsedBytes;
    private double driveUsedPercent;

    private boolean folderExists;
    private boolean thresholdCrossed;
    private String status; // OK, WARNING, CRITICAL, INACCESSIBLE

    private String errorMessage; // agar koi error ho
}