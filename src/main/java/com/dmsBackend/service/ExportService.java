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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ExportConfiguration exportConfig;

    // Track ongoing exports to prevent duplicates
    private final Map<String, ExportStatus> ongoingExports = new ConcurrentHashMap<>();

    // Store export history in memory (in production, use database)
    private final List<ExportHistory> exportHistory = Collections.synchronizedList(new ArrayList<>());

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter DATE_RANGE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    // Database types
    private static final String DB_MYSQL = "MySQL";
    private static final String DB_POSTGRESQL = "PostgreSQL";

    public File exportDatabaseToCSV(LocalDate fromDate, LocalDate toDate, String exportId) throws Exception {
        validateExportNotInProgress(exportId, "database");
        validateDuplicateExport(fromDate, toDate, "database", exportId);

        try {
            ongoingExports.put(exportId, new ExportStatus("database", fromDate, toDate));

            String dateRangeSuffix = getDateRangeSuffix(fromDate, toDate);
            String exportDir = exportConfig.getTempDirectory() + "/database_" + dateRangeSuffix;
            Files.createDirectories(Paths.get(exportDir));

            // Get current database name and type
            DatabaseInfo dbInfo = getCurrentDatabaseInfo();
            List<String> tableNames = getTablesFromCurrentSchema(dbInfo);

            log.info("[{}] Starting database export - DB: {} ({}), Tables: {}, Date Range: {} to {}",
                    exportId, dbInfo.getDatabaseName(), dbInfo.getDatabaseType(),
                    tableNames.size(), fromDate, toDate);

            int tablesExported = 0;
            int totalRowsExported = 0;

            for (String tableName : tableNames) {
                ExportResult result = exportTableToCSV(tableName, exportDir, fromDate, toDate, exportId, dbInfo);
                if (result.isSuccess()) {
                    tablesExported++;
                    totalRowsExported += result.getRowCount();
                }
            }

            // Create metadata file
            createMetadataFile(exportDir, tableNames, tablesExported, totalRowsExported, fromDate, toDate, dbInfo);

            // Create ZIP file with proper naming
            String zipFileName = exportConfig.getTempDirectory() + "/DMS_Database_Export_" + dateRangeSuffix + ".zip";
            File zipFile = createZipFile(exportDir, zipFileName);

            // Add to export history
            addToExportHistory("database", fromDate, toDate, exportId, zipFile.getName(), zipFile.length());

            log.info("[{}] Database export completed - DB: {}, Tables: {}/{}, Rows: {}, File: {}",
                    exportId, dbInfo.getDatabaseName(), tablesExported, tableNames.size(),
                    totalRowsExported, zipFile.getName());

            return zipFile;

        } finally {
            ongoingExports.remove(exportId);
        }
    }

    public File exportFilesToZip(LocalDate fromDate, LocalDate toDate, String exportId) throws Exception {
        validateExportNotInProgress(exportId, "files");
        validateDuplicateExport(fromDate, toDate, "files", exportId);

        try {
            ongoingExports.put(exportId, new ExportStatus("files", fromDate, toDate));

            String dateRangeSuffix = getDateRangeSuffix(fromDate, toDate);
            String zipFileName = exportConfig.getTempDirectory() + "/DMS_Files_Export_" + dateRangeSuffix + ".zip";

            log.info("[{}] Starting files export - Date Range: {} to {}, Target: {}",
                    exportId, fromDate, toDate, zipFileName);

            int filesExported = 0;
            try (FileOutputStream fos = new FileOutputStream(zipFileName);
                 ZipOutputStream zos = new ZipOutputStream(fos)) {

                // Add path mapping file
                addPathMappingToZip(zos, fromDate, toDate);

                // Copy files from all storage locations with date filtering
                filesExported += copyFilesToZipWithDateFilter(zos, exportConfig.getDocumentStoragePath(), "documents/", fromDate, toDate, exportId);
                filesExported += copyFilesToZipWithDateFilter(zos, exportConfig.getWaitingRoomStoragePath(), "waiting_room/", fromDate, toDate, exportId);
                filesExported += copyFilesToZipWithDateFilter(zos, exportConfig.getProfileStoragePath(), "profiles/", fromDate, toDate, exportId);
                filesExported += copyFilesToZipWithDateFilter(zos, exportConfig.getDocumentArchivePath(), "archive/", fromDate, toDate, exportId);
            }

            File zipFile = new File(zipFileName);

            // Add to export history
            addToExportHistory("files", fromDate, toDate, exportId, zipFile.getName(), zipFile.length());

            log.info("[{}] Files export completed - Files: {}, File: {}",
                    exportId, filesExported, zipFileName);
            return zipFile;

        } finally {
            ongoingExports.remove(exportId);
        }
    }

    public File exportCompleteSystem(LocalDate fromDate, LocalDate toDate, String exportId) throws Exception {
        validateExportNotInProgress(exportId, "complete");
        validateDuplicateExport(fromDate, toDate, "complete", exportId);

        try {
            ongoingExports.put(exportId, new ExportStatus("complete", fromDate, toDate));

            String dateRangeSuffix = getDateRangeSuffix(fromDate, toDate);
            String exportDir = exportConfig.getTempDirectory() + "/complete_" + dateRangeSuffix;
            Files.createDirectories(Paths.get(exportDir));

            DatabaseInfo dbInfo = getCurrentDatabaseInfo();
            log.info("[{}] Starting complete system export - DB: {}, Date Range: {} to {}",
                    exportId, dbInfo.getDatabaseName(), fromDate, toDate);

            // Export database
            File databaseZip = exportDatabaseToCSV(fromDate, toDate, exportId + "_db");
            Files.copy(databaseZip.toPath(),
                    Paths.get(exportDir, "database_export.zip"));

            // Export files
            File filesZip = exportFilesToZip(fromDate, toDate, exportId + "_files");
            Files.copy(filesZip.toPath(),
                    Paths.get(exportDir, "files_export.zip"));

            // Create comprehensive metadata
            createCompleteMetadataFile(exportDir, fromDate, toDate, dbInfo);

            // Create final ZIP with proper naming
            String finalZip = exportConfig.getTempDirectory() + "/DMS_Complete_Export_" + dateRangeSuffix + ".zip";
            File finalZipFile = createZipFile(exportDir, finalZip);

            // Add to export history
            addToExportHistory("complete", fromDate, toDate, exportId, finalZipFile.getName(), finalZipFile.length());

            log.info("[{}] Complete system export completed - DB: {}, File: {}",
                    exportId, dbInfo.getDatabaseName(), finalZipFile.getName());

            return finalZipFile;

        } finally {
            ongoingExports.remove(exportId);
        }
    }

    // NEW METHOD: Validate duplicate export - TYPE SPECIFIC
    private void validateDuplicateExport(LocalDate fromDate, LocalDate toDate, String type, String exportId) {
        if (fromDate == null || toDate == null) {
            return; // Quick backup, no date range validation
        }

        List<ExportHistory> existingExports = getExportHistoryByType(type);

        for (ExportHistory history : existingExports) {
            if (isDateRangeCompletelyWithin(fromDate, toDate, history.getFromDate(), history.getToDate())) {
                throw new IllegalStateException(
                        String.format("Export blocked: Duplicate %s backup detected! Date range %s to %s is completely within existing %s backup %s to %s. " +
                                        "Please select a different date range.",
                                type, fromDate, toDate, type, history.getFromDate(), history.getToDate()));
            }
        }
    }

    // NEW METHOD: Get export history by specific type
    private List<ExportHistory> getExportHistoryByType(String type) {
        return exportHistory.stream()
                .filter(history -> history.getType().equals(type))
                .toList();
    }

    // NEW METHOD: Check if new range is completely within existing range
    private boolean isDateRangeCompletelyWithin(LocalDate newFrom, LocalDate newTo,
                                                LocalDate existingFrom, LocalDate existingTo) {
        // Check if new range is completely within existing range
        boolean completelyWithin = (newFrom.isAfter(existingFrom) || newFrom.isEqual(existingFrom)) &&
                (newTo.isBefore(existingTo) || newTo.isEqual(existingTo));

        // Check if exactly the same range
        boolean exactlySame = newFrom.isEqual(existingFrom) && newTo.isEqual(existingTo);

        return completelyWithin || exactlySame;
    }

    // NEW METHOD: Add to export history
    private void addToExportHistory(String type, LocalDate fromDate, LocalDate toDate,
                                    String exportId, String fileName, long fileSize) {
        ExportHistory history = new ExportHistory(
                exportId,
                type,
                fromDate,
                toDate,
                fileName,
                fileSize,
                LocalDateTime.now()
        );
        exportHistory.add(history);

        // Keep only last 50 exports to prevent memory issues
        if (exportHistory.size() > 50) {
            exportHistory.remove(0);
        }

        log.info("[{}] Added to {} export history: from {} to {}",
                exportId, type, fromDate, toDate);
    }

    // NEW METHOD: Get export history for frontend
    public List<ExportHistory> getExportHistoryForFrontend() {
        return exportHistory.stream()
                .sorted((h1, h2) -> h2.getExportTime().compareTo(h1.getExportTime()))
                .limit(10)
                .toList();
    }

    // NEW METHOD: Get export history by type for frontend
    public List<ExportHistory> getExportHistoryByTypeForFrontend(String type) {
        return exportHistory.stream()
                .filter(history -> history.getType().equals(type))
                .sorted((h1, h2) -> h2.getExportTime().compareTo(h1.getExportTime()))
                .limit(10)
                .toList();
    }

    // Rest of your existing methods remain the same...
    private DatabaseInfo getCurrentDatabaseInfo() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            String databaseName = connection.getCatalog(); // For MySQL
            String databaseProductName = metaData.getDatabaseProductName();
            String databaseProductVersion = metaData.getDatabaseProductVersion();

            // For PostgreSQL, catalog might be null, use current schema
            if (databaseName == null) {
                databaseName = connection.getSchema(); // For PostgreSQL
            }

            String databaseType = databaseProductName.contains("MySQL") ? DB_MYSQL :
                    databaseProductName.contains("PostgreSQL") ? DB_POSTGRESQL :
                            databaseProductName;

            log.debug("Database detected: {} ({}), Version: {}", databaseName, databaseType, databaseProductVersion);

            return new DatabaseInfo(databaseName, databaseType, databaseProductVersion);
        }
    }

    private List<String> getTablesFromCurrentSchema(DatabaseInfo dbInfo) throws Exception {
        List<String> tableNames = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            String catalog = null;
            String schemaPattern = null;

            // Different database systems use different patterns
            if (DB_MYSQL.equals(dbInfo.getDatabaseType())) {
                // MySQL: use catalog (database name)
                catalog = dbInfo.getDatabaseName();
                schemaPattern = null;
            } else if (DB_POSTGRESQL.equals(dbInfo.getDatabaseType())) {
                // PostgreSQL: use schema
                catalog = null;
                schemaPattern = "public"; // Default schema for PostgreSQL
            }

            ResultSet tables = metaData.getTables(catalog, schemaPattern, "%", new String[]{"TABLE"});

            while (tables.next()) {
                String tableName = tables.getString("TABLE_NAME");
                String tableSchema = tables.getString("TABLE_SCHEM");
                String tableCatalog = tables.getString("TABLE_CAT");

                // Skip system tables and temporary tables
                if (shouldIncludeTable(tableName, dbInfo)) {
                    tableNames.add(tableName);
                    log.debug("Including table: {} (Schema: {}, Catalog: {})", tableName, tableSchema, tableCatalog);
                }
            }

            log.info("Found {} tables in current database/schema: {}", tableNames.size(), tableNames);

        } catch (Exception e) {
            log.error("Error getting tables from current database: {}", e.getMessage());
            throw e;
        }

        return tableNames;
    }

    private boolean shouldIncludeTable(String tableName, DatabaseInfo dbInfo) {
        // Skip common system tables
        Set<String> systemTables = Set.of(
                "flyway_schema_history", "schema_version", "sys_config",
                "hibernate_sequence", "databasechangelog", "databasechangeloglock"
        );

        // Skip tables that match common system table patterns
        if (systemTables.contains(tableName.toLowerCase())) {
            return false;
        }

        // Skip tables that start with common system prefixes
        if (tableName.toLowerCase().startsWith("qrtz_") || // Quartz scheduler
                tableName.toLowerCase().startsWith("act_") ||   // Activiti
                tableName.toLowerCase().startsWith("sys_") ||   // System tables
                tableName.toLowerCase().startsWith("mysql_") || // MySQL system
                tableName.toLowerCase().startsWith("pg_")) {    // PostgreSQL system
            return false;
        }

        return true;
    }

    private void validateExportNotInProgress(String exportId, String type) {
        // Check if same type of export with same date range is already in progress
        for (Map.Entry<String, ExportStatus> entry : ongoingExports.entrySet()) {
            ExportStatus status = entry.getValue();
            if (status.getType().equals(type) &&
                    Objects.equals(status.getFromDate(), status.getFromDate()) &&
                    Objects.equals(status.getToDate(), status.getToDate())) {
                throw new IllegalStateException(
                        String.format("%s export with date range %s to %s is already in progress. Please wait for it to complete.",
                                type, status.getFromDate(), status.getToDate()));
            }
        }
    }

    private String getDateRangeSuffix(LocalDate fromDate, LocalDate toDate) {
        String timestamp = LocalDateTime.now().format(DATE_FORMATTER);
        if (fromDate != null && toDate != null) {
            return fromDate.format(DATE_RANGE_FORMATTER) + "_to_" +
                    toDate.format(DATE_RANGE_FORMATTER) + "_" + timestamp;
        } else if (fromDate != null) {
            return "from_" + fromDate.format(DATE_RANGE_FORMATTER) + "_" + timestamp;
        } else if (toDate != null) {
            return "to_" + toDate.format(DATE_RANGE_FORMATTER) + "_" + timestamp;
        }
        return "all_dates_" + timestamp;
    }

    private ExportResult exportTableToCSV(String tableName, String exportDir, LocalDate fromDate, LocalDate toDate, String exportId, DatabaseInfo dbInfo) {
        String csvFile = exportDir + "/" + tableName + ".csv";

        try {
            List<String> columns = getTableColumns(tableName, dbInfo);
            if (columns.isEmpty()) {
                log.warn("[{}] No columns found for table: {}, creating empty CSV", exportId, tableName);
                // Create empty CSV file
                try (FileWriter writer = new FileWriter(csvFile);
                     CSVWriter csvWriter = new CSVWriter(writer)) {
                    csvWriter.writeNext(new String[]{"no_columns_found"});
                }
                return new ExportResult(true, 0);
            }

            // Build query with date filtering if date columns exist
            String query = buildQueryWithDateFilter(tableName, columns, fromDate, toDate);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(query);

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

            log.debug("[{}] Exported table {} with {} rows (date range: {} to {})",
                    exportId, tableName, rows.size(), fromDate, toDate);
            return new ExportResult(true, rows.size());

        } catch (Exception e) {
            log.error("[{}] Error exporting table {}: {}", exportId, tableName, e.getMessage());
            // Create error CSV file
            try (FileWriter writer = new FileWriter(csvFile);
                 CSVWriter csvWriter = new CSVWriter(writer)) {
                csvWriter.writeNext(new String[]{"export_error", e.getMessage()});
            } catch (Exception ex) {
                log.error("[{}] Failed to create error CSV for table {}: {}", exportId, tableName, ex.getMessage());
            }
            return new ExportResult(false, 0);
        }
    }

    private String buildQueryWithDateFilter(String tableName, List<String> columns, LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null && toDate == null) {
            return "SELECT * FROM " + tableName;
        }

        // Look for common date column names
        List<String> dateColumns = Arrays.asList("created_date", "created_at", "updated_date",
                "update_date", "date_created", "timestamp", "upload_date", "modified_date",
                "creation_date", "date_modified", "created_on", "updated_on");

        String dateColumn = null;
        for (String col : columns) {
            if (dateColumns.contains(col.toLowerCase())) {
                dateColumn = col;
                break;
            }
        }

        // If no date column found, return all data
        if (dateColumn == null) {
            log.debug("No date column found for table {}, exporting all data", tableName);
            return "SELECT * FROM " + tableName;
        }

        // Build date filter query
        StringBuilder query = new StringBuilder("SELECT * FROM " + tableName + " WHERE 1=1");

        if (fromDate != null) {
            query.append(" AND ").append(dateColumn).append(" >= '").append(fromDate).append("'");
        }
        if (toDate != null) {
            query.append(" AND ").append(dateColumn).append(" <= '").append(toDate.plusDays(1)).append("'");
        }

        log.debug("Using query for table {}: {}", tableName, query);
        return query.toString();
    }

    private List<String> getTableColumns(String tableName, DatabaseInfo dbInfo) {
        List<String> columns = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            String catalog = null;
            String schemaPattern = null;

            if (DB_MYSQL.equals(dbInfo.getDatabaseType())) {
                catalog = dbInfo.getDatabaseName();
            } else if (DB_POSTGRESQL.equals(dbInfo.getDatabaseType())) {
                schemaPattern = "public";
            }

            ResultSet resultSet = metaData.getColumns(catalog, schemaPattern, tableName, null);
            while (resultSet.next()) {
                columns.add(resultSet.getString("COLUMN_NAME"));
            }
        } catch (Exception e) {
            log.error("Error getting columns for table {}: {}", tableName, e.getMessage());
        }
        return columns;
    }

    private int copyFilesToZipWithDateFilter(ZipOutputStream zos, String sourcePath, String zipPrefix,
                                             LocalDate fromDate, LocalDate toDate, String exportId) throws IOException {
        if (sourcePath == null || !Files.exists(Paths.get(sourcePath))) {
            log.warn("[{}] Source path does not exist: {}", exportId, sourcePath);
            return 0;
        }

        final int[] fileCount = {0};
        Path sourceDir = Paths.get(sourcePath);

        Files.walk(sourceDir)
                .filter(path -> !Files.isDirectory(path))
                .filter(file -> isFileInDateRange(file, fromDate, toDate))
                .forEach(file -> {
                    try {
                        String zipPath = zipPrefix + sourceDir.relativize(file).toString().replace("\\", "/");
                        zos.putNextEntry(new ZipEntry(zipPath));

                        Files.copy(file, zos);
                        zos.closeEntry();

                        fileCount[0]++;
                        if (fileCount[0] % 100 == 0) {
                            log.debug("[{}] Added {} files to ZIP from {}", exportId, fileCount[0], sourcePath);
                        }
                    } catch (IOException e) {
                        log.error("[{}] Error adding file {} to ZIP: {}", exportId, file, e.getMessage());
                    }
                });

        log.info("[{}] Copied {} files from {} to ZIP with date range {} to {}",
                exportId, fileCount[0], sourcePath, fromDate, toDate);
        return fileCount[0];
    }

    private boolean isFileInDateRange(Path file, LocalDate fromDate, LocalDate toDate) {
        try {
            LocalDateTime fileTime = Files.getLastModifiedTime(file).toInstant()
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            LocalDate fileDate = fileTime.toLocalDate();

            boolean afterFrom = fromDate == null || !fileDate.isBefore(fromDate);
            boolean beforeTo = toDate == null || !fileDate.isAfter(toDate);

            return afterFrom && beforeTo;
        } catch (IOException e) {
            log.warn("Could not get modified time for file {}, including in export", file);
            return true; // Include file if we can't determine date
        }
    }

    private void addPathMappingToZip(ZipOutputStream zos, LocalDate fromDate, LocalDate toDate) throws IOException {
        zos.putNextEntry(new ZipEntry("PATH_MAPPING.txt"));

        String mapping = "DMS Storage Path Mapping - IMPORTANT FOR RESTORATION\n" +
                "================================================================\n" +
                "Date Range: " + formatDateRange(fromDate, toDate) + "\n" +
                "Export Time: " + LocalDateTime.now() + "\n" +
                "document.storage.path=" + exportConfig.getDocumentStoragePath() + "\n" +
                "waitingroom.storage.path=" + exportConfig.getWaitingRoomStoragePath() + "\n" +
                "ProfileStoragePath=" + exportConfig.getProfileStoragePath() + "\n" +
                "document.archive.path=" + exportConfig.getDocumentArchivePath() + "\n" +
                "\nINSTRUCTIONS:\n" +
                "1. Update these paths in your application.properties before import\n" +
                "2. Ensure all directories exist\n" +
                "3. The import will restore files to these exact paths\n";

        zos.write(mapping.getBytes());
        zos.closeEntry();
    }

    private void createMetadataFile(String exportDir, List<String> tableNames, int tablesExported,
                                    int totalRowsExported, LocalDate fromDate, LocalDate toDate, DatabaseInfo dbInfo) throws IOException {
        String metadataFile = exportDir + "/export_metadata.txt";
        try (PrintWriter writer = new PrintWriter(new FileWriter(metadataFile))) {
            writer.println("DMS Database Export Metadata");
            writer.println("============================");
            writer.println("Database: " + dbInfo.getDatabaseName());
            writer.println("Database Type: " + dbInfo.getDatabaseType());
            writer.println("Database Version: " + dbInfo.getDatabaseVersion());
            writer.println("Export Time: " + LocalDateTime.now());
            writer.println("Date Range: " + formatDateRange(fromDate, toDate));
            writer.println("Total Tables Found: " + tableNames.size());
            writer.println("Tables Successfully Exported: " + tablesExported);
            writer.println("Total Rows Exported: " + totalRowsExported);
            writer.println("Exported Tables: " + String.join(", ", tableNames));
            writer.println("Database URL: " + getDatabaseUrl());
            writer.println("\nNOTES:");
            writer.println("- Export limited to current database/schema");
            writer.println("- System tables are automatically excluded");
            writer.println("- All user tables are exported even if they have no data in the date range");
            writer.println("- Date filtering uses common date columns (created_date, updated_date, etc.)");
        }
    }

    private void createCompleteMetadataFile(String exportDir, LocalDate fromDate, LocalDate toDate, DatabaseInfo dbInfo) throws IOException {
        String metadataFile = exportDir + "/complete_metadata.txt";
        try (PrintWriter writer = new PrintWriter(new FileWriter(metadataFile))) {
            writer.println("DMS Complete System Export");
            writer.println("===========================");
            writer.println("Database: " + dbInfo.getDatabaseName());
            writer.println("Database Type: " + dbInfo.getDatabaseType());
            writer.println("Export Time: " + LocalDateTime.now());
            writer.println("Date Range: " + formatDateRange(fromDate, toDate));
            writer.println("Includes: Database (CSV) + Files (with structure)");
            writer.println("Storage Paths Preserved: Yes");
            writer.println("Auto-restore Compatible: Yes");
            writer.println("Database File: database_export.zip");
            writer.println("Files File: files_export.zip");
            writer.println("\nEXPORT DETAILS:");
            writer.println("- Database: Filtered by date columns (created_date, updated_date, etc.)");
            writer.println("- Files: Filtered by last modified date");
            writer.println("- All user tables from current database exported");
            writer.println("- System tables automatically excluded");
        }
    }

    private String formatDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null) {
            return fromDate + " to " + toDate;
        } else if (fromDate != null) {
            return "From " + fromDate + " onwards";
        } else if (toDate != null) {
            return "Up to " + toDate;
        }
        return "All Dates";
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

    // Helper class for export results
    private static class ExportResult {
        private final boolean success;
        private final int rowCount;

        public ExportResult(boolean success, int rowCount) {
            this.success = success;
            this.rowCount = rowCount;
        }

        public boolean isSuccess() { return success; }
        public int getRowCount() { return rowCount; }
    }

    // Helper class to track export status
    private static class ExportStatus {
        private final String type;
        private final LocalDate fromDate;
        private final LocalDate toDate;
        private final LocalDateTime startTime;

        public ExportStatus(String type, LocalDate fromDate, LocalDate toDate) {
            this.type = type;
            this.fromDate = fromDate;
            this.toDate = toDate;
            this.startTime = LocalDateTime.now();
        }

        public String getType() { return type; }
        public LocalDate getFromDate() { return fromDate; }
        public LocalDate getToDate() { return toDate; }
        public LocalDateTime getStartTime() { return startTime; }
    }

    // Helper class for database information
    private static class DatabaseInfo {
        private final String databaseName;
        private final String databaseType;
        private final String databaseVersion;

        public DatabaseInfo(String databaseName, String databaseType, String databaseVersion) {
            this.databaseName = databaseName;
            this.databaseType = databaseType;
            this.databaseVersion = databaseVersion;
        }

        public String getDatabaseName() { return databaseName; }
        public String getDatabaseType() { return databaseType; }
        public String getDatabaseVersion() { return databaseVersion; }
    }

    // NEW CLASS: Export History for duplicate detection
    public static class ExportHistory {
        private final String exportId;
        private final String type;
        private final LocalDate fromDate;
        private final LocalDate toDate;
        private final String fileName;
        private final long fileSize;
        private final LocalDateTime exportTime;

        public ExportHistory(String exportId, String type, LocalDate fromDate, LocalDate toDate,
                             String fileName, long fileSize, LocalDateTime exportTime) {
            this.exportId = exportId;
            this.type = type;
            this.fromDate = fromDate;
            this.toDate = toDate;
            this.fileName = fileName;
            this.fileSize = fileSize;
            this.exportTime = exportTime;
        }

        // Getters
        public String getExportId() { return exportId; }
        public String getType() { return type; }
        public LocalDate getFromDate() { return fromDate; }
        public LocalDate getToDate() { return toDate; }
        public String getFileName() { return fileName; }
        public long getFileSize() { return fileSize; }
        public LocalDateTime getExportTime() { return exportTime; }
    }
}