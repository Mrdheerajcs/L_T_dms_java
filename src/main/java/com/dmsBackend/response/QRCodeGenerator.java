package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.EmployeeRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

@Component
public class QRCodeGenerator {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;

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
            Integer empId = (documentHeader.getEmployee() != null) ? documentHeader.getEmployee().getId() : null;
            Employee employee = empId != null ? employeeRepository.findById(empId).orElse(null) : null;

            String branchName = (employee != null && employee.getBranch() != null) ? employee.getBranch().getName() : "N/A";
            String departmentName = (employee != null && employee.getDepartment() != null) ? employee.getDepartment().getName() : "N/A";

            String redirectUrl = "http://localhost:8080/api/documents/export" +
                    "?id=" + documentHeader.getId() +
                    "&title=" + encodeUrlParam(documentHeader.getTitle()) +
                    "&fileNo=" + encodeUrlParam(documentHeader.getFileNo());

            StringBuilder qrContent = new StringBuilder();
            qrContent.append("Branch: ").append(branchName).append("\n");
            qrContent.append("Department: ").append(departmentName).append("\n");
            qrContent.append("Category: ").append(documentHeader.getCategoryMaster() != null
                    ? documentHeader.getCategoryMaster().getName() : "N/A").append("\n");
            qrContent.append("Year: ").append(documentHeader.getYearMaster() != null
                    ? documentHeader.getYearMaster().getName() : "N/A").append("\n");
            qrContent.append("File No: ").append(documentHeader.getFileNo()).append("\n");
            qrContent.append("Title: ").append(documentHeader.getTitle()).append("\n");
            qrContent.append("Subject: ").append(documentHeader.getSubject()).append("\n");
            qrContent.append("Version: ").append(documentHeader.getVersion()).append("\n");
            qrContent.append("Redirect URL: ").append(redirectUrl);

            // Generate and return the relative QR code path
            return generateQRCode(documentHeader.getId(), documentHeader.getTitle(), qrContent.toString());

        } catch (WriterException | IOException e) {
            throw new RuntimeException("Failed to generate QR Code", e);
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
