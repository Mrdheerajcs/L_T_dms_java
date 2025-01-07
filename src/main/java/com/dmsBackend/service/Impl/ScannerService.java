package com.dmsBackend.service.Impl;

import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.Dispatch;
import org.springframework.stereotype.Service;


import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

@Service
public class ScannerService {

    private static final String SCANNED_DOCUMENTS_PATH = "C:\\Users\\INTEK\\Desktop\\DMSDocServer\\scanned_documents\\";

    public String scanDocumentOneByOne(int totalPages) throws Exception {
        ActiveXComponent wia = new ActiveXComponent("WIA.CommonDialog");
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String pdfFileName = "scanned_document_" + timestamp + ".pdf";
        String pdfFilePath = SCANNED_DOCUMENTS_PATH + pdfFileName;

        try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfFilePath));
             Document document = new Document(pdfDocument)) {

            for (int page = 1; page <= totalPages; page++) {
                Dispatch commonDialog = wia.getObject();
                Dispatch imageFile = Dispatch.call(commonDialog, "ShowAcquireImage", 1, 0, 2).toDispatch();

                if (imageFile != null) {
                    String imageFilePath = SCANNED_DOCUMENTS_PATH + "scanned_image_temp.jpg";
                    Dispatch.call(imageFile, "SaveFile", imageFilePath);

                    byte[] imageData = readFileToByteArray(imageFilePath);
                    Image scannedImage = new Image(ImageDataFactory.create(imageData));
                    document.add(scannedImage);

                    new File(imageFilePath).delete();
                } else {
                    throw new IOException("Failed to scan page " + page);
                }
            }
        } catch (Exception e) {
            throw new Exception("Error during one-by-one scanning process: " + e.getMessage(), e);
        }

        return pdfFilePath;
    }

    public String scanDocumentMultiple(int totalPages) throws Exception {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String pdfFileName = "scanned_document_multiple_" + timestamp + ".pdf";
        String pdfFilePath = SCANNED_DOCUMENTS_PATH + pdfFileName;

        try (PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfFilePath));
             Document document = new Document(pdfDocument)) {

            ActiveXComponent deviceManager = new ActiveXComponent("WIA.DeviceManager");
            Dispatch devices = deviceManager.getProperty("DeviceInfos").toDispatch();

            Dispatch scannerDevice = Dispatch.call(devices, "Item", 1).toDispatch();
            Dispatch device = Dispatch.call(scannerDevice, "Connect").toDispatch();

            Dispatch scannerItem = Dispatch.call(device, "Items").toDispatch();
            Dispatch item = Dispatch.call(scannerItem, "Item", 1).toDispatch();

            Dispatch properties = Dispatch.get(item, "Properties").toDispatch();

            setWiaProperty(properties, "6147", 300);
            setWiaProperty(properties, "6148", 300);

            setWiaProperty(properties, "6146", 4);
            setWiaProperty(properties, "6149", 827);
            setWiaProperty(properties, "6150", 1169);

            for (int page = 1; page <= totalPages; page++) {
                Dispatch imageFile = Dispatch.call(item, "Transfer").toDispatch();

                if (imageFile != null) {
                    String imageFilePath = SCANNED_DOCUMENTS_PATH + "scanned_image_page_" + page + ".jpg";
                    Dispatch.call(imageFile, "SaveFile", imageFilePath);

                    byte[] imageData = readFileToByteArray(imageFilePath);
                    Image scannedImage = new Image(ImageDataFactory.create(imageData));
                    document.add(scannedImage);

                    new File(imageFilePath).delete();
                } else {
                    throw new IOException("Failed to scan page " + page);
                }
            }
        } catch (Exception e) {
            throw new Exception("Error during multiple scanning process: " + e.getMessage(), e);
        }

        return pdfFilePath;
    }

    private void setWiaProperty(Dispatch properties, String propertyId, int value) {
        for (int i = 1; i <= Dispatch.get(properties, "Count").getInt(); i++) {
            Dispatch property = Dispatch.call(properties, "Item", i).toDispatch();
            String id = Dispatch.get(property, "PropertyID").toString();
            if (id.equals(propertyId)) {
                Dispatch.put(property, "Value", value);
                break;
            }
        }
    }

    private byte[] readFileToByteArray(String filePath) throws IOException {
        File file = new File(filePath);
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            fis.read(data);
            return data;
        }
    }
}
