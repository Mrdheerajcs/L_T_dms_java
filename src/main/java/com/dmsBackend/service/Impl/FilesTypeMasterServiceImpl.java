package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.FilesTypeMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.FilesTypeMasterRepository;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.FilesTypeMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;


@Service
@Slf4j
public class FilesTypeMasterServiceImpl implements FilesTypeMasterService {

    private static final Logger logger = LoggerFactory.getLogger(FilesTypeMasterServiceImpl.class);


    @Autowired
    private FilesTypeMasterRepository filesTypeMasterRepository;

    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    CurrentUser currentUser;
    @Autowired
    AuditLogUtil auditLogUtil;

    @Override
    public ApiResponse<List<FilesTypeMaster>> getAllFilesTypeMaster() {
        logger.debug("Fetching all fileType from the database.");
        List<FilesTypeMaster> filesTypeMasters = filesTypeMasterRepository.findAllFilesTypeMasterOrdered();
        if (filesTypeMasters.isEmpty()) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "RECORD NOT FOUND", 400);
        }
        return ResponseUtils.createSuccessResponse(filesTypeMasters, new TypeReference<>() {});
    }



    @Override
    public ApiResponse<List<FilesTypeMaster>> getAllActiveFilesTypeMaster() {
        logger.debug("Fetching all Active fileType from the database.");
        List<FilesTypeMaster> filesTypeMasters=filesTypeMasterRepository.findActiveFileType();
        if (filesTypeMasters.isEmpty()) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "RECORD NOT FOUND", 400);
        }
        return  ResponseUtils.createSuccessResponse(filesTypeMasters, new TypeReference<>() {});
    }

    @Override
    public ApiResponse<FilesTypeMaster> getFilesTypeMasterById(Integer id) {
        logger.debug("Fetching fileType with ID: {} from the database.", id);
        if (id == null) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "ID cannot be null", 400);
        }
        Optional<FilesTypeMaster> fileType = filesTypeMasterRepository.findById(id);
        if (fileType.isPresent()) {
            logger.debug("fileType found: {}", fileType.get());
            return ResponseUtils.createSuccessResponse(fileType.get(), new TypeReference<>() {});
        } else {
            logger.warn("fileType with ID: {} not found.", id);
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "fileType not found", 404);
        }
    }


    @Transactional(rollbackFor = {Exception.class})
    @Override
    public ApiResponse<FilesTypeMaster> createFilesTypeMaster(FilesTypeMaster filesTypeMaster, HttpServletRequest request) {
        try {
            if (filesTypeMaster == null) {
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "filesTypeMaster object cannot be null", 400);
            }
            if (filesTypeMaster.getExtension() == null || filesTypeMaster.getExtension().isEmpty()) {
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "filesTypeMaster CODE CANNOT BE BLANK", 400);
            }
            if (filesTypeMaster.getFiletype() == null || filesTypeMaster.getFiletype().isEmpty()) {
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "filesTypeMaster CANNOT BE BLANK", 400);
            }

            filesTypeMaster.setCreatedOn(Helper.getCurrentTimeStamp());
            filesTypeMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
            filesTypeMaster.setIsActive(1);

            FilesTypeMaster savedFileTypeMaster = filesTypeMasterRepository.save(filesTypeMaster);
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "FileType",
                    "Create",
                    "Success",
                    savedFileTypeMaster.getId(),
                    savedFileTypeMaster.getFiletype(),
                    savedFileTypeMaster.getId(),
                    Map.of("name",savedFileTypeMaster.getFiletype(),"extesion", savedFileTypeMaster.getExtension()),
                    request
            );
            return ResponseUtils.createSuccessResponse(savedFileTypeMaster, new TypeReference<FilesTypeMaster>() {});
        } catch (ConstraintViolationException e) {
            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "FileType",
                    "Create",
                    "Failure",
                    null,                                 // ID not available if save failed
                    filesTypeMaster.getFiletype(),// use original name
                    null,
                    Map.of("error", e.getMessage()),     // log error message
                    request
            );
            return ResponseUtils.createFailureResponse(null, new TypeReference<FilesTypeMaster>() {},
                    "Validation failed for required fields: " + e.getMessage(), HttpStatus.BAD_REQUEST.value());
        }
    }
    @Transactional(rollbackFor = {Exception.class})
    @Override
    public ApiResponse<FilesTypeMaster> updateFilesTypeMaster(Integer id, FilesTypeMaster updatedFilesTypeMaster, HttpServletRequest request) {
        try {
            if (updatedFilesTypeMaster == null) {
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Updated object cannot be null", 400);
            }

            Optional<FilesTypeMaster> existExtension = filesTypeMasterRepository.findByExtension(updatedFilesTypeMaster.getExtension());

            if (existExtension.isPresent() && !existExtension.get().getId().equals(updatedFilesTypeMaster.getId())) {
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Extension already exists", 400);
            }


            Optional<FilesTypeMaster> existingFileTypeOpt = filesTypeMasterRepository.findById(id);
            if (existingFileTypeOpt.isPresent()) {
                FilesTypeMaster existingFileType = existingFileTypeOpt.get();
                Map<String, Object> previousData = Map.of(
                        "name", existingFileType.getFiletype(),
                        "extension", existingFileType.getExtension()
                );

                existingFileType.setFiletype(updatedFilesTypeMaster.getFiletype());
                existingFileType.setExtension(updatedFilesTypeMaster.getExtension());
                existingFileType.setIsActive(updatedFilesTypeMaster.getIsActive());
                existingFileType.setUpdatedOn(Helper.getCurrentTimeStamp());

                FilesTypeMaster savedFileTypeMaster = filesTypeMasterRepository.save(existingFileType);
                auditLogUtil.logAction(
                        currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                        "FileType",                              // form/page name
                        "Update",                                  // activity
                        "Success",                                 // status
                        savedFileTypeMaster.getId(),                     // entityId
                        savedFileTypeMaster.getFiletype(),                   // entityName
                        savedFileTypeMaster.getId(),                     // uniqueId (you can also pass null if not needed)
                        previousData,                              // previous branch data
                        request
                );
                return ResponseUtils.createSuccessResponse(savedFileTypeMaster, new TypeReference<FilesTypeMaster>() {
                });
            }  else {
                    // ❌ Failure case
                    auditLogUtil.logAction(
                            currentUser.getCurrentEmployeeOrThrow(),
                            "FileType",
                            "Update",
                            "Failure",
                            id,
                            null,
                            id,
                            Map.of("error", "FileType not found"),
                            request
                    );
                 //   throw new ResourceNotFoundException("BranchMaster not found for ", "Id", id);
                return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "File Type Master not found", 404);
                }
        } catch (ConstraintViolationException e) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<FilesTypeMaster>() {},
                    "Validation failed for required fields: " + e.getMessage(), HttpStatus.BAD_REQUEST.value());
        }
    }

    @Transactional(rollbackFor = {Exception.class})
    @Override
    public ApiResponse<FilesTypeMaster> updateFileTypeStatus(Integer fileTypeId, Integer status, HttpServletRequest request) {
        if (fileTypeId == null) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "FileType ID cannot be blank", 400);
        }
        if (status == null || (!status.equals(1) && !status.equals(0))) {
            return ResponseUtils.createFailureResponse(null, new TypeReference<>() {}, "Status must be either '1' (Active) or '0' (Inactive)", 400);
        }

        FilesTypeMaster filesTypeMaster = filesTypeMasterRepository.findById(fileTypeId)
                .orElseThrow(() ->
                {
                    auditLogUtil.logAction(
                            currentUser.getCurrentEmployeeOrThrow(),
                            "FileType",
                            "StatusUpdate",
                            "Failure",
                            fileTypeId,
                            null,
                            fileTypeId,
                            Map.of("error", "FileType not found"),
                            request
                    );
                    return new ResourceNotFoundException("FileType", "id", fileTypeId);
                });
               Map<String, Object> previousData = Map.of(

                "isActive",  filesTypeMaster.getIsActive()
        );

        filesTypeMaster.setIsActive(status);
        filesTypeMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        FilesTypeMaster updatedFileTypeMaster = filesTypeMasterRepository.save(filesTypeMaster);
        auditLogUtil.logAction(
                currentUser.getCurrentEmployeeOrThrow(),   // employee performing action
                "FileType",                              // form/page
                "StatusUpdate",                            // activity
                "Success",                                 // status
                updatedFileTypeMaster .getId(),                     // entityId
                updatedFileTypeMaster.getFiletype(),                   // entityName
                updatedFileTypeMaster .getId(),                     // uniqueId (or null if not needed)
                previousData,                              // previous data
                request
        );
        return ResponseUtils.createSuccessResponse(updatedFileTypeMaster, new TypeReference<FilesTypeMaster>() {});
    }




}
