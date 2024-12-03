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

import java.awt.*;
import java.io.OutputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.List;

public class PDFGenerator {
    public static void generate(OutputStream outputStream, List<DocumentResponse> documents, String status, String categoryName, String department, String branch, String formattedFromDate, String formattedToDate) throws Exception {
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdfDocument = new PdfDocument(writer);
        Document document = new Document(pdfDocument, PageSize.A4.rotate());

        // Title Section
        String title = categoryName + " Documents";
        PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.TIMES_BOLD);
        Paragraph titleParagraph = new Paragraph(title)
                .setFont(boldFont)
                .setFontSize(16)
                .setTextAlignment(TextAlignment.CENTER);
        document.add(titleParagraph);
        document.add(new Paragraph("\n"));

        // Filter Parameters Table (if needed)
        float[] columnWidths = {3, 3, 3}; // Adjust the widths as needed
        Table table = new Table(UnitValue.createPercentArray(columnWidths)); // Specify column widths as percentages
        table.setWidth(UnitValue.createPercentValue(100)); // Set table width to 100% of the page width

        // Define Font
        PdfFont cellFont = PdfFontFactory.createFont(StandardFonts.HELVETICA);

// Row 1
        String branchText = "Branch: ";
        String branchValue = branch;
        Paragraph branchParagraph = new Paragraph()
                .add(new Text(branchText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(branchValue).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(branchParagraph, cellFont, true));

        String departmentText = "Department: ";
        String departmentValue = department;
        Paragraph departmentParagraph = new Paragraph()
                .add(new Text(departmentText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(departmentValue).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(departmentParagraph, cellFont, false));

        String categoryText = "Category: ";
        String categoryValue = categoryName;
        Paragraph categoryParagraph = new Paragraph()
                .add(new Text(categoryText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(categoryValue).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(categoryParagraph, cellFont, true));

// Row 2
        String statusText = "Status: ";
        String statusValue = status;
        Paragraph statusParagraph = new Paragraph()
                .add(new Text(statusText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(statusValue).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(statusParagraph, cellFont, false));

        String formattedsFromDate = formatDate(formattedFromDate, "yyyy-MM-dd", "dd/MM/yyyy");
        String formattedsToDate = formatDate(formattedToDate, "yyyy-MM-dd", "dd/MM/yyyy");

// From Date
        String fromDateText = "From Date: ";
        Paragraph fromDateParagraph = new Paragraph()
                .add(new Text(fromDateText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(formattedsFromDate).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(fromDateParagraph, cellFont, true));

// To Date
        String toDateText = "To Date: ";
        Paragraph toDateParagraph = new Paragraph()
                .add(new Text(toDateText).setFont(cellFont).setBold()) // Make only the label bold
                .add(new Text(formattedsToDate).setFont(cellFont)); // Keep the value normal
        table.addCell(createCell(toDateParagraph, cellFont, false));



// Add the table to the document
        document.add(table);

        document.add(new Paragraph("\n"));

        // Main Document Table
        float[] documentColumnWidths = {3f, 5f, 10f, 10f, 5f, 10f, 10f, 10f, 5f, 10f, 12f};
        Table documentTable = new Table(UnitValue.createPercentArray(documentColumnWidths));
        documentTable.setWidth(UnitValue.createPercentValue(100)); // Set table width to 100% of the page width

        // Add Header Cells
        documentTable.addCell(createHeaderCell("S.N."));
        documentTable.addCell(createHeaderCell("File No"));
        documentTable.addCell(createHeaderCell("Title"));
        documentTable.addCell(createHeaderCell("Subject"));
        documentTable.addCell(createHeaderCell("Version"));
        documentTable.addCell(createHeaderCell("Category"));
        documentTable.addCell(createHeaderCell("Branch"));
        documentTable.addCell(createHeaderCell("Department"));
        documentTable.addCell(createHeaderCell("Count of Attach File"));
        documentTable.addCell(createHeaderCell("Uploaded Date"));
        documentTable.addCell(createHeaderCell("Approval Status"));

        // Add Data Rows
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (int i = 0; i < documents.size(); i++) {
            DocumentResponse doc = documents.get(i);
            documentTable.addCell(createDataCell(String.valueOf(i + 1)));
            documentTable.addCell(createDataCell(doc.getFileNo()));
            documentTable.addCell(createDataCell(doc.getTitle()));
            documentTable.addCell(createDataCell(doc.getSubject()));
            documentTable.addCell(createDataCell(doc.getVersion()));
            documentTable.addCell(createDataCell(doc.getCategoryName()));
            documentTable.addCell(createDataCell(doc.getBranchName()));
            documentTable.addCell(createDataCell(doc.getDepartmentName()));
            documentTable.addCell(createDataCell(String.valueOf(doc.getDocumentDetailsLength())));
            documentTable.addCell(createDataCell(dateFormat.format(doc.getCreatedOn())));
            documentTable.addCell(createDataCell(doc.getApprovalStatus()));
        }

        // Add the table to the document
        document.add(documentTable);

        document.close();

        // Set the download file name with categoryName_Document format
        String fileName = String.format(
                "%s_%s_Document_%s_To_%s.pdf",
                categoryName,
                formattedFromDate,
                formattedToDate
        );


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


    // Method to create header cells
    private static Cell createHeaderCell(String content) {
        Cell cell = new Cell();
        cell.add(new Paragraph(content).setFontSize(11).setBold());
        cell.setTextAlignment(TextAlignment.CENTER);
        cell.setPadding(8); // Add padding for better readability
        return cell;
    }

    // Method to create data cells
    private static Cell createDataCell(String content) {
        Cell cell = new Cell();
        cell.add(new Paragraph(content).setFontSize(10));
        cell.setTextAlignment(TextAlignment.LEFT); // Align data to the left
        cell.setPadding(6); // Add padding for better readability
        return cell;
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
