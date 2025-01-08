package com.dmsBackend.controller;

import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.layout.element.Image;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.Dispatch;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Scanner;

public class WIAScanner {

    private static final String SCANNED_DOCUMENTS_PATH = "C:\\Users\\INTEK\\Desktop\\DMSDocServer\\scanned_documents\\";

    public static String scanMultiplePages() {
        ActiveXComponent wia = new ActiveXComponent("WIA.CommonDialog");
        PdfDocument pdfDocument = null;
        Document document = null;

        try (Scanner scannerInput = new Scanner(System.in)) {
            // Ask the user for the number of pages to scan
            System.out.println("Enter the number of pages to scan:");
            int totalPages = scannerInput.nextInt();
            scannerInput.nextLine(); // Consume newline character

            // Generate a unique PDF filename based on timestamp
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            String pdfFileName = "scanned_document_" + timestamp + ".pdf";
            String pdfFilePath = SCANNED_DOCUMENTS_PATH + pdfFileName;

            // Create a new PDF document
            pdfDocument = new PdfDocument(new PdfWriter(pdfFilePath));
            document = new Document(pdfDocument);

            for (int page = 1; page <= totalPages; page++) {
                // Show the scan dialog
                Dispatch commonDialog = wia.getObject();

                // WIA constants directly specified as integers
                int scannerDeviceType = 1; // WiaDeviceType.ScannerDeviceType (value: 1)
                int unspecifiedIntent = 0; // WiaImageIntent.UnspecifiedIntent (value: 0)
                int maximizeQuality = 2; // WiaImageBias.MaximizeQuality (value: 2)

                // Start image acquisition
                Dispatch imageFile = Dispatch.call(commonDialog, "ShowAcquireImage", scannerDeviceType, unspecifiedIntent, maximizeQuality).toDispatch();

                if (imageFile != null) {
                    // Generate a temporary file path for the scanned image
                    String imageFileName = "scanned_image_temp.jpg";
                    String imageFilePath = SCANNED_DOCUMENTS_PATH + imageFileName;

                    // Save the scanned image to a file
                    Dispatch.call(imageFile, "SaveFile", imageFilePath);

                    // Read the image file into a byte array
                    byte[] imageData = readFileToByteArray(imageFilePath);

                    // Add the image data to the PDF
                    Image scannedImage = new Image(ImageDataFactory.create(imageData));
                    document.add(scannedImage);

                    // Delete the temporary image file
                    new File(imageFilePath).delete();

                    System.out.println("Page " + page + " scanned and added to PDF.");
                } else {
                    System.out.println("Failed to scan page " + page + ". Skipping...");
                }
            }

            System.out.println("All pages scanned. PDF saved at: " + pdfFilePath);
            return pdfFilePath;

        } catch (Exception e) {
            e.printStackTrace();
            return "Error scanning document: " + e.getMessage();
        } finally {
            if (document != null) {
                document.close();
            }
        }
    }

    private static byte[] readFileToByteArray(String filePath) throws IOException {
        File file = new File(filePath);
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            fis.read(data);
            return data;
        }
    }
}
