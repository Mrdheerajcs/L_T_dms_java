package com.dmsBackend.response;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.util.List;

@Component
public class ExcelsGenerator {

    public static void generateExcel(
            OutputStream outputStream, List<DocumentResponse> documents, DocFilterRequest filterRequest, String fileName
    ) throws Exception {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("Documents");

        // Add filters information (optional)
        String status = filterRequest.getApprovalStatus() != null ? filterRequest.getApprovalStatus().toString() : "All";
        String categoryName = filterRequest.getCategoryId() != null ? "Category " + filterRequest.getCategoryId() : "All Categories";
        String branch = filterRequest.getBranchId() != null ? "Branch " + filterRequest.getBranchId() : "All Branches";
        String department = filterRequest.getDepartmentId() != null ? "Department " + filterRequest.getDepartmentId() : "All Departments";
        String fromDate = filterRequest.getStartDate() != null ? filterRequest.getStartDate().toString() : "N/A";
        String toDate = filterRequest.getEndDate() != null ? filterRequest.getEndDate().toString() : "N/A";

        // Header Row
        Row headerRow = sheet.createRow(0); // Create only one header row at row index 0
        String[] headers = {"S.N.", "File No", "Title", "Subject", "Category", "Branch", "Department", "Count of Attach File", "Uploaded Date", "Approval Status"};

        // Style for the header
        CellStyle headerStyle = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        headerStyle.setFont(font);

        // Populate header row
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headerStyle);
        }

        // Data Rows
        int rowIndex = 1; // Start data rows after the header
        for (int i = 0; i < documents.size(); i++) {
            DocumentResponse doc = documents.get(i);
            Row row = sheet.createRow(rowIndex++);

            row.createCell(0).setCellValue(i + 1);
            row.createCell(1).setCellValue(doc.getFileNo());
            row.createCell(2).setCellValue(doc.getTitle());
            row.createCell(3).setCellValue(doc.getSubject());
            row.createCell(4).setCellValue(doc.getCategoryName());
            row.createCell(5).setCellValue(doc.getBranchName());
            row.createCell(6).setCellValue(doc.getDepartmentName());
            row.createCell(7).setCellValue(doc.getDocumentDetailsLength());
            row.createCell(8).setCellValue(doc.getCreatedOn().toString());
            row.createCell(9).setCellValue(doc.getApprovalStatus());
        }

        // Auto-size columns for better visibility
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }

        workbook.write(outputStream); // Write the workbook to the output stream
        workbook.close(); // Close the workbook to free resources
    }
}
