package com.dmsBackend.service.Impl;

import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.ComFailException;
import com.jacob.com.Dispatch;
import org.springframework.stereotype.Service;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.UUID;
import java.util.logging.Logger;

@Service
public class ScannerService {
    private static final Logger logger = Logger.getLogger(ScannerService.class.getName());
    private static final String TEMP_DIR = System.getProperty("java.io.tmpdir");

    private String createUniqueTempFilePath() {
        String uniqueFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis() + ".jpg";
        return new File(TEMP_DIR, uniqueFileName).getAbsolutePath();
    }

    private void cleanupTempFile(String filePath) {
        if (filePath != null) {
            File file = new File(filePath);
            if (file.exists()) {
                file.delete();
            }
        }
    }

    public byte[] scanDocumentOneByOne(int totalPages) throws Exception {
        ActiveXComponent wia = null;
        ByteArrayOutputStream pdfOutputStream = new ByteArrayOutputStream();
        String tempImagePath = null;

        try {
            wia = new ActiveXComponent("WIA.CommonDialog");
            logger.info("WIA initialized successfully");

            try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfOutputStream));
                 Document document = new Document(pdfDocument)) {

                for (int page = 1; page <= totalPages; page++) {
                    logger.info("Scanning page " + page);

                    Dispatch commonDialog = wia.getObject();
                    if (commonDialog == null) {
                        throw new Exception("Failed to create WIA dialog");
                    }

                    try {
                        Dispatch imageFile = Dispatch.call(commonDialog, "ShowAcquireImage",
                                1,  // Device selection - default scanner
                                0,  // Image intent - color
                                0   // Compressed format
                        ).toDispatch();

                        if (imageFile == null) {
                            throw new Exception("No image acquired from scanner");
                        }

                        // Create unique temp file path
                        tempImagePath = createUniqueTempFilePath();
                        logger.info("Saving scanned image to: " + tempImagePath);

                        // Save scanned image
                        Dispatch.call(imageFile, "SaveFile", tempImagePath);

                        // Read the image file and add to PDF
                        byte[] imageBytes = Files.readAllBytes(new File(tempImagePath).toPath());
                        Image scannedImage = new Image(ImageDataFactory.create(imageBytes));
                        document.add(scannedImage);

                        logger.info("Successfully added page " + page + " to PDF");
                    } catch (ComFailException e) {
                        throw new Exception("Scanner communication error: " + e.getMessage());
                    } finally {
                        cleanupTempFile(tempImagePath);
                    }
                }
            }
        } catch (Exception e) {
            logger.severe("Scanning error: " + e.getMessage());
            throw new Exception("Scanning failed: " + e.getMessage());
        } finally {
            if (wia != null) {
                try {
                    wia.safeRelease();
                } catch (Exception e) {
                    logger.warning("Failed to release WIA resources: " + e.getMessage());
                }
            }
            cleanupTempFile(tempImagePath);
        }

        return pdfOutputStream.toByteArray();
    }

    public byte[] scanDocumentMultiple(int totalPages) throws Exception {
        ByteArrayOutputStream pdfOutputStream = new ByteArrayOutputStream();
        ActiveXComponent deviceManager = null;
        String tempImagePath = null;

        try {
            deviceManager = new ActiveXComponent("WIA.DeviceManager");
            logger.info("WIA Device Manager initialized");

            try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfOutputStream));
                 Document document = new Document(pdfDocument)) {

                Dispatch devices = deviceManager.getProperty("DeviceInfos").toDispatch();
                if (Dispatch.get(devices, "Count").getInt() == 0) {
                    throw new Exception("No scanning devices found");
                }

                Dispatch scannerDevice = Dispatch.call(devices, "Item", 1).toDispatch();
                Dispatch device = Dispatch.call(scannerDevice, "Connect").toDispatch();
                Dispatch scannerItem = Dispatch.call(device, "Items").toDispatch();
                Dispatch item = Dispatch.call(scannerItem, "Item", 1).toDispatch();
                Dispatch properties = Dispatch.get(item, "Properties").toDispatch();

                // Configure scanner
                setWiaProperty(properties, "6147", 300); // X resolution
                setWiaProperty(properties, "6148", 300); // Y resolution
                setWiaProperty(properties, "6146", 4);   // Color mode
                setWiaProperty(properties, "6149", 827); // Width
                setWiaProperty(properties, "6150", 1169); // Height

                logger.info("Scanner properties configured");

                for (int page = 1; page <= totalPages; page++) {
                    logger.info("Scanning page " + page);

                    try {
                        Dispatch imageFile = Dispatch.call(item, "Transfer").toDispatch();
                        if (imageFile == null) {
                            throw new Exception("No image acquired from scanner");
                        }

                        // Create unique temp file path
                        tempImagePath = createUniqueTempFilePath();
                        logger.info("Saving scanned image to: " + tempImagePath);

                        // Save scanned image
                        Dispatch.call(imageFile, "SaveFile", tempImagePath);

                        // Read the image file and add to PDF
                        byte[] imageBytes = Files.readAllBytes(new File(tempImagePath).toPath());
                        Image scannedImage = new Image(ImageDataFactory.create(imageBytes));
                        document.add(scannedImage);

                        logger.info("Successfully added page " + page + " to PDF");
                    } catch (ComFailException e) {
                        throw new Exception("Scanner communication error on page " + page + ": " + e.getMessage());
                    } finally {
                        cleanupTempFile(tempImagePath);
                    }
                }
            }
        } catch (Exception e) {
            logger.severe("Scanning error: " + e.getMessage());
            throw new Exception("Scanning failed: " + e.getMessage());
        } finally {
            if (deviceManager != null) {
                try {
                    deviceManager.safeRelease();
                } catch (Exception e) {
                    logger.warning("Failed to release device manager resources: " + e.getMessage());
                }
            }
            cleanupTempFile(tempImagePath);
        }

        return pdfOutputStream.toByteArray();
    }

    private void setWiaProperty(Dispatch properties, String propertyId, int value) throws Exception {
        try {
            for (int i = 1; i <= Dispatch.get(properties, "Count").getInt(); i++) {
                Dispatch property = Dispatch.call(properties, "Item", i).toDispatch();
                String id = Dispatch.get(property, "PropertyID").toString();
                if (id.equals(propertyId)) {
                    Dispatch.put(property, "Value", value);
                    return;
                }
            }
            throw new Exception("Property " + propertyId + " not found");
        } catch (Exception e) {
            throw new Exception("Failed to set WIA property " + propertyId + ": " + e.getMessage());
        }
    }
}