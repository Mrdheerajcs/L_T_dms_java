package com.dmsBackend.response;

import com.dmsBackend.response.EmployeeResponse;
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
            String[] headers = {"ID", "Name", "Branch Name", "Department Name", "Role", "Status", "Email"};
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
            for (EmployeeResponse employee : employees) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(employee.getId());
                row.createCell(1).setCellValue(employee.getName());
                row.createCell(2).setCellValue(employee.getBranchName());
                row.createCell(3).setCellValue(employee.getDepartmentName());
                row.createCell(4).setCellValue(employee.getRoleName());
                row.createCell(5).setCellValue(employee.getStatus());
                row.createCell(6).setCellValue(employee.getEmail());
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
