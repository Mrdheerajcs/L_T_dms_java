package com.dmsBackend.controller;

import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.Impl.ScannerService;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.dmsBackend.exception.NetworkException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scan")
public class ScanController {

    @Autowired
    private ScannerService scannerService;

    @PostMapping("/start")
    public ResponseEntity<ApiResponse<String>> startScan(@RequestParam int totalPages) {
        try {
            if (totalPages <= 0) {
                throw new IllegalArgumentException("Total pages must be greater than zero.");
            }

            String pdfFilePath = scannerService.scanDocument(totalPages);
            ApiResponse<String> response = ResponseUtils.createSuccessResponse(pdfFilePath, new TypeReference<String>() {});
            return new ResponseEntity<>(response, HttpStatus.OK);

        } catch (IllegalArgumentException e) {
            ApiResponse<String> errorResponse = ResponseUtils.createFailureResponse(
                    null, new TypeReference<String>() {}, e.getMessage(), HttpStatus.BAD_REQUEST.value());
            return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);

        } catch (NetworkException e) {
            ApiResponse<String> errorResponse = ResponseUtils.createFailureResponse(
                    null, new TypeReference<String>() {}, e.getMessage(), HttpStatus.SERVICE_UNAVAILABLE.value());
            return new ResponseEntity<>(errorResponse, HttpStatus.SERVICE_UNAVAILABLE);

        } catch (Exception e) {
            ApiResponse<String> errorResponse = ResponseUtils.createFailureResponse(
                    null, new TypeReference<String>() {}, "Unexpected error: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR.value());
            return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
