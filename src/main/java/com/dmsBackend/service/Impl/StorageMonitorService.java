package com.dmsBackend.service.Impl;

import com.dmsBackend.response.StorageStatusDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class StorageMonitorService {

    private final JavaMailSender mailSender;
    private final JdbcTemplate jdbcTemplate;

    @Value("${storage.alert.threshold.percent:80}")
    private double thresholdPercent;

    @Value("${storage.alert.enabled:true}")
    private boolean alertEnabled;

    @Value("${storage.monitor.paths}")
    private String monitorPathsRaw;

    @Value("${storage.monitor.labels}")
    private String monitorLabelsRaw;

    @Value("${spring.mail.username}")
    private String fromEmail;

    private final Map<String, Boolean> alertedPaths = new ConcurrentHashMap<>();

    // ================= SCHEDULED JOB =================
    @Scheduled(cron = "${storage.alert.check.cron}")
    public void scheduledCheck() {
        if (!alertEnabled) return;
        log.info("⏰ Storage monitor check started at {}", LocalDateTime.now());

        List<StorageStatusDTO> statuses = getStorageStatuses();

        List<StorageStatusDTO> crossed = statuses.stream()
                .filter(StorageStatusDTO::isThresholdCrossed)
                .collect(Collectors.toList());

        List<StorageStatusDTO> freshAlerts = crossed.stream()
                .filter(s -> !alertedPaths.getOrDefault(s.getPath(), false))
                .collect(Collectors.toList());

        if (!freshAlerts.isEmpty()) {
            sendAlertToAdmins(freshAlerts);
            freshAlerts.forEach(s -> alertedPaths.put(s.getPath(), true));
        }

        statuses.stream()
                .filter(s -> !s.isThresholdCrossed())
                .forEach(s -> alertedPaths.put(s.getPath(), false));
    }

    // ================= MAIN API =================
    public List<StorageStatusDTO> getStorageStatuses() {
        String[] paths = monitorPathsRaw.split(",");
        String[] labels = monitorLabelsRaw.split(",");

        List<StorageStatusDTO> result = new ArrayList<>();

        for (int i = 0; i < paths.length; i++) {
            String rawPath = paths[i].trim();
            String label = i < labels.length ? labels[i].trim() : rawPath;

            StorageStatusDTO dto = new StorageStatusDTO();
            dto.setLabel(label);
            dto.setPath(rawPath);

            try {
                Path folderPath = Paths.get(rawPath);

                // ---- 1. Folder ka data size (recursive) ----
                if (Files.exists(folderPath)) {
                    dto.setFolderExists(true);
                    long folderSize = getFolderSize(folderPath);
                    dto.setFolderSizeBytes(folderSize);
                } else {
                    dto.setFolderExists(false);
                    dto.setFolderSizeBytes(0);
                    dto.setErrorMessage("Folder does not exist on server");
                }

                // ---- 2. Drive info (jis drive mein folder hai) ----
                Path root = folderPath.getRoot(); // "C:\" ya "/"
                if (root == null) {
                    // Absolute path nahi hai, resolve karo
                    root = folderPath.toAbsolutePath().getRoot();
                }

                if (root != null && Files.exists(root)) {
                    File driveFile = root.toFile();
                    long total = driveFile.getTotalSpace();
                    long free = driveFile.getUsableSpace();
                    long used = total - free;

                    dto.setDriveName(root.toString());
                    dto.setDriveTotalBytes(total);
                    dto.setDriveFreeBytes(free);
                    dto.setDriveUsedBytes(used);
                    dto.setDriveUsedPercent(total > 0
                            ? Math.round((used * 10000.0 / total)) / 100.0
                            : 0);

                    dto.setThresholdCrossed(dto.getDriveUsedPercent() >= thresholdPercent);
                    dto.setStatus(dto.getDriveUsedPercent() >= 95 ? "CRITICAL"
                            : dto.getDriveUsedPercent() >= thresholdPercent ? "WARNING" : "OK");
                } else {
                    dto.setThresholdCrossed(false);
                    dto.setStatus("INACCESSIBLE");
                    dto.setErrorMessage("Drive root not accessible from server");
                }

            } catch (Exception ex) {
                log.error("Error scanning path {}", rawPath, ex);
                dto.setFolderExists(false);
                dto.setStatus("INACCESSIBLE");
                dto.setThresholdCrossed(false);
                dto.setErrorMessage(ex.getMessage());
            }

            result.add(dto);
        }
        return result;
    }

    // ================= FOLDER SIZE (recursive) =================
    private long getFolderSize(Path path) {
        try (Stream<Path> walk = Files.walk(path)) {
            return walk
                    .filter(Files::isRegularFile)
                    .mapToLong(p -> {
                        try {
                            return Files.size(p);
                        } catch (Exception e) {
                            return 0L;
                        }
                    })
                    .sum();
        } catch (Exception ex) {
            log.warn("Could not calculate folder size for {}: {}", path, ex.getMessage());
            return 0L;
        }
    }

    // ================= ADMIN EMAILS =================
    private List<String> getAdminEmails() {
        String sql = """
            SELECT DISTINCT e.email
            FROM employee e
            INNER JOIN emp_role er ON er.emp_id = e.id
            INNER JOIN role_master rm ON rm.id = er.role_id
            WHERE rm.role = 'ADMIN'
              AND e.email IS NOT NULL
              AND e.email <> ''
        """;
        try {
            return jdbcTemplate.queryForList(sql, String.class);
        } catch (Exception ex) {
            log.error("Failed to fetch admin emails", ex);
            return Collections.emptyList();
        }
    }

    private void sendAlertToAdmins(List<StorageStatusDTO> alerts) {
        List<String> admins = getAdminEmails();
        if (admins.isEmpty()) {
            log.warn("⚠️ No admin emails found. Storage alert skipped.");
            return;
        }

        StringBuilder body = new StringBuilder();
        body.append("Dear Admin,\n\n");
        body.append("Storage threshold (").append(thresholdPercent).append("%) crossed:\n\n");

        for (StorageStatusDTO s : alerts) {
            body.append("• ").append(s.getLabel()).append(" [").append(s.getPath()).append("]\n")
                    .append("   Folder Data: ").append(formatBytes(s.getFolderSizeBytes())).append("\n")
                    .append("   Drive ").append(s.getDriveName()).append(" Usage: ")
                    .append(formatBytes(s.getDriveUsedBytes())).append(" / ")
                    .append(formatBytes(s.getDriveTotalBytes()))
                    .append(" (").append(s.getDriveUsedPercent()).append("%)\n")
                    .append("   Free Space: ").append(formatBytes(s.getDriveFreeBytes())).append("\n\n");
        }

        body.append("Please take necessary action.\n\n— DMS License Server");

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(admins.toArray(new String[0]));
        message.setSubject("🚨 DMS Storage Alert - Threshold Crossed");
        message.setText(body.toString());

        try {
            mailSender.send(message);
            log.info("✅ Storage alert email sent to {} admins", admins.size());
        } catch (Exception ex) {
            log.error("❌ Failed to send storage alert email", ex);
        }
    }

    private String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int idx = (int) (Math.log(bytes) / Math.log(1024));
        return String.format("%.2f %s", bytes / Math.pow(1024, idx), units[idx]);
    }
}