package com.dmsBackend.ScanersCodes;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Data
public class ScannerRequest {
    private String outputPath = "C:\\Users\\INTEK\\Desktop\\scanned_docs";
    private String deviceName;
    private String format = "pdf";
    private int dpi = 300;
}
