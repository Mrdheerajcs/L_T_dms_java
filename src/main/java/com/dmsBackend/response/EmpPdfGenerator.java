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
import java.sql.Timestamp;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.List;

@Component
public class EmpPdfGenerator {

    public byte[] generatePdf(List<EmployeeResponse> employees, String branchName, String departmentName,
                              String statusString, String formattedFromDate, String formattedToDate) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfDocument pdfDocument = new PdfDocument(new PdfWriter(out));
            Document document = new Document(pdfDocument, PageSize.A4.rotate());

            System.out.println("branch: "+branchName+"  departmentName "+ departmentName);

            // Add Title
            Paragraph title = new Paragraph(statusString + " Employee Report")
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(16)
                    .setBold();
            document.add(title);

            // Add Filter Details
            Table filterTable = new Table(2).setWidth(UnitValue.createPercentValue(100));
            filterTable.addCell("Branch: " + branchName);
            filterTable.addCell("Department: " + departmentName);
            filterTable.addCell("Status: " + statusString);
            filterTable.addCell("Date Range: " + formattedFromDate + " to " + formattedToDate);
            document.add(filterTable);

            // Add Employee Data
            Table table = new Table(new float[]{1, 2, 2, 2, 2, 2, 2, 2, 2});
            table.setWidth(UnitValue.createPercentValue(100));

            String[] headers = {"S.N.", "Name", "Branch", "Department", "Role", "Status", "Created Date", "Mobile", "Email"};
            for (String header : headers) {
                table.addHeaderCell(new Cell().add(new Paragraph(header).setBold()));
            }
            employees.sort((e1, e2) -> {
                // Active first, Inactive second
                return e1.getStatus().compareToIgnoreCase(e2.getStatus());
            });

            int count = 1;
            for (EmployeeResponse emp : employees) {
                table.addCell(String.valueOf(count++));
                table.addCell(emp.getName());
                table.addCell(emp.getBranchName());
                table.addCell(emp.getDepartmentName());
                table.addCell(emp.getRoleName());
                table.addCell(emp.getStatus());
                table.addCell(formatTimestamp(emp.getCreateDate(), "dd/MM/yyyy"));
                table.addCell(emp.getMobile());
                table.addCell(emp.getEmail());
            }
            document.add(table);
            document.close();
            return out.toByteArray();
        }
    }

    public static String formatTimestamp(Timestamp timestamp, String format) {
        if (timestamp == null) return "";
        SimpleDateFormat sdf = new SimpleDateFormat(format);
        return sdf.format(timestamp);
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
        String sanitizedBranchName = branchName != null ? branchName.replaceAll("\\s+", "_") : "";
        String sanitizedDepartmentName = departmentName != null ? departmentName.replaceAll("\\s+", "_") : "";
        String name = sanitizedBranchName + "_" + sanitizedDepartmentName + "_Employee_Report.pdf";
        System.out.println("pdf generater "+ name);
        return name;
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
