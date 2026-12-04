package com.dmsBackend.response;

import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * What an operator gets back for one manual.
 * It deliberately contains NO employee, branch or password data of the uploader,
 * only what an operator needs to find and open the manual.
 */
@Getter
@Setter
public class OperatorManualResponse {

    private Integer headerId;
    private String fileNo;
    private String title;
    private String subject;
    private String category;
    private Timestamp publishedOn;
    private String publishedBy;
    private List<ManualFile> files = new ArrayList<>();

    @Getter
    @Setter
    public static class ManualFile {
        private Integer detailId;      // used to open the file: /api/manuals/files/{detailId}
        private String fileName;
        private String version;
        private String year;
        private String fileType;
        private String fileSizeHuman;
        private Integer pageCounts;
        private Timestamp approvedOn;
    }
}
