package com.dmsBackend.service;

import com.dmsBackend.config.ExportConfiguration;
import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.*;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ExportConfiguration exportConfig;

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    public File exportDatabaseToCSV() throws Exception {
        String timestamp = LocalDateTime.now().format(DATE_FORMATTER);
        String exportDir = exportConfig.getTempDirectory() + "/database_" + timestamp;
        Files.createDirectories(Paths.get(exportDir));

        List<String> tableNames = getAllTableNames();
        log.info("Found {} tables to export: {}", tableNames.size(), tableNames);

        int tablesExported = 0;
        for (String tableName : tableNames) {
            if (exportTableToCSV(tableName, exportDir)) {
                tablesExported++;
            }
        }

        // Create metadata file
        createMetadataFile(exportDir, tableNames, tablesExported);

        // Create ZIP file
        String zipFileName = exportConfig.getTempDirectory() + "/DMS_Database_" + timestamp + ".zip";
        File zipFile = createZipFile(exportDir, zipFileName);

        log.info("Database export completed: {} tables exported, file: {}",
                tablesExported, zipFile.getName());

        return zipFile;
    }

    public File exportFilesToZip() throws Exception {
        String timestamp = LocalDateTime.now().format(DATE_FORMATTER);
        String zipFileName = exportConfig.getTempDirectory() + "/DMS_Files_" + timestamp + ".zip";

        log.info("Starting files export to: {}", zipFileName);

        int filesExported = 0;
        try (FileOutputStream fos = new FileOutputStream(zipFileName);
             ZipOutputStream zos = new ZipOutputStream(fos)) {

            // Add path mapping file
            addPathMappingToZip(zos);

            // Copy files from all storage locations with preserved structure
            filesExported += copyFilesToZip(zos, exportConfig.getDocumentStoragePath(), "documents/");
            filesExported += copyFilesToZip(zos, exportConfig.getWaitingRoomStoragePath(), "waiting_room/");
            filesExported += copyFilesToZip(zos, exportConfig.getProfileStoragePath(), "profiles/");
            filesExported += copyFilesToZip(zos, exportConfig.getDocumentArchivePath(), "archive/");
        }

        log.info("Files export completed: {} files exported to {}", filesExported, zipFileName);
        return new File(zipFileName);
    }

    public File exportCompleteSystem() throws Exception {
        String timestamp = LocalDateTime.now().format(DATE_FORMATTER);
        String exportDir = exportConfig.getTempDirectory() + "/complete_" + timestamp;
        Files.createDirectories(Paths.get(exportDir));

        log.info("Starting complete system export to: {}", exportDir);

        // Export database
        File databaseZip = exportDatabaseToCSV();
        Files.copy(databaseZip.toPath(),
                Paths.get(exportDir, "database_export.zip"));

        // Export files
        File filesZip = exportFilesToZip();
        Files.copy(filesZip.toPath(),
                Paths.get(exportDir, "files_export.zip"));

        // Create comprehensive metadata
        createCompleteMetadataFile(exportDir);

        // Create final ZIP
        String finalZip = exportConfig.getTempDirectory() + "/DMS_Complete_" + timestamp + ".zip";
        File finalZipFile = createZipFile(exportDir, finalZip);

        log.info("Complete system export completed: {}", finalZipFile.getName());

        return finalZipFile;
    }

    private List<String> getAllTableNames() throws Exception {
        List<String> tableNames = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            ResultSet tables = metaData.getTables(null, null, "%", new String[]{"TABLE"});
            while (tables.next()) {
                String tableName = tables.getString("TABLE_NAME");
                // Skip system tables
                if (!tableName.toLowerCase().contains("schema") &&
                        !tableName.toLowerCase().contains("flyway")) {
                    tableNames.add(tableName);
                }
            }
        }
        return tableNames;
    }

    private boolean exportTableToCSV(String tableName, String exportDir) {
        String csvFile = exportDir + "/" + tableName + ".csv";

        try {
            List<String> columns = getTableColumns(tableName);
            if (columns.isEmpty()) {
                log.warn("No columns found for table: {}", tableName);
                return false;
            }

            List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM " + tableName);

            try (FileWriter writer = new FileWriter(csvFile);
                 CSVWriter csvWriter = new CSVWriter(writer)) {

                // Write header
                csvWriter.writeNext(columns.toArray(new String[0]));

                // Write data
                for (Map<String, Object> row : rows) {
                    String[] values = new String[columns.size()];
                    for (int i = 0; i < columns.size(); i++) {
                        Object value = row.get(columns.get(i));
                        values[i] = value != null ? value.toString() : "";
                    }
                    csvWriter.writeNext(values);
                }
            }

            log.info("Exported table {} with {} rows", tableName, rows.size());
            return true;

        } catch (Exception e) {
            log.error("Error exporting table {}: {}", tableName, e.getMessage());
            return false;
        }
    }

    private List<String> getTableColumns(String tableName) {
        List<String> columns = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            ResultSet resultSet = metaData.getColumns(null, null, tableName, null);
            while (resultSet.next()) {
                columns.add(resultSet.getString("COLUMN_NAME"));
            }
        } catch (Exception e) {
            log.error("Error getting columns for table {}: {}", tableName, e.getMessage());
        }
        return columns;
    }

    private int copyFilesToZip(ZipOutputStream zos, String sourcePath, String zipPrefix) throws IOException {
        if (sourcePath == null || !Files.exists(Paths.get(sourcePath))) {
            log.warn("Source path does not exist: {}", sourcePath);
            return 0;
        }

        final int[] fileCount = {0};
        Path sourceDir = Paths.get(sourcePath);

        Files.walk(sourceDir)
                .filter(path -> !Files.isDirectory(path))
                .forEach(file -> {
                    try {
                        String zipPath = zipPrefix + sourceDir.relativize(file).toString().replace("\\", "/");
                        zos.putNextEntry(new ZipEntry(zipPath));

                        Files.copy(file, zos);
                        zos.closeEntry();

                        fileCount[0]++;
                        if (fileCount[0] % 100 == 0) {
                            log.debug("Added {} files to ZIP...", fileCount[0]);
                        }
                    } catch (IOException e) {
                        log.error("Error adding file {} to ZIP: {}", file, e.getMessage());
                    }
                });

        log.info("Copied {} files from {} to ZIP", fileCount[0], sourcePath);
        return fileCount[0];
    }

    private void addPathMappingToZip(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("PATH_MAPPING.txt"));

        String mapping = "DMS Storage Path Mapping - IMPORTANT FOR RESTORATION\n" +
                "================================================================\n" +
                "document.storage.path=" + exportConfig.getDocumentStoragePath() + "\n" +
                "waitingroom.storage.path=" + exportConfig.getWaitingRoomStoragePath() + "\n" +
                "ProfileStoragePath=" + exportConfig.getProfileStoragePath() + "\n" +
                "document.archive.path=" + exportConfig.getDocumentArchivePath() + "\n" +
                "\nINSTRUCTIONS:\n" +
                "1. Update these paths in your application.properties before import\n" +
                "2. Ensure all directories exist\n" +
                "3. The import will restore files to these exact paths\n" +
                "\nExport Time: " + LocalDateTime.now() + "\n";

        zos.write(mapping.getBytes());
        zos.closeEntry();
    }

    private void createMetadataFile(String exportDir, List<String> tableNames, int tablesExported) throws IOException {
        String metadataFile = exportDir + "/export_metadata.txt";
        try (PrintWriter writer = new PrintWriter(new FileWriter(metadataFile))) {
            writer.println("DMS Database Export Metadata");
            writer.println("============================");
            writer.println("Export Time: " + LocalDateTime.now());
            writer.println("Total Tables Found: " + tableNames.size());
            writer.println("Tables Successfully Exported: " + tablesExported);
            writer.println("Exported Tables: " + String.join(", ", tableNames));
            writer.println("Database URL: " + getDatabaseUrl());
        }
    }

    private void createCompleteMetadataFile(String exportDir) throws IOException {
        String metadataFile = exportDir + "/complete_metadata.txt";
        try (PrintWriter writer = new PrintWriter(new FileWriter(metadataFile))) {
            writer.println("DMS Complete System Export");
            writer.println("===========================");
            writer.println("Export Time: " + LocalDateTime.now());
            writer.println("Includes: Database (CSV) + Files (with structure)");
            writer.println("Storage Paths Preserved: Yes");
            writer.println("Auto-restore Compatible: Yes");
            writer.println("Database File: database_export.zip");
            writer.println("Files File: files_export.zip");
            writer.println("Total Size: " + getTotalExportSize(exportDir) + " bytes");
        }
    }

    private long getTotalExportSize(String exportDir) throws IOException {
        return Files.walk(Paths.get(exportDir))
                .filter(path -> !Files.isDirectory(path))
                .mapToLong(path -> {
                    try {
                        return Files.size(path);
                    } catch (IOException e) {
                        return 0L;
                    }
                })
                .sum();
    }

    private String getDatabaseUrl() {
        try {
            return jdbcTemplate.getDataSource().getConnection().getMetaData().getURL();
        } catch (Exception e) {
            return "Unknown";
        }
    }

    private File createZipFile(String sourceDir, String zipFileName) throws IOException {
        Path sourcePath = Paths.get(sourceDir);
        try (FileOutputStream fos = new FileOutputStream(zipFileName);
             ZipOutputStream zos = new ZipOutputStream(fos)) {

            Files.walk(sourcePath)
                    .filter(path -> !Files.isDirectory(path))
                    .forEach(file -> {
                        try {
                            String zipEntryName = sourcePath.relativize(file).toString().replace("\\", "/");
                            zos.putNextEntry(new ZipEntry(zipEntryName));
                            Files.copy(file, zos);
                            zos.closeEntry();
                        } catch (IOException e) {
                            log.error("Error adding file to ZIP: {}", e.getMessage());
                        }
                    });
        }

        // Cleanup temporary directory
        deleteDirectory(Paths.get(sourceDir));

        return new File(zipFileName);
    }

    private void deleteDirectory(Path path) {
        try {
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        } catch (IOException e) {
            log.warn("Error cleaning up directory {}: {}", path, e.getMessage());
        }
    }
}