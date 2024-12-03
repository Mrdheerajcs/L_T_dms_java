package com.dmsBackend.response;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.util.List;

@Component
public class EmpExcelGenerator {

    public byte[] generateExcel(List<EmployeeResponse> employees) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Employee Report");

            // Create Header Row
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                    "S.N.", "Name", "Branch Name", "Department Name",
                    "Role", "Status", "Created Date", "Mobile No.", "Email"
            };
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                CellStyle style = workbook.createCellStyle();
                Font font = workbook.createFont();
                font.setBold(true);
                style.setFont(font);
                cell.setCellStyle(style);
            }

            // Populate Data Rows
            int rowIdx = 1;
            int serialNumber = 1;
            for (EmployeeResponse employee : employees) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(serialNumber++);
                row.createCell(1).setCellValue(employee.getName() != null ? employee.getName() : "No Data");
                row.createCell(2).setCellValue(employee.getBranchName() != null ? employee.getBranchName() : "No Data");
                row.createCell(3).setCellValue(employee.getDepartmentName() != null ? employee.getDepartmentName() : "No Data");
                row.createCell(4).setCellValue(employee.getRoleName() != null ? employee.getRoleName() : "No Data");
                row.createCell(5).setCellValue(employee.getStatus() != null ? employee.getStatus() : "No Data");
                row.createCell(6).setCellValue(employee.getCreateDate() != null ? employee.getCreateDate().toString() : "No Data");
                row.createCell(7).setCellValue(employee.getMobile() != null ? employee.getMobile() : "No Data");
                row.createCell(8).setCellValue(employee.getEmail() != null ? employee.getEmail() : "No Data");
            }

            // Auto-size Columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating Excel", e);
        }
    }
}
