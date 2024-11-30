package com.dmsBackend.response;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.layout.properties.TextAlignment;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.List;

public class PDFGenerator {
    public static void generate(OutputStream outputStream, List<DocumentResponse> documents, String categoryName, String branch, String formattedFromDate, String formattedToDate) throws Exception {
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdfDocument = new PdfDocument(writer);
        Document document = new Document(pdfDocument);

        // Set title dynamically
        String title = categoryName + " Documents";
        Paragraph titleParagraph = new Paragraph(title).setFontSize(16).setBold();
        titleParagraph.setTextAlignment(TextAlignment.CENTER);
        document.add(titleParagraph);

        // Add Filter Parameters Table
        Table paramsTable = new Table(2);
        paramsTable.addCell("Filter Parameter");
        paramsTable.addCell("Value");
        paramsTable.addCell("From Date");
        paramsTable.addCell(formattedFromDate);
        paramsTable.addCell("To Date");
        paramsTable.addCell(formattedToDate);
        document.add(paramsTable);

        // Add main table with document data
        Table documentTable = new Table(11);
        documentTable.addCell("S.N.").setWidth(3f);
        documentTable.addCell("File No").setWidth(5f);
        documentTable.addCell("Title").setWidth(10f);
        documentTable.addCell("Subject").setWidth(10f);
        documentTable.addCell("Version").setWidth(5f);
        documentTable.addCell("Category").setWidth(10f);
        documentTable.addCell("Branch").setWidth(10f);
        documentTable.addCell("Department").setWidth(10f);
        documentTable.addCell("Count of Attach File").setWidth(5f);
        documentTable.addCell("Uploaded Date").setWidth(10f);
        documentTable.addCell("Approval Status").setWidth(12f);

        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (int i = 0; i < documents.size(); i++) {
            DocumentResponse doc = documents.get(i);
            documentTable.addCell(String.valueOf(i + 1));
            documentTable.addCell(doc.getFileNo());
            documentTable.addCell(doc.getTitle());
            documentTable.addCell(doc.getSubject());
            documentTable.addCell(doc.getVersion());
            documentTable.addCell(doc.getCategoryName());
            documentTable.addCell(doc.getBranchName());
            documentTable.addCell(doc.getDepartmentName());
            documentTable.addCell(String.valueOf(doc.getDocumentDetailsLength()));
            documentTable.addCell(dateFormat.format(doc.getCreatedOn()));
            documentTable.addCell(doc.getApprovalStatus());
        }

        document.add(documentTable);
        document.close();
    }
}