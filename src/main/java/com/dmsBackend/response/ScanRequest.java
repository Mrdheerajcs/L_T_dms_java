package com.dmsBackend.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public class ScanRequest {
    private int totalPages;
    private String scanType;

    public ScanRequest() {}

    public ScanRequest(int totalPages, String scanType) {
        this.totalPages = totalPages;
        this.scanType = scanType;
    }

    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }

    public String getScanType() { return scanType; }
    public void setScanType(String scanType) { this.scanType = scanType; }
}