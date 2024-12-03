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
        String formattedsFromDate = formatDate(formattedFromDate, "yyyy-MM-dd", "dd/MM/yyyy");
        String formattedsToDate = formatDate(formattedToDate, "yyyy-MM-dd", "dd/MM/yyyy");

// Row 1

        table.addCell(createMetadataCell("Branch: ", branch, cellFont));
        table.addCell(createMetadataCell("Department: ", department, cellFont));
        table.addCell(createMetadataCell("Status: ", status, cellFont));

        // Row 2: From Date, To Date
        table.addCell(createMetadataCell("Category: ", categoryName, cellFont));
        table.addCell(createMetadataCell("From Date: ", formattedsFromDate, cellFont));
        table.addCell(createMetadataCell("To Date: ", formattedsToDate, cellFont));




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

    private static Cell createMetadataCell(String label, String value, PdfFont font) {
        Paragraph paragraph = new Paragraph()
                .add(new Text(label).setFont(font).setBold())
                .add(new Text(value).setFont(font));
        return createCell(paragraph, font, false);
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
