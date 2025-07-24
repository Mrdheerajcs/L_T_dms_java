package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.FilesTypeMasterRepository;
import com.dmsBackend.response.DocumentDetailsResponse;
import com.dmsBackend.response.DocumentSaveRequest;
import com.dmsBackend.response.FileTypeCountDTO;
import com.dmsBackend.service.DocumentDetailsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.sql.Timestamp;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Service
public class DocumentDetailsServiceImpl implements DocumentDetailsService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentDetailsServiceImpl.class);

    private final DocumentDetailsRepository documentDetailsRepository;
    private final DocumentHeaderRepository documentHeaderRepository;

    @Autowired
    private FilesTypeMasterRepository filesTypeMasterRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;
    private final CategoryMasterRepository categoryMasterRepository;

    public DocumentDetailsServiceImpl(DocumentDetailsRepository documentDetailsRepository, DocumentHeaderRepository documentHeaderRepository,
                                      CategoryMasterRepository categoryMasterRepository) {
        this.documentDetailsRepository = documentDetailsRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.categoryMasterRepository = categoryMasterRepository;
    }

    @Transactional
    @Override
    public Map<String, Object> uploadFiles(List<MultipartFile> files, String branch, String department, String category, String year, String version) {
        branch = branch.replace(" ", "_");
        department = department.replace(" ", "_");
        category = category.replace(" ", "_");
        year = year.replace(" ", "_");
        version = version.replace(" ", "_");

        String relativeDir = String.format("%s/%s/%s/%s/%s", branch, department, year, category, version);
        String baseDir = documentStoragePath + "/" + relativeDir;

        File directory = new File(baseDir);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new RuntimeException("Failed to create directory: " + baseDir);
        }

        List<String> allowedExtensions = filesTypeMasterRepository.findActiveFileExtensions();
        List<String> filePaths = new CopyOnWriteArrayList<>();
        List<Map<String, String>> errors = new CopyOnWriteArrayList<>();

        ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
        List<Future<?>> futures = new ArrayList<>();

        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                futures.add(executorService.submit(() -> {
                    try {
                        if (Thread.currentThread().isInterrupted()) {
                            errors.add(Map.of("file", file.getOriginalFilename(), "error", "Upload was canceled"));
                            return;
                        }

                        String originalFileName = file.getOriginalFilename();
                        if (originalFileName == null) {
                            errors.add(Map.of("file", "Unknown", "error", "Invalid file name"));
                            return;
                        }

                        String fileExtension = originalFileName.substring(originalFileName.lastIndexOf(".")).toLowerCase();
                        if (!allowedExtensions.contains(fileExtension)) {
                            errors.add(Map.of("file", originalFileName, "error", "Unsupported file type"));
                            return;
                        }

                        String sanitizedFileName = System.currentTimeMillis() + "_" + originalFileName.replaceAll("[^a-zA-Z0-9.-]", "_");
                        Path destinationPath = Path.of(baseDir, sanitizedFileName);
                        Files.copy(file.getInputStream(), destinationPath, StandardCopyOption.REPLACE_EXISTING);

                        filePaths.add(relativeDir + "/" + sanitizedFileName);
                    } catch (IOException e) {
                        errors.add(Map.of("file", file.getOriginalFilename(), "error", e.getMessage()));
                    }
                }));
            }
        }

        // Wait for all file uploads
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException e) {
                errors.add(Map.of("file", "Unknown", "error", "Upload was canceled"));
                Thread.currentThread().interrupt(); // Reset interrupt flag
            } catch (ExecutionException e) {
                errors.add(Map.of("file", "Unknown", "error", e.getMessage()));
            }
        }

        executorService.shutdown();

        Map<String, Object> response = new HashMap<>();
        response.put("uploadedFiles", filePaths);
        response.put("errors", errors);
        return response;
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

        String branch = documentHeader.getEmployee().getBranch().getName().replaceAll("\\s+", "_");
        String department = documentHeader.getEmployee().getDepartment().getName().replaceAll("\\s+", "_");

        String newRelativeBaseDir = String.format("%s/%s/%s/%s",
                branch,
                department,
                yearMaster.getName(),
                categoryMaster.getName().replaceAll("\\s+", "_"));
        boolean hasCategoryOrYearChanged = oldFiles.stream()
                .anyMatch(file -> !file.getPath().contains(String.format("%s/%s", yearMaster.getName(), categoryMaster.getName().replaceAll("\\s+", "_"))));

        if (hasCategoryOrYearChanged) {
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

                    if (!Files.exists(oldPath)) {
                        System.out.println("Skipping move for new file: " + oldPath);
                        DocumentDetails newDocument = new DocumentDetails();
                        newDocument.setDocName(fileName);
                        newDocument.setPath(newRelativeDir + "/" + fileName);
                        newDocument.setVersion(newFile.getVersion());
                        newDocument.setDocumentHeader(documentHeader);
                        newDocument.setCreatedOn(new Timestamp(System.currentTimeMillis()));

                        documentDetailsRepository.save(newDocument);
                        updatedFiles.add(newDocument);
                        continue;
                    }

                    if (Files.exists(newPath)) {
                        System.out.println("File with the same name and version already exists: " + newPath);
                        oldFile.setPath(newRelativeDir + "/" + fileName);
                        oldFile.setVersion(newFile.getVersion());
                        oldFile.setUpdatedOn(new Timestamp(System.currentTimeMillis()));
                        documentDetailsRepository.save(oldFile);
                        continue;
                    }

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
            if (updatedFiles.stream().anyMatch(f -> f.getDocName().equals(fileName))) continue; // Skip if already processed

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

            if (!Files.exists(source)) {
                System.out.println("Skipping move for new file: " + source);
                DocumentDetails newDocument = new DocumentDetails();
                newDocument.setDocName(fileName);
                newDocument.setPath(newRelativeDir + "/" + fileName);
                newDocument.setVersion(newFile.getVersion());
                newDocument.setDocumentHeader(documentHeader);
                newDocument.setCreatedOn(new Timestamp(System.currentTimeMillis()));

                documentDetailsRepository.save(newDocument);
                updatedFiles.add(newDocument);
                continue;
            }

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
        System.out.println("Generating new path with parameters:");
        System.out.println("Branch: " + branch);
        System.out.println("Department: " + department);
        System.out.println("Year: " + yearMaster.getName());
        System.out.println("Category: " + categoryMaster.getName());
        System.out.println("Version: " + version);
        System.out.println("File Name: " + fileName);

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



    @Override
    public List<FileTypeCountDTO> getTop10FileTypesByYear() {
        List<Object[]> rawResult = documentDetailsRepository.findAllFileTypeCountsByYear();

        // Map<Year, List<DTO>>
        Map<Integer, List<FileTypeCountDTO>> groupedByYear = rawResult.stream()
                .map(obj -> new FileTypeCountDTO(
                        ((Number) obj[0]).intValue(),
                        (String) obj[1],
                        ((Number) obj[2]).longValue()
                ))
                .collect(Collectors.groupingBy(FileTypeCountDTO::getYear));

        // Take top 10 per year
        List<FileTypeCountDTO> top10PerYear = groupedByYear.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream()
                        .sorted(Comparator.comparingLong(FileTypeCountDTO::getFileCount).reversed())
                        .limit(10)
                )
                .collect(Collectors.toList());

        return top10PerYear;
    }


}
