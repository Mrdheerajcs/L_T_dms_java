package com.dmsBackend.service.Impl;

import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

@Service
public class CrossPlatformScannerService {
    private static final Logger logger = Logger.getLogger(CrossPlatformScannerService.class.getName());

    @Value("${scanner.temp.directory:${java.io.tmpdir}}")
    private String tempDirectory;

    @Value("${scanner.sane.device:}")
    private String defaultSaneDevice;

    @Value("${scanner.resolution:300}")
    private int defaultResolution;

    @Value("${scanner.format:jpeg}")
    private String defaultFormat;

    /**
     * Method 1: Using SANE (Scanner Access Now Easy) - Linux native scanning
     */
    public byte[] scanDocumentWithSane(int totalPages, Map<String, Object> scanOptions) throws Exception {
        validateLinuxEnvironment();

        ByteArrayOutputStream pdfOutputStream = new ByteArrayOutputStream();
        List<String> tempImagePaths = new ArrayList<>();

        try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfOutputStream));
             Document document = new Document(pdfDocument)) {

            for (int page = 1; page <= totalPages; page++) {
                logger.info("Scanning page " + page + " using SANE");

                String tempImagePath = createUniqueTempFilePath("." + defaultFormat);
                tempImagePaths.add(tempImagePath);

                // Build SANE scanimage command
                List<String> command = buildSaneCommand(tempImagePath, scanOptions);

                // Execute scanning
                executeCommand(command, "Scanning page " + page);

                // Verify file was created
                File imageFile = new File(tempImagePath);
                if (!imageFile.exists() || imageFile.length() == 0) {
                    throw new Exception("Failed to scan page " + page + ": No image data captured");
                }

                // Add to PDF
                byte[] imageBytes = Files.readAllBytes(imageFile.toPath());
                Image scannedImage = new Image(ImageDataFactory.create(imageBytes));

                // Auto-fit image to page
                scannedImage.setAutoScale(true);
                document.add(scannedImage);

                logger.info("Successfully added page " + page + " to PDF");
            }
        } finally {
            // Cleanup temp files
            tempImagePaths.forEach(this::cleanupTempFile);
        }

        return pdfOutputStream.toByteArray();
    }

    /**
     * Method 2: Using network scanner via HTTP/REST API
     */
    public byte[] scanDocumentWithNetworkScanner(int totalPages, String scannerUrl, Map<String, Object> scanOptions) throws Exception {
        ByteArrayOutputStream pdfOutputStream = new ByteArrayOutputStream();

        try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfOutputStream));
             Document document = new Document(pdfDocument)) {

            for (int page = 1; page <= totalPages; page++) {
                logger.info("Scanning page " + page + " via network scanner");

                // This would integrate with your network scanner's API
                byte[] imageBytes = scanPageViaNetwork(scannerUrl, scanOptions);

                if (imageBytes == null || imageBytes.length == 0) {
                    throw new Exception("Failed to scan page " + page + ": No image data received");
                }

                Image scannedImage = new Image(ImageDataFactory.create(imageBytes));
                scannedImage.setAutoScale(true);
                document.add(scannedImage);

                logger.info("Successfully added page " + page + " to PDF");
            }
        }

        return pdfOutputStream.toByteArray();
    }

    /**
     * Method 3: Using external scanning service/daemon
     */
    public byte[] scanDocumentWithExternalService(int totalPages, Map<String, Object> scanOptions) throws Exception {
        ByteArrayOutputStream pdfOutputStream = new ByteArrayOutputStream();
        List<String> tempImagePaths = new ArrayList<>();

        try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfOutputStream));
             Document document = new Document(pdfDocument)) {

            for (int page = 1; page <= totalPages; page++) {
                logger.info("Scanning page " + page + " using external service");

                String tempImagePath = createUniqueTempFilePath(".jpg");
                tempImagePaths.add(tempImagePath);

                // Call external scanning script/service
                boolean success = callExternalScanningService(tempImagePath, scanOptions);

                if (!success) {
                    throw new Exception("External scanning service failed for page " + page);
                }

                // Add to PDF
                byte[] imageBytes = Files.readAllBytes(Paths.get(tempImagePath));
                Image scannedImage = new Image(ImageDataFactory.create(imageBytes));
                scannedImage.setAutoScale(true);
                document.add(scannedImage);

                logger.info("Successfully added page " + page + " to PDF");
            }
        } finally {
            tempImagePaths.forEach(this::cleanupTempFile);
        }

        return pdfOutputStream.toByteArray();
    }

    // Helper methods
    private void validateLinuxEnvironment() throws Exception {
        String os = System.getProperty("os.name").toLowerCase();
        if (!os.contains("linux")) {
            logger.warning("SANE scanning is optimized for Linux environments");
        }

        // Check if SANE is installed
        try {
            executeCommand(Arrays.asList("which", "scanimage"), "Checking SANE installation");
        } catch (Exception e) {
            throw new Exception("SANE (scanimage) is not installed. Please install: sudo apt-get install sane-utils");
        }
    }

    private List<String> buildSaneCommand(String outputPath, Map<String, Object> scanOptions) {
        List<String> command = new ArrayList<>();
        command.add("scanimage");

        // Device selection
        if (scanOptions.containsKey("device")) {
            command.add("--device-name=" + scanOptions.get("device"));
        } else if (!defaultSaneDevice.isEmpty()) {
            command.add("--device-name=" + defaultSaneDevice);
        }

        // Resolution
        int resolution = (int) scanOptions.getOrDefault("resolution", defaultResolution);
        command.add("--resolution=" + resolution);

        // Format
        String format = (String) scanOptions.getOrDefault("format", defaultFormat);
        command.add("--format=" + format);

        // Mode (color, grayscale, lineart)
        String mode = (String) scanOptions.getOrDefault("mode", "Color");
        command.add("--mode=" + mode);

        // Batch scanning options
        if ((boolean) scanOptions.getOrDefault("batch", false)) {
            command.add("--batch");
            command.add("--batch-start=1");
            command.add("--batch-count=1");
        }

        // Output file
        command.add("--output-file=" + outputPath);

        // Additional options
        if (scanOptions.containsKey("brightness")) {
            command.add("--brightness=" + scanOptions.get("brightness"));
        }
        if (scanOptions.containsKey("contrast")) {
            command.add("--contrast=" + scanOptions.get("contrast"));
        }

        return command;
    }

    private void executeCommand(List<String> command, String description) throws Exception {
        logger.info("Executing: " + String.join(" ", command));

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);

        Process process = processBuilder.start();

        // Capture output
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
                logger.info("Scanner output: " + line);
            }
        }

        // Wait for completion with timeout
        boolean finished = process.waitFor(60, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new Exception(description + " timed out after 60 seconds");
        }

        int exitCode = process.exitValue();
        if (exitCode != 0) {
            throw new Exception(description + " failed with exit code " + exitCode + ". Output: " + output);
        }
    }

    private byte[] scanPageViaNetwork(String scannerUrl, Map<String, Object> scanOptions) throws Exception {
        // Implementation for network scanner integration
        // This would depend on your specific network scanner's API

        // Example for HP network scanners:
        // POST to http://scanner-ip/Scan/Jobs
        // GET from http://scanner-ip/Scan/Jobs/{jobId}/Pages/1

        throw new UnsupportedOperationException("Network scanner integration not implemented yet");
    }

    private boolean callExternalScanningService(String outputPath, Map<String, Object> scanOptions) throws Exception {
        // Example: Call a Python script that handles scanning
        List<String> command = Arrays.asList(
                "python3",
                "/opt/scanner-service/scan.py",
                "--output", outputPath,
                "--resolution", String.valueOf(scanOptions.getOrDefault("resolution", defaultResolution)),
                "--mode", (String) scanOptions.getOrDefault("mode", "Color")
        );

        try {
            executeCommand(command, "External scanning service");
            return new File(outputPath).exists();
        } catch (Exception e) {
            logger.severe("External scanning service failed: " + e.getMessage());
            return false;
        }
    }

    // Utility methods
    private String createUniqueTempFilePath(String extension) {
        String uniqueFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis() + extension;
        return Paths.get(tempDirectory, uniqueFileName).toString();
    }

    private void cleanupTempFile(String filePath) {
        if (filePath != null) {
            try {
                Files.deleteIfExists(Paths.get(filePath));
            } catch (IOException e) {
                logger.warning("Failed to cleanup temp file: " + filePath + " - " + e.getMessage());
            }
        }
    }

    // Method to detect available scanners
    public List<Map<String, String>> getAvailableScanners() throws Exception {
        List<Map<String, String>> scanners = new ArrayList<>();

        try {
            List<String> command = Arrays.asList("scanimage", "-L");
            Process process = new ProcessBuilder(command).start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("device ")) {
                        Map<String, String> scanner = new HashMap<>();
                        // Parse scanner info: device `genesys:libusb:001:004' is a Canon LiDE 110 flatbed scanner
                        String[] parts = line.split("'");
                        if (parts.length >= 2) {
                            scanner.put("device", parts[1]);
                            scanner.put("description", parts.length > 2 ? parts[2].trim() : "Unknown scanner");
                        }
                        scanners.add(scanner);
                    }
                }
            }

            process.waitFor(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.warning("Failed to detect scanners: " + e.getMessage());
        }

        return scanners;
    }
}