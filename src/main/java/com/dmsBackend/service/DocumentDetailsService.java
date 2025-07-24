package com.dmsBackend.service;

import com.dmsBackend.entity.*;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.response.DocumentDetailsResponse;
import com.dmsBackend.response.DocumentSaveRequest;
import com.dmsBackend.response.FileTypeCountDTO;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface DocumentDetailsService {


//    List<String> uploadFiles(List<MultipartFile> files, String branch, String department, String category, String year, String version);


    @Transactional
    Map<String, Object> uploadFiles(List<MultipartFile> files, String branch, String department, String category, String year, String version);

    void saveFileDetails(DocumentHeader documentHeader, List<DocumentSaveRequest.FilePathVersion> filePaths);

    @Transactional
    List<DocumentDetails> updateFileDetails(
            CategoryMaster categoryMaster,
            YearMaster yearMaster,
            DocumentHeader documentHeader,
            List<DocumentSaveRequest.FilePathVersion> filePaths,
            String version,
            boolean updatePaths);

    List<DocumentDetailsResponse> findDocumentsByHeaderId(Integer headerId);


    List<FileTypeCountDTO> getTop10FileTypesByYear();
}
