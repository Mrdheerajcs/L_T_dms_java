package com.dmsBackend.license.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "dms.license")
@Getter
@Setter
public class LicenseProperties {

    private String publicKey;
    private String serverUrl;
    private Integer heartbeatIntervalHours = 72;
    private Boolean heartbeatEnabled = true;
    private Integer offlineGraceDays = 30;
    private String diskPath = "C:/DMS/license.lic";
    private Boolean enforceMaxUsers = true;
    private Boolean enforceConcurrent = true;
    private Boolean readOnlyWhenExpired = true;
    private Integer trialDays = 30;
    private Integer trialMaxUsers = 5;
}