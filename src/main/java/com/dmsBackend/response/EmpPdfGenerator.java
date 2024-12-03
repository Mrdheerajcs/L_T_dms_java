package com.dmsBackend.response;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.List;

@Component
public class EmpPdfGenerator {

    public byte[] generatePdf(List<EmployeeResponse> employees, String branchName, String departmentName,
                              String statusString, String formattedFromDate, String formattedToDate) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter writer = new PdfWriter(out);
            PdfDocument pdfDocument = new PdfDocument(writer);
//            Document document = new Document(pdfDocument);
            Document document = new Document(pdfDocument, PageSize.A4.rotate());

            // Title Section
            String title = "Employee Report";
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.TIMES_BOLD);
            Paragraph titleParagraph = new Paragraph(title)
                    .setFont(boldFont)
                    .setFontSize(16)
                    .setTextAlignment(TextAlignment.CENTER);
            document.add(titleParagraph);
            document.add(new Paragraph("\n"));

            // Filter Parameters Table
            float[] columnWidths = {2, 2}; // Adjust the widths as needed
            Table metadataTable = new Table(UnitValue.createPercentArray(columnWidths));
            metadataTable.setWidth(UnitValue.createPercentValue(100)); // Set table width to 100% of the page width

            PdfFont cellFont = PdfFontFactory.createFont(StandardFonts.HELVETICA);

            // Row 1: Branch, Department, Status
            metadataTable.addCell(createMetadataCell("Branch: ", branchName, cellFont));
            metadataTable.addCell(createMetadataCell("Department: ", departmentName, cellFont));
            metadataTable.addCell(createMetadataCell("Status: ", statusString, cellFont));

            // Combine the two dates into a single string
            String dateRange = "From Date: " + formattedFromDate + "    |    To Date: " + formattedToDate;
            metadataTable.addCell(createMetadataCell(dateRange, "", cellFont));


//            metadataTable.addCell(createMetadataCell("From Date: ", formattedFromDate, cellFont));
//            metadataTable.addCell(createMetadataCell("To Date: ", formattedToDate, cellFont));

            document.add(metadataTable);
            document.add(new Paragraph("\n")); // Add space after metadata table

            // Employee Data Table
            float[] employeeColumnWidths = {3f, 4f, 3f, 4f, 3f, 4f, 4f, 4f, 4f};
            Table employeeTable = new Table(UnitValue.createPercentArray(employeeColumnWidths));
            employeeTable.setWidth(UnitValue.createPercentValue(100)); // Set table width to 100% of the page width

            // Add Header Cells
            employeeTable.addCell(createHeaderCell("S.N."));
            employeeTable.addCell(createHeaderCell("Name"));
            employeeTable.addCell(createHeaderCell("Branch Name"));
            employeeTable.addCell(createHeaderCell("Department Name"));
            employeeTable.addCell(createHeaderCell("Role"));
            employeeTable.addCell(createHeaderCell("Status"));
            employeeTable.addCell(createHeaderCell("Created Date"));
            employeeTable.addCell(createHeaderCell("Mobile No."));
            employeeTable.addCell(createHeaderCell("Email"));

            // Add Data Rows
            int serialNumber = 1;
            for (EmployeeResponse employee : employees) {
                employeeTable.addCell(createDataCell(String.valueOf(serialNumber++)));
                employeeTable.addCell(createDataCell(employee.getName() != null ? employee.getName() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getBranchName() != null ? employee.getBranchName() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getDepartmentName() != null ? employee.getDepartmentName() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getRoleName() != null ? employee.getRoleName() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getStatus() != null ? employee.getStatus() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getCreateDate() != null ? employee.getCreateDate().toString() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getMobile() != null ? employee.getMobile() : "No Data"));
                employeeTable.addCell(createDataCell(employee.getEmail() != null ? employee.getEmail() : "No Data"));
            }

            document.add(employeeTable);
            document.close();

            return out.toByteArray();
        }
    }

    private static Cell createMetadataCell(String label, String value, PdfFont font) {
        Paragraph paragraph = new Paragraph()
                .add(new Text(label).setFont(font).setBold())
                .add(new Text(value).setFont(font));
        return createCell(paragraph, font, false);
    }

    private static Cell createCell(Paragraph content, PdfFont font, boolean isHeader) {
        Cell cell = new Cell();
        cell.add(content.setFont(font).setFontSize(11));
        cell.setPadding(12);
        cell.setTextAlignment(TextAlignment.CENTER);

        if (isHeader) {
            cell.setBold();
        }
        return cell;
    }

    private static Cell createHeaderCell(String content) {
        Cell cell = new Cell();
        cell.add(new Paragraph(content).setFontSize(11).setBold());
        cell.setTextAlignment(TextAlignment.CENTER);
        cell.setPadding(8);
        return cell;
    }

    private static Cell createDataCell(String content) {
        Cell cell = new Cell();
        cell.add(new Paragraph(content).setFontSize(10));
        cell.setTextAlignment(TextAlignment.LEFT);
        cell.setPadding(6);
        return cell;
    }
    public String getDynamicFileName(String branchName, String departmentName) {
        String sanitizedBranchName = branchName != null ? branchName.replaceAll("\\s+", "_") : "UnknownBranch";
        String sanitizedDepartmentName = departmentName != null ? departmentName.replaceAll("\\s+", "_") : "UnknownDepartment";
        return sanitizedBranchName + "_" + sanitizedDepartmentName + "_Employee_Report.pdf";
    }

    public static String formatDate(String date, String inputFormat, String outputFormat) {
        try {
            SimpleDateFormat inputFormatter = new SimpleDateFormat(inputFormat);
            SimpleDateFormat outputFormatter = new SimpleDateFormat(outputFormat);
            return outputFormatter.format(inputFormatter.parse(date));
        } catch (ParseException e) {
            e.printStackTrace();
            return ""; // Return empty string on error
        }
    }
}
