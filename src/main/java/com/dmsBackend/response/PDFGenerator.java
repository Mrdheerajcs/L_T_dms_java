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

import java.io.OutputStream;
import java.util.List;

@Component
public class PDFGenerator {

    public void generate(OutputStream outputStream, List<DocumentResponse> documents, DocFilterRequest filterRequest, String fileName) throws Exception {
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdfDocument = new PdfDocument(writer);
        Document document = new Document(pdfDocument, PageSize.A4.rotate());

        // Extract metadata from filterRequest
        String status = filterRequest.getApprovalStatus() != null ? filterRequest.getApprovalStatus().toString() : "All";
        String categoryName = filterRequest.getCategoryId() != null ? "Category " + filterRequest.getCategoryId() : "All Categories";
        String branch = filterRequest.getBranchId() != null ? "Branch " + filterRequest.getBranchId() : "All Branches";
        String department = filterRequest.getDepartmentId() != null ? "Department " + filterRequest.getDepartmentId() : "All Departments";
        String fromDate = filterRequest.getStartDate() != null ? filterRequest.getStartDate().toString() : "N/A";
        String toDate = filterRequest.getEndDate() != null ? filterRequest.getEndDate().toString() : "N/A";

        // Add content to the PDF
        addTitle(document, categoryName);
        addMetadata(document, status, categoryName, department, branch, fromDate, toDate);
        addTable(document, documents);


        // Close the document
        document.close();
    }

    private static void addTitle(Document document, String categoryName) throws Exception {
        PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.TIMES_BOLD);
        Paragraph title = new Paragraph(categoryName + " Documents")
                .setFont(boldFont)
                .setFontSize(16)
                .setTextAlignment(TextAlignment.CENTER);
        document.add(title);
        document.add(new Paragraph("\n"));
    }

    private static void addMetadata(Document document, String status, String categoryName, String department, String branch, String fromDate, String toDate) throws Exception {
        float[] columnWidths = {3, 3, 3};
        Table table = new Table(UnitValue.createPercentArray(columnWidths)).setWidth(UnitValue.createPercentValue(100));
        PdfFont cellFont = PdfFontFactory.createFont(StandardFonts.HELVETICA);

        table.addCell(createCell("Branch: ", branch, cellFont));
        table.addCell(createCell("Department: ", department, cellFont));
        table.addCell(createCell("Status: ", status, cellFont));
        table.addCell(createCell("Category: ", categoryName, cellFont));
        table.addCell(createCell("From Date: ", fromDate, cellFont));
        table.addCell(createCell("To Date: ", toDate, cellFont));

        document.add(table);
        document.add(new Paragraph("\n"));
    }

    private static void addTable(Document document, List<DocumentResponse> documents) {
        float[] columnWidths = {3f, 5f, 10f, 10f, 5f, 10f, 10f, 10f, 5f, 10f, 12f};
        Table table = new Table(UnitValue.createPercentArray(columnWidths)).setWidth(UnitValue.createPercentValue(100));

        // Add headers
        String[] headers = {"S.N.", "File No", "Title", "Subject", "Version", "Category", "Branch", "Department", "Count of Attach File", "Uploaded Date", "Approval Status"};
        for (String header : headers) {
            table.addCell(new Cell().add(new Paragraph(header).setBold()).setTextAlignment(TextAlignment.CENTER));
        }

        // Add data rows
        for (int i = 0; i < documents.size(); i++) {
            DocumentResponse doc = documents.get(i);
            table.addCell(new Cell().add(new Paragraph(String.valueOf(i + 1))));
            table.addCell(new Cell().add(new Paragraph(doc.getFileNo())));
            table.addCell(new Cell().add(new Paragraph(doc.getTitle())));
            table.addCell(new Cell().add(new Paragraph(doc.getSubject())));
            table.addCell(new Cell().add(new Paragraph(doc.getVersion())));
            table.addCell(new Cell().add(new Paragraph(doc.getCategoryName())));
            table.addCell(new Cell().add(new Paragraph(doc.getBranchName())));
            table.addCell(new Cell().add(new Paragraph(doc.getDepartmentName())));
            table.addCell(new Cell().add(new Paragraph(String.valueOf(doc.getDocumentDetailsLength()))));
            table.addCell(new Cell().add(new Paragraph(doc.getCreatedOn().toString())));
            table.addCell(new Cell().add(new Paragraph(doc.getApprovalStatus())));
        }

        document.add(table);
    }

    private static Cell createCell(String label, String value, PdfFont font) {
        return new Cell().add(new Paragraph()
                .add(new Text(label).setFont(font).setBold())
                .add(new Text(value).setFont(font))
        ).setPadding(5);
    }
}
