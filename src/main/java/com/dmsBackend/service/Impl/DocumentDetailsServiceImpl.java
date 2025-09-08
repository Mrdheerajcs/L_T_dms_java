

package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.CategoryMasterRepository;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.repository.FilesTypeMasterRepository;
import com.dmsBackend.response.*;
import com.dmsBackend.service.DocumentDetailsService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.tika.Tika;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.Timestamp;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class DocumentDetailsServiceImpl implements DocumentDetailsService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentDetailsServiceImpl.class);

    private final DocumentDetailsRepository documentDetailsRepository;
    private final DocumentHeaderRepository documentHeaderRepository;

    @Autowired
    private FilesTypeMasterRepository filesTypeMasterRepository;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    @Value("${document.archive.path}")
    private String documentArchivePath;

    private final CategoryMasterRepository categoryMasterRepository;

    public DocumentDetailsServiceImpl(DocumentDetailsRepository documentDetailsRepository, DocumentHeaderRepository documentHeaderRepository,
                                      CategoryMasterRepository categoryMasterRepository) {
        this.documentDetailsRepository = documentDetailsRepository;
        this.documentHeaderRepository = documentHeaderRepository;
        this.categoryMasterRepository = categoryMasterRepository;
    }

    private final Tika tika = new Tika();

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

        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException e) {
                errors.add(Map.of("file", "Unknown", "error", "Upload was canceled"));
                Thread.currentThread().interrupt();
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

            String documentName = filePathVersion.getPath().substring(filePathVersion.getPath().lastIndexOf('/') + 1);
            documentDetails.setDocName(documentName);
            documentDetails.setPath(filePathVersion.getPath());
            documentDetails.setVersion(filePathVersion.getVersion());
            documentDetails.setDocumentHeader(documentHeader);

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

        Map<Integer, List<FileTypeCountDTO>> groupedByYear = rawResult.stream()
                .map(obj -> new FileTypeCountDTO(
                        ((Number) obj[0]).intValue(),
                        (String) obj[1],
                        ((Number) obj[2]).longValue()
                ))
                .collect(Collectors.groupingBy(FileTypeCountDTO::getYear));

        return groupedByYear.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream()
                        .sorted(Comparator.comparingLong(FileTypeCountDTO::getFileCount).reversed())
                        .limit(10)
                )
                .collect(Collectors.toList());
    }

    // ===================== COMPARE FILES =====================

    @Override
    public ApiResponse<FileCompareResponse> compareFiles(FileCompareRequest request) {
        Optional<DocumentDetails> file1Opt = documentDetailsRepository.findById(request.getFirstFileId());
        Optional<DocumentDetails> file2Opt = documentDetailsRepository.findById(request.getSecondFileId());

        if (file1Opt.isEmpty() || file2Opt.isEmpty()) {
            return ResponseUtils.createNotFoundResponse("One or both files not found", HttpStatus.NOT_FOUND.value());
        }

        DocumentDetails file1 = file1Opt.get();
        DocumentDetails file2 = file2Opt.get();

        try {
            Path p1 = resolveWithFallback(file1.getPath());
            Path p2 = resolveWithFallback(file2.getPath());

            if (!Files.exists(p1) || !Files.exists(p2)) {
                logger.error("File not found -> p1: {} exists:{} | p2: {} exists:{}",
                        p1, Files.exists(p1), p2, Files.exists(p2));
                return ResponseUtils.createFailureResponse(
                        null, new TypeReference<FileCompareResponse>() {},
                        "One or both file paths are invalid", HttpStatus.BAD_REQUEST.value());
            }

            String mime1 = tika.detect(p1);
            String mime2 = tika.detect(p2);

            logger.info("Detected MIME types -> file1: {} | file2: {}", mime1, mime2);

            String fileType1 = getFileTypeFromName(file1.getDocName());
            String fileType2 = getFileTypeFromName(file2.getDocName());

            List<FileCompareResponse.DifferenceHighlight> differences = new ArrayList<>();
            FileCompareResponse.ComparisonSummary summary;
            boolean identical;
            double similarity;

            FileCompareResponse.FileContent leftFile;
            FileCompareResponse.FileContent rightFile;
            FileCompareResponse compareResponse;

            // IMAGE branch
            if (isImage(mime1) && isImage(mime2)) {
                ImageCompareResult imgResult = compareImagesAndGenerateDiff(
                        p1, p2, Paths.get(documentStoragePath).normalize());

                identical = imgResult.identical;
                similarity = imgResult.similarityPercent;

                summary = new FileCompareResponse.ComparisonSummary(0, 0, 0, 0, similarity);

                leftFile = new FileCompareResponse.FileContent(
                        file1.getDocName(), nv(file1.getVersion(), "1"),
                        file1.getPath(), Collections.emptyList(), fileType1);
                rightFile = new FileCompareResponse.FileContent(
                        file2.getDocName(), nv(file2.getVersion(), "1"),
                        file2.getPath(), Collections.emptyList(), fileType2);

                FileCompareResponse.FileComparisonResult comparisonResult =
                        new FileCompareResponse.FileComparisonResult(leftFile, rightFile, differences, summary);

                compareResponse = new FileCompareResponse(
                        identical, identical ? "Images are identical" : "Images are different", similarity);
                compareResponse.setComparisonResult(comparisonResult);
                compareResponse.setDifferences(differences);
                compareResponse.setDiffImagePath(imgResult.visualDiffRelativePath);

                return ResponseUtils.createSuccessResponse(compareResponse, new TypeReference<FileCompareResponse>() {});
            }

            // TEXT-BASED FILES branch (PDF, Word, DOCX, TXT, etc.)
            else if (isTextBasedFile(mime1, file1.getDocName()) && isTextBasedFile(mime2, file2.getDocName())) {
                ComparisonResult textResult = generateTextBasedComparisonWithHighlighting(
                        p1, p2, mime1, mime2, differences);

                identical = textResult.summary.getSimilarityPercentage() == 100.0;
                similarity = textResult.summary.getSimilarityPercentage();

                leftFile = new FileCompareResponse.FileContent(
                        file1.getDocName(), nv(file1.getVersion(), "1"),
                        file1.getPath(), Collections.emptyList(), fileType1);
                leftFile.setContent(textResult.leftHighlightedContent); // Set the full highlighted content
                leftFile.setHighlightedContent(textResult.leftHighlightedContent);

                rightFile = new FileCompareResponse.FileContent(
                        file2.getDocName(), nv(file2.getVersion(), "1"),
                        file2.getPath(), Collections.emptyList(), fileType2);
                rightFile.setContent(textResult.rightHighlightedContent); // Set the full highlighted content
                rightFile.setHighlightedContent(textResult.rightHighlightedContent);

                FileCompareResponse.FileComparisonResult fileComparisonResult =
                        new FileCompareResponse.FileComparisonResult(leftFile, rightFile, differences, textResult.summary);

                compareResponse = new FileCompareResponse(
                        identical, identical ? "Files are identical" : "Files are different", similarity);
                compareResponse.setComparisonResult(fileComparisonResult);
                compareResponse.setDifferences(differences);

                return ResponseUtils.createSuccessResponse(compareResponse, new TypeReference<FileCompareResponse>() {});
            }
            else {
                return ResponseUtils.createFailureResponse(
                        null, new TypeReference<FileCompareResponse>() {},
                        "Unsupported file types for comparison: " + mime1 + " and " + mime2,
                        HttpStatus.BAD_REQUEST.value());
            }

        } catch (Exception e) {
            logger.error("Error comparing files", e);
            return ResponseUtils.createFailureResponse(
                    null, new TypeReference<FileCompareResponse>() {},
                    "Error comparing files: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR.value());
        }
    }

    private boolean isTextBasedFile(String mimeType, String fileName) {
        String lowerFileName = fileName.toLowerCase();
        return mimeType.contains("text") ||
                mimeType.contains("pdf") ||
                mimeType.contains("word") ||
                mimeType.contains("msword") ||
                mimeType.contains("wordprocessingml") ||
                lowerFileName.endsWith(".txt") ||
                lowerFileName.endsWith(".pdf") ||
                lowerFileName.endsWith(".doc") ||
                lowerFileName.endsWith(".docx") ||
                lowerFileName.endsWith(".rtf") ||
                lowerFileName.endsWith(".odt");
    }

    private ComparisonResult generateTextBasedComparisonWithHighlighting(
            Path filePath1, Path filePath2, String mimeType1, String mimeType2,
            List<FileCompareResponse.DifferenceHighlight> differences) throws IOException {

        // Extract text content based on file type
        String content1 = extractTextFromFile(filePath1, mimeType1);
        String content2 = extractTextFromFile(filePath2, mimeType2);

        List<String> lines1 = Arrays.asList(content1.split("\\r?\\n"));
        List<String> lines2 = Arrays.asList(content2.split("\\r?\\n"));

        int totalLinesAdded = 0;
        int totalLinesDeleted = 0;
        int totalLinesModified = 0;
        int maxLines = Math.max(lines1.size(), lines2.size());

        // Track which lines are different
        Set<Integer> addedLineNumbers = new HashSet<>();
        Set<Integer> deletedLineNumbers = new HashSet<>();
        Set<Integer> modifiedLineNumbers = new HashSet<>();

        for (int i = 0; i < maxLines; i++) {
            String line1 = i < lines1.size() ? lines1.get(i) : null;
            String line2 = i < lines2.size() ? lines2.get(i) : null;

            if (line1 == null && line2 != null) {
                differences.add(new FileCompareResponse.DifferenceHighlight(-1, i + 1, "ADDED", "", line2, "#d4f6d4"));
                addedLineNumbers.add(i + 1);
                totalLinesAdded++;
            } else if (line1 != null && line2 == null) {
                differences.add(new FileCompareResponse.DifferenceHighlight(i + 1, -1, "DELETED", line1, "", "#f6d4d4"));
                deletedLineNumbers.add(i + 1);
                totalLinesDeleted++;
            } else if (line1 != null && line2 != null && !line1.equals(line2)) {
                differences.add(new FileCompareResponse.DifferenceHighlight(i + 1, i + 1, "MODIFIED", line1, line2, "#fff2d4"));
                modifiedLineNumbers.add(i + 1);
                totalLinesModified++;
            }
        }

        // Generate FULL content with highlighting - not just the differences
        String leftHighlighted = generateFullDocumentWithHighlighting(content1, deletedLineNumbers, modifiedLineNumbers, true);
        String rightHighlighted = generateFullDocumentWithHighlighting(content2, addedLineNumbers, modifiedLineNumbers, false);

        double similarity = calculateSimilarity(content1, content2);

        FileCompareResponse.ComparisonSummary summary = new FileCompareResponse.ComparisonSummary(
                totalLinesAdded, totalLinesDeleted, totalLinesModified, differences.size(), similarity);

        ComparisonResult result = new ComparisonResult();
        result.summary = summary;
        result.leftHighlightedContent = leftHighlighted;
        result.rightHighlightedContent = rightHighlighted;

        return result;
    }

    private String generateFullDocumentWithHighlighting(String content, Set<Integer> changedLineNumbers,
                                                        Set<Integer> modifiedLineNumbers, boolean isLeftFile) {

        if (content == null || content.trim().isEmpty()) {
            return "<div class='no-content'>No content available</div>";
        }

        StringBuilder html = new StringBuilder();
        html.append("<div class='full-document-content'>");

        String[] contentLines = content.split("\\r?\\n", -1);

        for (int i = 0; i < contentLines.length; i++) {
            int lineNumber = i + 1;
            String line = contentLines[i];

            if (line.trim().isEmpty()) {
                html.append("<div class='document-line empty-line'>&nbsp;</div>");
                continue;
            }

            String escapedLine = escapeHtml(line);

            // Apply highlighting based on change type
            if (modifiedLineNumbers.contains(lineNumber)) {
                // Modified lines (present in both files but different)
                html.append("<div class='document-line modified'>").append(escapedLine).append("</div>");
            } else if (changedLineNumbers.contains(lineNumber)) {
                // Added or deleted lines
                String cssClass = isLeftFile ? "deleted" : "added";
                html.append("<div class='document-line ").append(cssClass).append("'>").append(escapedLine).append("</div>");
            } else {
                // Unchanged lines
                html.append("<div class='document-line'>").append(escapedLine).append("</div>");
            }
        }

        html.append("</div>");
        return html.toString();
    }





    private String extractTextFromFile(Path filePath, String mimeType) throws IOException {
        if (mimeType.contains("pdf") || filePath.toString().toLowerCase().endsWith(".pdf")) {
            return extractTextFromPdf(filePath);
        } else if (mimeType.contains("word") || mimeType.contains("msword") ||
                filePath.toString().toLowerCase().endsWith(".doc")) {
            return extractTextFromDoc(filePath);
        } else if (mimeType.contains("wordprocessingml") ||
                filePath.toString().toLowerCase().endsWith(".docx")) {
            return extractTextFromDocx(filePath);
        } else {
            // For txt, csv, and other text files
            return new String(Files.readAllBytes(filePath), StandardCharsets.UTF_8);
        }
    }

    private String extractTextFromPdf(Path pdfPath) throws IOException {
        try (PDDocument document = PDDocument.load(pdfPath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    private String extractTextFromDoc(Path docPath) throws IOException {
        try (FileInputStream fis = new FileInputStream(docPath.toFile());
             HWPFDocument document = new HWPFDocument(fis);
             WordExtractor extractor = new WordExtractor(document)) {
            return extractor.getText();
        }
    }

    private String extractTextFromDocx(Path docxPath) throws IOException {
        try (FileInputStream fis = new FileInputStream(docxPath.toFile());
             XWPFDocument document = new XWPFDocument(fis);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

    private String generateDocumentHtmlContent(String content, List<String> lines,
                                               Map<Integer, String> singleLines,
                                               Map<Integer, String[]> modifiedLines,
                                               boolean isLeftFile) {

        if (content == null || content.trim().isEmpty()) {
            return "<div class='no-content'>No content available</div>";
        }

        StringBuilder html = new StringBuilder();
        html.append("<div class='document-content'>");

        String[] contentLines = content.split("\\r?\\n", -1);

        for (int i = 0; i < contentLines.length; i++) {
            int lineNumber = i + 1;
            String line = contentLines[i];

            if (line.trim().isEmpty()) {
                html.append("<div class='document-line empty-line'>&nbsp;</div>");
                continue;
            }

            String escapedLine = escapeHtml(line);

            if (modifiedLines.containsKey(lineNumber)) {
                String[] modifiedPair = modifiedLines.get(lineNumber);
                String relevantLine = isLeftFile ? modifiedPair[0] : modifiedPair[1];

                if (line.trim().equals(relevantLine.trim())) {
                    html.append("<div class='document-line modified'>").append(escapedLine).append("</div>");
                    continue;
                }
            }

            if (singleLines.containsKey(lineNumber)) {
                String relevantLine = singleLines.get(lineNumber);
                if (line.trim().equals(relevantLine.trim())) {
                    String cssClass = isLeftFile ? "deleted" : "added";
                    html.append("<div class='document-line ").append(cssClass).append("'>").append(escapedLine).append("</div>");
                    continue;
                }
            }

            html.append("<div class='document-line'>").append(escapedLine).append("</div>");
        }

        html.append("</div>");
        return html.toString();
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#039;");
    }

    private static class ComparisonResult {
        FileCompareResponse.ComparisonSummary summary;
        String leftHighlightedContent;
        String rightHighlightedContent;
    }

    private boolean isImage(String mime) {
        return mime != null && mime.startsWith("image/");
    }

    private String nv(String v, String d) {
        return (v == null || v.isBlank()) ? d : v;
    }

    private String getFileTypeFromName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "unknown";
        }

        String cleanFileName = fileName.trim();
        if (cleanFileName.contains("/")) {
            cleanFileName = cleanFileName.substring(cleanFileName.lastIndexOf("/") + 1);
        }
        if (cleanFileName.contains("\\")) {
            cleanFileName = cleanFileName.substring(cleanFileName.lastIndexOf("\\") + 1);
        }
        if (!cleanFileName.contains(".") || cleanFileName.endsWith(".")) {
            return "unknown";
        }

        String extension = cleanFileName.substring(cleanFileName.lastIndexOf(".") + 1).toLowerCase();
        if (extension.contains("?")) {
            extension = extension.substring(0, extension.indexOf("?"));
        }
        if (extension.contains("#")) {
            extension = extension.substring(0, extension.indexOf("#"));
        }
        return extension.isEmpty() || extension.length() > 10 ? "unknown" : extension;
    }

    private double calculateSimilarity(String s1, String s2) {
        if (s1.isEmpty() && s2.isEmpty()) return 100.0;
        int distance = levenshteinDistance(s1, s2);
        int maxLength = Math.max(s1.length(), s2.length());
        if (maxLength == 0) return 100.0;
        return ((double) (maxLength - distance) / maxLength) * 100.0;
    }

    private int levenshteinDistance(String s1, String s2) {
        int m = s1.length(), n = s2.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) {
            for (int j = 0; j <= n; j++) {
                if (i == 0) dp[i][j] = j;
                else if (j == 0) dp[i][j] = i;
                else if (s1.charAt(i - 1) == s2.charAt(j - 1)) dp[i][j] = dp[i - 1][j - 1];
                else dp[i][j] = 1 + Math.min(dp[i][j - 1], Math.min(dp[i - 1][j], dp[i - 1][j - 1]));
            }
        }
        return dp[m][n];
    }

    private static class ImageCompareResult {
        boolean identical;
        double similarityPercent;
        String visualDiffRelativePath;
    }

    private ImageCompareResult compareImagesAndGenerateDiff(Path p1, Path p2, Path base) throws IOException {
        BufferedImage img1 = ImageIO.read(p1.toFile());
        BufferedImage img2 = ImageIO.read(p2.toFile());

        if (img1 == null || img2 == null) {
            throw new IOException("Failed to read one of the images.");
        }

        if (img1.getWidth() != img2.getWidth() || img1.getHeight() != img2.getHeight()) {
            img2 = scale(img2, img1.getWidth(), img1.getHeight());
        }

        double same = 0, total = (double) img1.getWidth() * img1.getHeight();
        BufferedImage diffImg = new BufferedImage(img1.getWidth(), img1.getHeight(), BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < img1.getHeight(); y++) {
            for (int x = 0; x < img1.getWidth(); x++) {
                int rgb1 = img1.getRGB(x, y);
                int rgb2 = img2.getRGB(x, y);
                if (rgb1 == rgb2) {
                    diffImg.setRGB(x, y, rgb1);
                    same++;
                } else {
                    diffImg.setRGB(x, y, Color.RED.getRGB());
                }
            }
        }

        double similarity = (same / total) * 100.0;

        String diffsDirRel = "_diffs";
        Path diffsDir = base.resolve(diffsDirRel).normalize();
        Files.createDirectories(diffsDir);
        String outName = "imgdiff_" + System.currentTimeMillis() + ".png";
        Path out = diffsDir.resolve(outName);

        ImageIO.write(diffImg, "png", out.toFile());

        ImageCompareResult r = new ImageCompareResult();
        r.identical = similarity == 100.0;
        r.similarityPercent = similarity;
        r.visualDiffRelativePath = diffsDirRel + "/" + outName;
        return r;
    }

    private BufferedImage scale(BufferedImage src, int w, int h) {
        Image tmp = src.getScaledInstance(w, h, Image.SCALE_SMOOTH);
        BufferedImage resized = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = resized.createGraphics();
        g2d.drawImage(tmp, 0, 0, null);
        g2d.dispose();
        return resized;
    }

    private Path resolveWithFallback(String storedPath) {
        String cleaned = sanitizeStoredPath(storedPath);

        Path baseStorage = Paths.get(documentStoragePath).normalize();
        Path baseArchive = Paths.get(documentArchivePath).normalize();

        Path primary = baseStorage.resolve(cleaned).normalize();
        if (Files.exists(primary)) {
            logger.info("Using storage path: {}", primary);
            return primary;
        }

        Path fallback = baseArchive.resolve(cleaned).normalize();
        if (Files.exists(fallback)) {
            logger.info("Using archive path: {}", fallback);
            return fallback;
        }

        logger.warn("File not found in both storage and archive: {}", cleaned);
        return primary;
    }

    private String sanitizeStoredPath(String p) {
        if (p == null) return "";
        String cleaned = p.trim();
        if (cleaned.startsWith("ARCHIVED:")) {
            cleaned = cleaned.substring("ARCHIVED:".length());
        }
        cleaned = cleaned.replace("\\", "/");
        while (cleaned.startsWith("/")) cleaned = cleaned.substring(1);
        return cleaned;
    }


}
