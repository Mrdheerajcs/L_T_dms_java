package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.response.DocumentDetailsResponse;
import com.dmsBackend.response.DocumentSaveRequest;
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
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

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
    public List<String> uploadFiles(List<MultipartFile> files, String branch, String department, String category, String year, String version) {
        List<String> filePaths = new ArrayList<>();

        // Replace spaces with underscores in the path components
        branch = branch.replace(" ", "_");
        department = department.replace(" ", "_");
        category = category.replace(" ", "_");
        year = year.replace(" ", "_");
        version = version.replace(" ", "_");

        String relativeDir = String.format("%s/%s/%s/%s/%s", branch, department, year, category, version);
        String baseDir = documentStoragePath + "/" + relativeDir;

        File directory = new File(baseDir);
        if (!directory.exists() && !directory.mkdirs()) {
            logger.error("Failed to create directory: {}", baseDir);
            throw new RuntimeException("Failed to create directory: " + baseDir);
        }

        List<String> allowedMimeTypes = Arrays.asList(
                "application/pdf",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "image/jpeg",
                "image/png"
        );

        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                String contentType = file.getContentType();
                if (contentType != null && !allowedMimeTypes.contains(contentType)) {
                    throw new RuntimeException("Unsupported file type: " + file.getOriginalFilename());
                }

                try {
                    // Sanitize file name
                    String sanitizedFileName = System.currentTimeMillis() + "_"
                            + file.getOriginalFilename().replaceAll("[^a-zA-Z0-9.]", "_");
                    String filePath = baseDir + "/" + sanitizedFileName;
                    File serverFile = new File(filePath);

                    // Save the file
                    file.transferTo(serverFile);

                    // Add relative path to the list
                    filePaths.add(relativeDir + "/" + sanitizedFileName);
                } catch (IOException e) {
                    logger.error("Failed to upload file: {}", file.getOriginalFilename(), e);
                    throw new RuntimeException("Failed to upload file: " + file.getOriginalFilename(), e);
                }
            }
        }

        return filePaths;
    }

    @Override
    public void saveFileDetails(DocumentHeader documentHeader, List<DocumentSaveRequest.FilePathVersion> filePaths) {
        for (DocumentSaveRequest.FilePathVersion filePathVersion : filePaths) {
            DocumentDetails documentDetails = new DocumentDetails();

            // Extract file name and set details
            String documentName = filePathVersion.getPath().substring(filePathVersion.getPath().lastIndexOf('/') + 1);
            documentDetails.setDocName(documentName);
            documentDetails.setPath(filePathVersion.getPath()); // Save the relative path
            documentDetails.setVersion(filePathVersion.getVersion());
            documentDetails.setDocumentHeader(documentHeader);

            // Set timestamps
            Timestamp currentTimestamp = new Timestamp(System.currentTimeMillis());
            documentDetails.setCreatedOn(currentTimestamp);
            documentDetails.setUpdatedOn(currentTimestamp);

            documentDetailsRepository.save(documentDetails);
        }
    }
    @Transactional
    @Override
    public List<DocumentDetails> updateFileDetails(
            CategoryMaster categoryMaster,
            YearMaster yearMaster,
            DocumentHeader documentHeader,
            List<DocumentSaveRequest.FilePathVersion> filePaths,
            String version,
            boolean updatePaths) {

        if (filePaths == null || filePaths.isEmpty()) {
            throw new IllegalArgumentException("File paths must not be empty.");
        }

        List<DocumentDetails> oldFiles = documentDetailsRepository.findByDocumentHeaderId(documentHeader.getId());
        Map<String, DocumentSaveRequest.FilePathVersion> newFilesMap = filePaths.stream()
                .collect(Collectors.toMap(f -> Paths.get(f.getPath()).getFileName().toString(), f -> f));

        List<DocumentDetails> updatedFiles = new ArrayList<>();

        // Replace spaces with underscores in branch and department names
        String branch = documentHeader.getEmployee().getBranch().getName().replaceAll("\\s+", "_");
        String department = documentHeader.getEmployee().getDepartment().getName().replaceAll("\\s+", "_");

        // Check if category or year has changed
        String newRelativeBaseDir = String.format("%s/%s/%s/%s",
                branch,
                department,
                yearMaster.getName(),
                categoryMaster.getName().replaceAll("\\s+", "_"));
        boolean hasCategoryOrYearChanged = oldFiles.stream()
                .anyMatch(file -> !file.getPath().contains(String.format("%s/%s", yearMaster.getName(), categoryMaster.getName().replaceAll("\\s+", "_"))));

        if (hasCategoryOrYearChanged) {
            // Move all files to the new directory
            for (DocumentDetails oldFile : oldFiles) {
                String fileName = Paths.get(oldFile.getPath()).getFileName().toString();
                String newRelativePath = generateNewPath(branch, department, yearMaster, categoryMaster, oldFile.getVersion(), fileName);

                Path oldPath = Paths.get(documentStoragePath, oldFile.getPath());
                Path newPath = Paths.get(documentStoragePath, newRelativePath);

                try {
                    Files.createDirectories(newPath.getParent());
                    Files.move(oldPath, newPath, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println("Moved file from " + oldPath + " to " + newPath);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to move file from " + oldPath + " to " + newPath, e);
                }

                oldFile.setPath(newRelativePath);
                oldFile.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
                documentDetailsRepository.save(oldFile);
            }
        }


        for (DocumentDetails oldFile : oldFiles) {
            String fileName = Paths.get(oldFile.getPath()).getFileName().toString();
            if (!newFilesMap.containsKey(fileName)) {
                documentDetailsRepository.delete(oldFile);
            } else {
                DocumentSaveRequest.FilePathVersion newFile = newFilesMap.get(fileName);

                if (newFile.getVersion() == null || newFile.getVersion().isEmpty()) {
                    throw new IllegalArgumentException("Version cannot be null or empty for file: " + fileName);
                }

                boolean versionChanged = !oldFile.getVersion().equals(newFile.getVersion());
                if (versionChanged && !hasCategoryOrYearChanged) {
                    String newRelativeDir = String.format("%s/%s/%s/%s/%s",
                            branch,
                            department,
                            yearMaster.getName(),
                            categoryMaster.getName().replaceAll("\\s+", "_"),
                            newFile.getVersion());
                    Path oldPath = Paths.get(documentStoragePath, oldFile.getPath());
                    Path newPath = Paths.get(documentStoragePath, newRelativeDir, fileName);

                    try {
                        Files.createDirectories(newPath.getParent());
                        Files.move(oldPath, newPath, StandardCopyOption.REPLACE_EXISTING);
                        System.out.println("Moved file from " + oldPath + " to " + newPath);
                    } catch (IOException e) {
                        throw new RuntimeException("Failed to move file from " + oldPath + " to " + newPath, e);
                    }

                    oldFile.setPath(newRelativeDir + "/" + fileName);
                    oldFile.setVersion(newFile.getVersion());
                    oldFile.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
                }

                documentDetailsRepository.save(oldFile);
                updatedFiles.add(oldFile);
            }
        }

        for (DocumentSaveRequest.FilePathVersion newFile : filePaths) {
            String fileName = Paths.get(newFile.getPath()).getFileName().toString();
            if (updatedFiles.stream().anyMatch(f -> f.getDocName().equals(fileName))) continue;

            if (newFile.getVersion() == null || newFile.getVersion().isEmpty()) {
                throw new IllegalArgumentException("Version cannot be null or empty for file: " + fileName);
            }

            String newRelativeDir = String.format("%s/%s/%s/%s/%s",
                    branch,
                    department,
                    yearMaster.getName(),
                    categoryMaster.getName().replaceAll("\\s+", "_"),
                    newFile.getVersion());
            Path source = Paths.get(newFile.getPath());
            Path target = Paths.get(documentStoragePath, newRelativeDir, fileName);

            try {
                Files.createDirectories(target.getParent());
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new RuntimeException("Failed to move file from " + source + " to " + target, e);
            }

            DocumentDetails documentDetails = new DocumentDetails();
            documentDetails.setDocName(fileName);
            documentDetails.setPath(newRelativeDir + "/" + fileName);
            documentDetails.setVersion(newFile.getVersion());
            documentDetails.setDocumentHeader(documentHeader);
            documentDetails.setCreatedOn(new Timestamp(System.currentTimeMillis()));

            documentDetailsRepository.save(documentDetails);
            updatedFiles.add(documentDetails);
        }

        return updatedFiles;
    }

    private String generateNewPath(String branch, String department, YearMaster yearMaster, CategoryMaster categoryMaster, String version, String fileName) {
        // Debugging parameter values
        System.out.println("Generating new path with parameters:");
        System.out.println("Branch: " + branch);
        System.out.println("Department: " + department);
        System.out.println("Year: " + yearMaster.getName());
        System.out.println("Category: " + categoryMaster.getName());
        System.out.println("Version: " + version);
        System.out.println("File Name: " + fileName);

        // Build the path
        return String.format("%s/%s/%s/%s/%s/%s",
                branch,
                department,
                yearMaster.getName(),
                categoryMaster.getName().replaceAll("\\s+", "_"),
                version,
                fileName);
    }



    @Override
    public List<DocumentDetailsResponse> findDocumentsByHeaderId(Integer headerId) {
        List<DocumentDetails> documentDetails = documentDetailsRepository.findByDocumentHeaderId(headerId);
        return documentDetails.stream()
                .map(details -> {
                    DocumentDetailsResponse response = new DocumentDetailsResponse();
                    response.setId(details.getId());
                    response.setDocName(details.getDocName());
                    response.setPath(details.getPath());
                    response.setVersion(details.getVersion());
                    response.setCreatedOn(details.getCreatedOn());
                    response.setUpdatedOn(details.getUpdatedOn());
                    return response;
                })
                .collect(Collectors.toList());
    }

}
