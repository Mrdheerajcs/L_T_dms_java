package com.dmsBackend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "dms.export")
public class ExportConfiguration {
    private String tempDirectory = "C:/temp/dms_exports";
    private int cleanupDays = 7;
    private String maxFileSize = "500MB";

    // Storage paths from application.properties
    private String documentStoragePath;
    private String waitingRoomStoragePath;
    private String profileStoragePath;
    private String documentArchivePath;
}