package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.CategoryMaster;
import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.service.DocumentDetailsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class DocumentDetailsServiceImpl implements DocumentDetailsService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentDetailsServiceImpl.class);

    private final DocumentDetailsRepository documentDetailsRepository;
    private final DocumentHeaderRepository documentHeaderRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;
    private final CategoryMasterRepository categoryMasterRepository;

    public DocumentDetailsServiceImpl(DocumentDetailsRepository documentDetailsRepository, DocumentHeaderRepository documentHeaderRepository,
                                      CategoryMasterRepository categoryMasterRepository) {
        this.documentDetailsRepository = documentDetailsRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.categoryMasterRepository = categoryMasterRepository;
    }

    @Override
    public List<String> uploadFiles(List<MultipartFile> files, String category) {
        List<String> filePaths = new ArrayList<>();

        String year = String.valueOf(LocalDate.now().getYear());
        String month = String.format("%02d", LocalDate.now().getMonthValue());

        // Construct base directory using injected property
        String baseDir = String.format("%s/%s/%s/%s", documentStoragePath, year, month, category);

        // Create the directory if it doesn't exist
        File directory = new File(baseDir);
        if (!directory.exists() && !directory.mkdirs()) {
            logger.error("Failed to create directory: " + baseDir);
            throw new RuntimeException("Failed to create directory: " + baseDir);
        }

        // Allowed MIME types (optional, for validation)
        List<String> allowedMimeTypes = Arrays.asList(
                "application/pdf", // PDF
                "application/msword", // .doc
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", // .docx
                "application/vnd.ms-excel", // .xls
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", // .xlsx
                "image/jpeg", // .jpg, .jpeg
                "image/png"  // .png
        );

        // Iterate through each file and upload it
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                String contentType = file.getContentType();

                // Check if the file type is allowed
                if (contentType != null && !allowedMimeTypes.contains(contentType)) {
                    throw new RuntimeException("Unsupported file type: " + file.getOriginalFilename());
                }

                try {
                    // Sanitize and rename the file to avoid collisions
                    String sanitizedFileName = System.currentTimeMillis() + "_"
                            + file.getOriginalFilename().replaceAll("[^a-zA-Z0-9.]", "_");
                    String filePath = baseDir + "/" + sanitizedFileName;
                    File serverFile = new File(filePath);

                    // Save file to disk
                    file.transferTo(serverFile);
                    filePaths.add(filePath);  // Add the file path to the list
                } catch (IOException e) {
                    logger.error("Failed to upload file: " + file.getOriginalFilename(), e);
                    throw new RuntimeException("Failed to upload file: " + file.getOriginalFilename(), e);
                }
            }
        }

        return filePaths;  // Return the paths of the uploaded files
    }

    @Override
    public void saveFileDetails(DocumentHeader documentHeader, List<String> filePaths) {
        for (String filePath : filePaths) {
            DocumentDetails documentDetails = new DocumentDetails();

            // Extract the document name using forward slash
            String documentName = filePath.substring(filePath.lastIndexOf('/') + 1);
            documentDetails.setDocName(documentName); // Set the extracted document name
            documentDetails.setPath(filePath); // Set the file path
            documentDetails.setDocumentHeader(documentHeader); // Associate the document header

            // Set timestamps for created and updated on
            Timestamp currentTimestamp = new Timestamp(System.currentTimeMillis());
            documentDetails.setCreatedOn(currentTimestamp);
            documentDetails.setUpdatedOn(currentTimestamp);

            // Save each file's details into the database
            documentDetailsRepository.save(documentDetails);
        }
    }


    @Transactional
    @Override
    public List<DocumentDetails> updateFileDetails(CategoryMaster cat, DocumentHeader documentHeader, List<String> filePaths) {
        // First, delete the existing file details for the document header
        List<DocumentDetails> oldDocList=documentDetailsRepository.findByDocumentHeaderId(Long.valueOf(documentHeader.getId()));
        List<DocumentDetails> newDocList=documentDetailsRepository.findByDocumentHeaderId(Long.valueOf(documentHeader.getId()));
        documentDetailsRepository.deleteByDocumentHeader(documentHeader);

        // Then, save the new file details
        if (filePaths != null && !filePaths.isEmpty()) {
            for (String filePath : filePaths) {
                String fileName=filePath.substring(filePath.lastIndexOf('/') + 1);
                DocumentDetails documentDetails = new DocumentDetails();
                Path source = Paths.get(filePath); // Source file path


                String year = String.valueOf(LocalDate.now().getYear());
                String month = String.format("%02d", LocalDate.now().getMonthValue());
                // Construct base directory using injected property
                String baseDir = String.format("%s/%s/%s/%s", documentStoragePath, year, month, cat.getName());
                Path target = Paths.get(baseDir+"/"+fileName); // Destination file path
                try {
                    Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println("File moved successfully.");
                } catch (Exception e) {
                    e.printStackTrace();
                }
                // Extract the document name from the file path

                documentDetails.setDocName(fileName); // Set the extracted document name
                documentDetails.setPath(baseDir+"/"+fileName); // Set the file path
                documentDetails.setDocumentHeader(documentHeader); // Associate the document header

                // Set timestamps for created and updated on
                Timestamp currentTimestamp = new Timestamp(System.currentTimeMillis());
                documentDetails.setCreatedOn(currentTimestamp);
                documentDetails.setUpdatedOn(currentTimestamp);
                newDocList.add(documentDetails);
                // Save each file's details into the database
                documentDetailsRepository.save(documentDetails);
            }
        }
        if(cat.getId()!=documentHeader.getCategoryMaster().getId()){
            for(DocumentDetails file:oldDocList){
                Path filePath = Paths.get(file.getPath()); // Replace with your file path
                try {
                    File oldfile = new File(file.getPath()); // Replace with your file path

                    if (oldfile.exists()) {
                        Files.delete(filePath); // Deletes the file
                    }
                } catch (NoSuchFileException e) {
                    System.out.println("File not found: " + filePath);
                } catch (DirectoryNotEmptyException e) {
                    System.out.println("Directory is not empty: " + filePath);
                } catch (IOException e) {
                    System.out.println("An error occurred while deleting the file: " + e.getMessage());
                }
            }
        }

        return newDocList;
    }

//    @Override
//    public void saveFileDetails(DocumentHeader documentHeader, List<String> filePaths) {
//        for (String filePath : filePaths) {
//            DocumentDetails documentDetails = new DocumentDetails();
//
//            // Set document name and file path
//            String documentName = filePath.substring(filePath.lastIndexOf(File.separator) + 1);
//            documentDetails.setDocName(documentName);
//            documentDetails.setPath(filePath);
//
//            // Check if documentHeader is provided, otherwise handle accordingly
//            if (documentHeader != null) {
//                documentDetails.setDocumentHeader(documentHeader);
//            }
//
//            // Set timestamps for created and updated on
//            Timestamp currentTimestamp = new Timestamp(System.currentTimeMillis());
//            documentDetails.setUpdatedOn(currentTimestamp);
//            documentDetails.setCreatedOn(currentTimestamp);
//
//            // Logging the document name before saving
//            System.out.println("Saving document name: " + documentDetails.getDocName());
//
//            // Save each file's details into the database
//            documentDetailsRepository.save(documentDetails);
//        }
//    }

    @Override
    public List<DocumentDetails> findDocumentsByHeaderId(Long headerId) {
        return documentDetailsRepository.findByDocumentHeaderId(headerId);
    }
}
