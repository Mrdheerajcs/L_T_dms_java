package com.dmsBackend.response;



import lombok.Data;
import java.time.LocalDateTime;
import java.util.Map;

@Data
public class ImportResponse {
    private String importId;
    private boolean success;
    private String message;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    // Database import results
    private Boolean databaseImported;
    private Integer databaseTables;
    private Integer databaseRecords;

    // Files import results
    private Boolean filesImported;
    private Integer filesImportedCount;
    private Integer filesSkipped;

    // Path mapping results
    private Map<String, String> pathMappings;
    private Boolean pathsUpdated;

    private String error;
}
