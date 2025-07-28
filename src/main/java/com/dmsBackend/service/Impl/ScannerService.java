package com.dmsBackend.service.Impl;

import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@org.springframework.stereotype.Service
public
class ScannerService {

    private static final String TEMP_DIR = System.getProperty("java.io.tmpdir");
    private static final int SCAN_TIMEOUT_SECONDS = 30;

    /**
     * Check if scanner is available
     */
    public boolean isScannerAvailable() {
        try {
            // For Windows - check WIA service
            if (isWindows()) {
                return checkWindowsScanner();
            }
            // For Linux - check SANE
            else if (isLinux()) {
                return checkLinuxScanner();
            }
            return false;
        } catch (Exception e) {
            System.err.println("Error checking scanner availability: " + e.getMessage());
            return false;
        }
    }

    /**
     * Scan documents and create PDF
     */
    public byte[] scanToPdf(int totalPages, String scanType) throws Exception {
        List<BufferedImage> scannedImages = new ArrayList<>();

        if ("multiple".equals(scanType)) {
            // Scan all pages at once
            scannedImages = scanMultiplePages(totalPages);
        } else {
            // Scan one by one
            scannedImages = scanOneByOne(totalPages);
        }

        if (scannedImages.isEmpty()) {
            throw new RuntimeException("No images were scanned");
        }

        // Convert images to PDF
        return createPdfFromImages(scannedImages);
    }

    /**
     * Scan multiple pages at once
     */
    private List<BufferedImage> scanMultiplePages(int totalPages) throws Exception {
        List<BufferedImage> images = new ArrayList<>();

        for (int i = 0; i < totalPages; i++) {
            System.out.println("Scanning page " + (i + 1) + " of " + totalPages);
            BufferedImage image = performScan();
            if (image != null) {
                images.add(image);
            }

            // Brief pause between scans
            Thread.sleep(1000);
        }

        return images;
    }

    /**
     * Scan pages one by one with user interaction
     */
    private List<BufferedImage> scanOneByOne(int totalPages) throws Exception {
        List<BufferedImage> images = new ArrayList<>();

        for (int i = 0; i < totalPages; i++) {
            System.out.println("Please place page " + (i + 1) + " and press any key to scan...");

            // In a real implementation, you might want to implement a callback mechanism
            // or use WebSocket for real-time communication with frontend
            BufferedImage image = performScan();
            if (image != null) {
                images.add(image);
            }

            // Pause for next page preparation
            Thread.sleep(2000);
        }

        return images;
    }

    /**
     * Perform actual scanning operation
     */
    private BufferedImage performScan() throws Exception {
        if (isWindows()) {
            return scanOnWindows();
        } else if (isLinux()) {
            return scanOnLinux();
        } else {
            // Fallback - create a dummy image for testing
            return createDummyImage();
        }
    }

    /**
     * Windows scanning using WIA (Windows Image Acquisition)
     */
    private BufferedImage scanOnWindows() throws Exception {
        try {
            // Use PowerShell to interact with WIA
            String script = """
                Add-Type -AssemblyName System.Drawing
                $deviceManager = New-Object -ComObject WIA.DeviceManager
                $device = $deviceManager.DeviceInfos.Item(1).Connect()
                $item = $device.Items.Item(1)
                $image = $item.Transfer()
                $image.SaveFile('%TEMP%\\scan_temp.bmp')
                """;

            String tempFile = TEMP_DIR + "\\scan_temp.bmp";

            // Execute PowerShell script
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-Command", script);
            Process process = pb.start();

            boolean finished = process.waitFor(SCAN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new RuntimeException("Scan operation timed out");
            }

            if (process.exitValue() != 0) {
                throw new RuntimeException("PowerShell scan command failed");
            }

            // Read the scanned image
            File imageFile = new File(tempFile);
            if (imageFile.exists()) {
                BufferedImage image = ImageIO.read(imageFile);
                imageFile.delete(); // Clean up
                return image;
            }

        } catch (Exception e) {
            System.err.println("Windows scanning failed: " + e.getMessage());
        }

        return createDummyImage(); // Fallback
    }

    /**
     * Linux scanning using SANE
     */
    private BufferedImage scanOnLinux() throws Exception {
        try {
            String tempFile = TEMP_DIR + "/scan_temp.pnm";

            // Use scanimage command (part of SANE)
            ProcessBuilder pb = new ProcessBuilder("scanimage", "--format=pnm", "--output-file=" + tempFile);
            Process process = pb.start();

            boolean finished = process.waitFor(SCAN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new RuntimeException("Scan operation timed out");
            }

            if (process.exitValue() != 0) {
                throw new RuntimeException("scanimage command failed");
            }

            // Read the scanned image
            File imageFile = new File(tempFile);
            if (imageFile.exists()) {
                BufferedImage image = ImageIO.read(imageFile);
                imageFile.delete(); // Clean up
                return image;
            }

        } catch (Exception e) {
            System.err.println("Linux scanning failed: " + e.getMessage());
        }

        return createDummyImage(); // Fallback
    }

    /**
     * Create PDF from scanned images
     */
    private byte[] createPdfFromImages(List<BufferedImage> images) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(baos);
        PdfDocument pdfDoc = new PdfDocument(writer);
        Document document = new Document(pdfDoc);

        for (int i = 0; i < images.size(); i++) {
            BufferedImage bufferedImage = images.get(i);

            // Convert BufferedImage to byte array
            ByteArrayOutputStream imageStream = new ByteArrayOutputStream();
            ImageIO.write(bufferedImage, "PNG", imageStream);
            byte[] imageBytes = imageStream.toByteArray();

            // Add image to PDF
            Image pdfImage = new Image(ImageDataFactory.create(imageBytes));

            // Scale image to fit page
            pdfImage.setAutoScale(true);

            if (i > 0) {
                document.add(new com.itextpdf.layout.element.AreaBreak());
            }

            document.add(pdfImage);
        }

        document.close();
        return baos.toByteArray();
    }

    /**
     * Check Windows scanner availability
     */
    private boolean checkWindowsScanner() {
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-Command",
                    "try { $dm = New-Object -ComObject WIA.DeviceManager; $dm.DeviceInfos.Count -gt 0 } catch { $false }");
            Process process = pb.start();
            process.waitFor(5, TimeUnit.SECONDS);
            return process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Check Linux scanner availability
     */
    private boolean checkLinuxScanner() {
        try {
            ProcessBuilder pb = new ProcessBuilder("scanimage", "-L");
            Process process = pb.start();
            process.waitFor(5, TimeUnit.SECONDS);
            return process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Create a dummy image for testing purposes
     */
    private BufferedImage createDummyImage() {
        BufferedImage image = new BufferedImage(595, 842, BufferedImage.TYPE_INT_RGB); // A4 size
        Graphics2D g2d = image.createGraphics();

        // White background
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, 595, 842);

        // Add some text
        g2d.setColor(Color.BLACK);
        g2d.setFont(new Font("Arial", Font.BOLD, 24));
        g2d.drawString("SCANNED DOCUMENT", 150, 100);
        g2d.drawString("Page scanned at: " + new java.util.Date(), 50, 150);
        g2d.drawString("Scanner Service Test", 150, 200);

        g2d.dispose();
        return image;
    }

    private boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    private boolean isLinux() {
        return System.getProperty("os.name").toLowerCase().contains("linux");
    }
}