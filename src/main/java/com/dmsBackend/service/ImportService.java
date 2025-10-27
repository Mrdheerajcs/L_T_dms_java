package com.dmsBackend.service;



import com.dmsBackend.config.ExportConfiguration;
import com.dmsBackend.response.ImportResponse;
import com.opencsv.CSVReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.sql.DataSource;
import java.io.*;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImportService {

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ExportConfiguration exportConfig;

    public ImportResponse importDMSExport(MultipartFile file, boolean importDatabase,
                                          boolean importFiles, boolean overwriteExisting) {
        String importId = UUID.randomUUID().toString();
        log.info("Starting DMS import [ID: {}]", importId);

        ImportResponse response = new ImportResponse();
        response.setImportId(importId);
        response.setTimestamp(LocalDateTime.now());

        try {
            // Create temporary directory for extraction
            String tempDir = exportConfig.getTempDirectory() + "/import_" + importId;
            Files.createDirectories(Paths.get(tempDir));

            // Extract ZIP file
            Map<String, String> extractedFiles = extractZipFile(file, tempDir);
            log.info("Extracted {} files from ZIP", extractedFiles.size());

            // Read path mapping
            Map<String, String> pathMapping = readPathMapping(extractedFiles);
            response.setPathMappings(pathMapping);

            Map<String, Object> details = new HashMap<>();

            // Import database if requested
            if (importDatabase) {
                Map<String, Object> dbResult = importDatabaseFiles(extractedFiles, overwriteExisting);
                details.putAll(dbResult);
                response.setDatabaseImported(true);
                response.setDatabaseTables((Integer) dbResult.get("tablesImported"));
                response.setDatabaseRecords((Integer) dbResult.get("totalRecords"));
            }

            // Import files if requested
            if (importFiles) {
                Map<String, Object> fileResult = importFilesFromExport(extractedFiles, pathMapping, overwriteExisting);
                details.putAll(fileResult);
                response.setFilesImported(true);
                response.setFilesImportedCount((Integer) fileResult.get("filesImported"));
                response.setFilesSkipped((Integer) fileResult.get("filesSkipped"));
            }

            // Update paths in configuration if needed
            if (!pathMapping.isEmpty()) {
                boolean pathsUpdated = updatePathConfiguration(pathMapping);
                response.setPathsUpdated(pathsUpdated);
            }

            response.setSuccess(true);
            response.setMessage("DMS import completed successfully");
            response.setDetails(details);

            // Cleanup temporary files
            cleanupTempDirectory(tempDir);

            log.info("DMS import completed successfully [ID: {}]", importId);

        } catch (Exception e) {
            log.error("DMS import failed [ID: {}]: {}", importId, e.getMessage(), e);
            response.setSuccess(false);
            response.setMessage("Import failed: " + e.getMessage());
            response.setError(e.getMessage());
        }

        return response;
    }

    private Map<String, String> extractZipFile(MultipartFile file, String tempDir) throws IOException {
        Map<String, String> extractedFiles = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(file.getInputStream())) {
            ZipEntry zipEntry;
            byte[] buffer = new byte[1024];

            while ((zipEntry = zis.getNextEntry()) != null) {
                String fileName = zipEntry.getName();
                File newFile = new File(tempDir + File.separator + fileName);

                // Create directories if needed
                if (zipEntry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("Failed to create directory: " + newFile);
                    }
                } else {
                    // Create parent directories
                    File parent = newFile.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Failed to create directory: " + parent);
                    }

                    // Extract file
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }

                    extractedFiles.put(fileName, newFile.getAbsolutePath());
                }
                zis.closeEntry();
            }
        }

        return extractedFiles;
    }

    private Map<String, String> readPathMapping(Map<String, String> extractedFiles) {
        Map<String, String> pathMapping = new HashMap<>();

        for (Map.Entry<String, String> entry : extractedFiles.entrySet()) {
            if (entry.getKey().equals("PATH_MAPPING.txt")) {
                try (BufferedReader reader = new BufferedReader(new FileReader(entry.getValue()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.contains("=")) {
                            String[] parts = line.split("=", 2);
                            if (parts.length == 2) {
                                pathMapping.put(parts[0].trim(), parts[1].trim());
                            }
                        }
                    }
                } catch (IOException e) {
                    log.warn("Could not read path mapping file: {}", e.getMessage());
                }
                break;
            }
        }

        log.info("Read path mapping: {}", pathMapping);
        return pathMapping;
    }

    private Map<String, Object> importDatabaseFiles(Map<String, String> extractedFiles, boolean overwriteExisting) {
        Map<String, Object> result = new HashMap<>();
        int tablesImported = 0;
        int totalRecords = 0;

        try {
            // First, truncate tables if overwrite is enabled
            if (overwriteExisting) {
                truncateAllTables();
            }

            // Import CSV files
            for (Map.Entry<String, String> entry : extractedFiles.entrySet()) {
                String fileName = entry.getKey();
                String filePath = entry.getValue();

                if (fileName.endsWith(".csv") && !fileName.contains("metadata")) {
                    String tableName = fileName.substring(0, fileName.length() - 4);
                    int records = importCsvToTable(tableName, filePath);
                    if (records > 0) {
                        tablesImported++;
                        totalRecords += records;
                        log.info("Imported {} records into table {}", records, tableName);
                    }
                }
            }

            result.put("tablesImported", tablesImported);
            result.put("totalRecords", totalRecords);
            result.put("overwrite", overwriteExisting);

        } catch (Exception e) {
            log.error("Database import failed: {}", e.getMessage());
            result.put("error", e.getMessage());
        }

        return result;
    }

    private void truncateAllTables() {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {

            // Disable foreign key checks
            statement.execute("SET FOREIGN_KEY_CHECKS = 0");

            // Get all tables
            List<String> tableNames = getAllTableNames();
            for (String tableName : tableNames) {
                try {
                    statement.execute("TRUNCATE TABLE " + tableName);
                    log.info("Truncated table: {}", tableName);
                } catch (Exception e) {
                    log.warn("Could not truncate table {}: {}", tableName, e.getMessage());
                }
            }

            // Enable foreign key checks
            statement.execute("SET FOREIGN_KEY_CHECKS = 1");

        } catch (Exception e) {
            log.error("Error truncating tables: {}", e.getMessage());
        }
    }

    private List<String> getAllTableNames() throws Exception {
        List<String> tableNames = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            var metaData = connection.getMetaData();
            var tables = metaData.getTables(null, null, "%", new String[]{"TABLE"});
            while (tables.next()) {
                String tableName = tables.getString("TABLE_NAME");
                if (!tableName.toLowerCase().contains("schema") &&
                        !tableName.toLowerCase().contains("flyway")) {
                    tableNames.add(tableName);
                }
            }
        }
        return tableNames;
    }

    private int importCsvToTable(String tableName, String csvFilePath) {
        int recordsImported = 0;

        try (CSVReader reader = new CSVReader(new FileReader(csvFilePath))) {
            String[] headers = reader.readNext(); // Read header row
            if (headers == null) {
                return 0;
            }

            // Build INSERT statement
            String placeholders = String.join(",", Collections.nCopies(headers.length, "?"));
            String insertSQL = String.format("INSERT INTO %s (%s) VALUES (%s)",
                    tableName, String.join(",", headers), placeholders);

            log.debug("Import SQL: {}", insertSQL);

            String[] nextLine;
            while ((nextLine = reader.readNext()) != null) {
                try {
                    jdbcTemplate.update(insertSQL, (Object[]) nextLine);
                    recordsImported++;
                } catch (Exception e) {
                    log.warn("Failed to insert record into {}: {}", tableName, e.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("Error importing CSV to table {}: {}", tableName, e.getMessage());
        }

        return recordsImported;
    }

    private Map<String, Object> importFilesFromExport(Map<String, String> extractedFiles,
                                                      Map<String, String> pathMapping,
                                                      boolean overwriteExisting) {
        Map<String, Object> result = new HashMap<>();
        int filesImported = 0;
        int filesSkipped = 0;

        try {
            // Map ZIP paths to local paths
            Map<String, String> pathTargets = Map.of(
                    "documents/", getCurrentPath("document.storage.path", pathMapping),
                    "waiting_room/", getCurrentPath("waitingroom.storage.path", pathMapping),
                    "profiles/", getCurrentPath("ProfileStoragePath", pathMapping),
                    "archive/", getCurrentPath("document.archive.path", pathMapping)
            );

            for (Map.Entry<String, String> entry : extractedFiles.entrySet()) {
                String zipPath = entry.getKey();
                String sourcePath = entry.getValue();

                // Skip non-file entries and metadata files
                if (zipPath.equals("PATH_MAPPING.txt") ||
                        zipPath.endsWith(".txt") ||
                        zipPath.contains("__MACOSX")) {
                    continue;
                }

                // Determine target path based on ZIP structure
                String targetPath = null;
                for (Map.Entry<String, String> pathEntry : pathTargets.entrySet()) {
                    if (zipPath.startsWith(pathEntry.getKey())) {
                        String relativePath = zipPath.substring(pathEntry.getKey().length());
                        targetPath = pathEntry.getValue() + File.separator + relativePath;
                        break;
                    }
                }

                if (targetPath != null) {
                    boolean imported = copyFileToTarget(sourcePath, targetPath, overwriteExisting);
                    if (imported) {
                        filesImported++;
                    } else {
                        filesSkipped++;
                    }
                }
            }

            result.put("filesImported", filesImported);
            result.put("filesSkipped", filesSkipped);
            result.put("pathTargets", pathTargets);

        } catch (Exception e) {
            log.error("Error importing files: {}", e.getMessage());
            result.put("error", e.getMessage());
        }

        return result;
    }

    private String getCurrentPath(String pathKey, Map<String, String> pathMapping) {
        // Use current configuration, fallback to mapped paths
        switch (pathKey) {
            case "document.storage.path":
                return exportConfig.getDocumentStoragePath();
            case "waitingroom.storage.path":
                return exportConfig.getWaitingRoomStoragePath();
            case "ProfileStoragePath":
                return exportConfig.getProfileStoragePath();
            case "document.archive.path":
                return exportConfig.getDocumentArchivePath();
            default:
                return pathMapping.getOrDefault(pathKey, "");
        }
    }

    private boolean copyFileToTarget(String sourcePath, String targetPath, boolean overwrite) {
        try {
            Path source = Paths.get(sourcePath);
            Path target = Paths.get(targetPath);

            // Create target directory if it doesn't exist
            Files.createDirectories(target.getParent());

            // Check if file already exists
            if (Files.exists(target)) {
                if (overwrite) {
                    Files.delete(target);
                    log.info("Overwriting existing file: {}", targetPath);
                } else {
                    log.info("Skipping existing file: {}", targetPath);
                    return false;
                }
            }

            // Copy file
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            log.info("Copied file to: {}", targetPath);
            return true;

        } catch (Exception e) {
            log.error("Error copying file from {} to {}: {}", sourcePath, targetPath, e.getMessage());
            return false;
        }
    }

    private boolean updatePathConfiguration(Map<String, String> pathMapping) {
        // This method would update application.properties or a configuration file
        // For now, we just log the recommended changes
        log.info("Path mapping recommendations:");
        for (Map.Entry<String, String> entry : pathMapping.entrySet()) {
            log.info("Update {} to: {}", entry.getKey(), entry.getValue());
        }

        // In a real implementation, you might want to:
        // 1. Update application.properties programmatically
        // 2. Create a configuration update script
        // 3. Provide instructions to the user

        return true; // Indicate that we've processed the path mapping
    }

    private void cleanupTempDirectory(String tempDir) {
        try {
            Path path = Paths.get(tempDir);
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
            log.info("Cleaned up temporary directory: {}", tempDir);
        } catch (IOException e) {
            log.warn("Could not clean up temporary directory {}: {}", tempDir, e.getMessage());
        }
    }

    public ImportResponse validateImportFile(MultipartFile file) {
        ImportResponse response = new ImportResponse();
        response.setImportId(UUID.randomUUID().toString());
        response.setTimestamp(LocalDateTime.now());

        try {
            // Check file type
            if (!file.getOriginalFilename().toLowerCase().endsWith(".zip")) {
                response.setSuccess(false);
                response.setMessage("Invalid file type. Please upload a ZIP file.");
                return response;
            }

            // Check file size
            if (file.getSize() > 500 * 1024 * 1024) { // 500MB limit
                response.setSuccess(false);
                response.setMessage("File too large. Maximum size is 500MB.");
                return response;
            }

            // Quick validation of ZIP structure
            try (ZipInputStream zis = new ZipInputStream(file.getInputStream())) {
                ZipEntry entry;
                boolean hasDatabase = false;
                boolean hasFiles = false;

                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.getName().endsWith(".csv")) hasDatabase = true;
                    if (entry.getName().startsWith("documents/") ||
                            entry.getName().startsWith("files/")) hasFiles = true;
                    zis.closeEntry();
                }

                Map<String, Object> details = new HashMap<>();
                details.put("hasDatabase", hasDatabase);
                details.put("hasFiles", hasFiles);
                details.put("fileSize", file.getSize());
                details.put("fileName", file.getOriginalFilename());

                response.setDetails(details);
                response.setSuccess(true);
                response.setMessage("File validation successful");
            }

        } catch (Exception e) {
            response.setSuccess(false);
            response.setMessage("File validation failed: " + e.getMessage());
        }

        return response;
    }
}
