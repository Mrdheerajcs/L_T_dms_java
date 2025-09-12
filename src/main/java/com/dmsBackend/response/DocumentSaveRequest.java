package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentHeader;

import java.util.List;

public class DocumentSaveRequest {
    private DocumentHeader documentHeader;
    private List<FilePathVersion> filePaths;

    // Getters and setters
    public DocumentHeader getDocumentHeader() {
        return documentHeader;
    }

    public void setDocumentHeader(DocumentHeader documentHeader) {
        this.documentHeader = documentHeader;
    }

    public List<FilePathVersion> getFilePaths() {
        return filePaths;
    }

    public void setFilePaths(List<FilePathVersion> filePaths) {
        this.filePaths = filePaths;
    }

    public static class FilePathVersion {
        private String path;
        private String version;

        public Long getYearId() {
            return yearId;
        }

        public void setYearId(Long yearId) {
            this.yearId = yearId;
        }

        private Long yearId;

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }
    }
}
