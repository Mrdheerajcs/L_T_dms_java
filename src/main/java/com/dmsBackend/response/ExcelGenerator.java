package com.dmsBackend.response;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.OutputStream;
import java.util.List;

public class ExcelGenerator {

    public static void generate(OutputStream outputStream, List<DocumentResponse> documents, String categoryName, String branch, String formattedFromDateForFilename, String formattedToDateForFilename) throws Exception {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("Documents");

        // Set up the header row
        Row headerRow = sheet.createRow(0);
        String[] headers = {
                "S.N.", "File No", "Title", "Subject", "Version", "Category", "Branch", "Department", "Count of Attach File", "Uploaded Date", "Approval Status"
        };

        int headerColumnIndex = 0;
        for (String header : headers) {
            headerRow.createCell(headerColumnIndex++).setCellValue(header);
        }

        // Populate data rows
        int rowIndex = 1;
        for (int i = 0; i < documents.size(); i++) {
            DocumentResponse doc = documents.get(i);
            Row row = sheet.createRow(rowIndex++);

            row.createCell(0).setCellValue(i + 1);  // S.N.
            row.createCell(1).setCellValue(doc.getFileNo());  // File No
            row.createCell(2).setCellValue(doc.getTitle());  // Title
            row.createCell(3).setCellValue(doc.getSubject());  // Subject
            row.createCell(4).setCellValue(doc.getVersion());  // Version
            row.createCell(5).setCellValue(doc.getCategoryName());  // Category
            row.createCell(6).setCellValue(doc.getBranchName());  // Branch
            row.createCell(7).setCellValue(doc.getDepartmentName());  // Department
            row.createCell(8).setCellValue(doc.getDocumentDetailsLength());  // Count of Attach File
            row.createCell(9).setCellValue(doc.getCreatedOn().toString());  // Uploaded Date (Convert Timestamp to String)
            row.createCell(10).setCellValue(doc.getApprovalStatus());  // Approval Status
        }

        // Adjust column widths
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }

        // Generate dynamic filename based on parameters
//        String fileName = String.format("%s_%s_%s_%s_To_%s_Documents.xlsx",
//                documents.get(0).getUserId(), branch, categoryName, formattedFromDateForFilename, formattedToDateForFilename);
        String fileName = "ddddd";
        // Write to output stream
        workbook.write(outputStream);
        workbook.close();
    }
}
