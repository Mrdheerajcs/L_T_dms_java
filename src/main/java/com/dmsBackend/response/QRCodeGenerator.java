package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.EmployeeRepository;
import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

@Component
public class QRCodeGenerator {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    @Value("${server.host.name}")
    private String redirectPath;

    // Generate QR code and return the relative file path
    public String generateQRCode(Integer documentId, String title, String qrContent) throws WriterException, IOException {
        // Ensure the "QRCodesStorage" directory exists inside the "documentStoragePath"
        Path qrCodeDir = Paths.get(documentStoragePath, "QRCodesStorage");
        if (!Files.exists(qrCodeDir)) {
            Files.createDirectories(qrCodeDir);
        }

        // Sanitize title to avoid issues in file names
        String sanitizedTitle = title != null ? title.replaceAll("\\s+", "_") : "Untitled";
        String fileName = "Document_" + documentId + "_" + sanitizedTitle + "_" + System.currentTimeMillis() + ".png";
        Path qrCodePath = qrCodeDir.resolve(fileName);

        // QR code writer with reduced margin (padding)
        QRCodeWriter qrCodeWriter = new QRCodeWriter();

        // Set margin to a lower value (e.g., 1)
        BitMatrix bitMatrix = qrCodeWriter.encode(qrContent, BarcodeFormat.QR_CODE, 300, 300, Map.of(EncodeHintType.MARGIN, 1));

        // Write the QR code to the file
        MatrixToImageWriter.writeToPath(bitMatrix, "PNG", qrCodePath);

        // Return the full path to save in the database
        return qrCodePath.toAbsolutePath().toString();
    }

    public String generateQRCodeForDocument(DocumentHeader documentHeader) {
        try {
            // Retrieve employee details
            Integer empId = (documentHeader.getEmployee() != null) ? documentHeader.getEmployee().getId() : null;
            Employee employee = empId != null ? employeeRepository.findById(empId).orElse(null) : null;

            // Extract branch and department id
            Integer branchId = (employee != null && employee.getBranch() != null) ? employee.getBranch().getId() : null;
            Integer departmentId = (employee != null && employee.getDepartment() != null) ? employee.getDepartment().getId() : null;

            // Construct the redirect URL with additional parameters
            String redirectUrl = redirectPath + "/dms-ui#/searchByScan?id=" + documentHeader.getId()
                    + "&e=" + (empId != null ? empId : "")
                    + "&d=" + (departmentId != null ? departmentId : "")
                    + "&b=" + (branchId != null ? branchId : "");

            // Generate QR code using the constructed redirect URL
            return generateQRCode(documentHeader.getId(), documentHeader.getTitle(), redirectUrl);
        } catch (WriterException | IOException e) {
            throw new RuntimeException("Failed to generate QR Code", e);
        }
    }


    public String readQRCode(String qrCodeFilePath) {
        try {
            // Read the image file into a BufferedImage
            BufferedImage bufferedImage = ImageIO.read(new File(qrCodeFilePath));

            if (bufferedImage == null) {
                throw new IOException("Failed to read the image. Ensure the file is a valid image.");
            }

            // Decode the QR code using ZXing library
            LuminanceSource source = new BufferedImageLuminanceSource(bufferedImage);
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            Result result = new MultiFormatReader().decode(bitmap);

            // Return the QR code content
            return result.getText();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read the QR code image file.", e);
        } catch (NotFoundException e) {
            throw new RuntimeException("No QR code found in the provided image.", e);
        }
    }


    private String encodeUrlParam(String param) {
        try {
            return param != null ? java.net.URLEncoder.encode(param, StandardCharsets.UTF_8.toString()) : "";
        } catch (Exception e) {
            throw new IllegalArgumentException("Error encoding URL parameter", e);
        }
    }
}



//    StringBuilder qrContent = new StringBuilder();
//            qrContent.append("Branch: ").append(branchName).append("\n");
//                    qrContent.append("Department: ").append(departmentName).append("\n");
//                    qrContent.append("Category: ").append(documentHeader.getCategoryMaster() != null
//                    ? documentHeader.getCategoryMaster().getName() : "N/A").append("\n");
//                    qrContent.append("Year: ").append(documentHeader.getYearMaster() != null
//                    ? documentHeader.getYearMaster().getName() : "N/A").append("\n");
//                    qrContent.append("File No: ").append(documentHeader.getFileNo()).append("\n");
//                    qrContent.append("Title: ").append(documentHeader.getTitle()).append("\n");
//                    qrContent.append("Subject: ").append(documentHeader.getSubject()).append("\n");
//                    qrContent.append("Version: ").append(documentHeader.getVersion()).append("\n");
//                    qrContent.append("Redirect URL: ").append(redirectUrl);
//            return generateQRCode(documentHeader.getId(), documentHeader.getTitle(), qrContent.toString());
