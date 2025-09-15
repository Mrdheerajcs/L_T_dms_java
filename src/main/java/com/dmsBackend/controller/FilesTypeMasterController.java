package com.dmsBackend.controller;

import com.dmsBackend.entity.FilesTypeMaster;
import com.dmsBackend.service.FilesTypeMasterService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.dmsBackend.response.ApiResponse;


import java.util.List;

@RestController
@RequestMapping("/file-type")
public class FilesTypeMasterController {

    private static final Logger logger = LoggerFactory.getLogger(FilesTypeMasterController.class);


    @Autowired
    private FilesTypeMasterService filesTypeMasterService;


    @PostMapping("/create")
    public ResponseEntity<ApiResponse<FilesTypeMaster>> createFilesTypeMaster(
            @RequestBody FilesTypeMaster filesTypeMaster,
            HttpServletRequest request) {

        logger.info("Received request to create new FilesTypeMaster: {}", filesTypeMaster);

        ApiResponse<FilesTypeMaster> response = filesTypeMasterService.createFilesTypeMaster(filesTypeMaster, request);

        // ✅ Use status from ApiResponse instead of always 200
        return ResponseEntity
                .status(response.getStatus() != 0 ? response.getStatus() : HttpStatus.OK.value())
                .body(response);
    }

    @GetMapping("/getAll")
    public ResponseEntity<ApiResponse<List<FilesTypeMaster>>> getAllFilesTypeMaster() {
        logger.info("Received request to fetch all FilesTypeMaster.");
        return ResponseEntity.ok(filesTypeMasterService.getAllFilesTypeMaster());
    }
    @GetMapping("/getAllActive")
    public ResponseEntity<ApiResponse<List<FilesTypeMaster>>> getAllActiveFilesTypeMaster() {
        logger.info("Received request to fetch all active FilesTypeMaster.");
        return ResponseEntity.ok(filesTypeMasterService.getAllActiveFilesTypeMaster());
    }
    @GetMapping("/getById/{id}")
    public ResponseEntity<ApiResponse<FilesTypeMaster>> getFilesTypeMasterById(@PathVariable Integer id) {
        logger.info("Received request to fetch FilesTypeMaster with ID: {}", id);
        return ResponseEntity.ok(filesTypeMasterService.getFilesTypeMasterById(id));
    }
    @PutMapping("/updateById/{id}")
    public ResponseEntity<ApiResponse<FilesTypeMaster>> updateFilesTypeMaster(@PathVariable Integer id, @RequestBody FilesTypeMaster filesTypeMaster, HttpServletRequest request) {
        logger.info("Received request to update FilesTypeMaster with ID: {}", id);
        return ResponseEntity.ok(filesTypeMasterService.updateFilesTypeMaster(id, filesTypeMaster,request));
    }
    @PutMapping("/update/status/{id}")
    public ResponseEntity<ApiResponse<FilesTypeMaster>> updateFilesTypeMasterStatus(@PathVariable Integer id, @RequestParam Integer status, HttpServletRequest request) {
        logger.info("Received request to update FilesTypeMaster status with ID: {}", id);
        return ResponseEntity.ok(filesTypeMasterService.updateFileTypeStatus(id, status,request));
    }


}
