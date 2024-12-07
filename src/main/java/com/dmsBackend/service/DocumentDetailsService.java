package com.dmsBackend.service;

import com.dmsBackend.entity.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface DocumentDetailsService {


    List<String> uploadFiles(List<MultipartFile> files, String branch, String department, String category, String year, String version);

    void saveFileDetails(DocumentHeader documentHeader, List<String> filePaths);


    @Transactional
    List<DocumentDetails> updateFileDetails(CategoryMaster cat, YearMaster year, DocumentHeader documentHeader, List<String> filePaths);

    List<DocumentDetails> findDocumentsByHeaderId(Long headerId);

}
