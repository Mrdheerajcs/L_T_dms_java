package com.dmsBackend.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolationException(DataIntegrityViolationException ex) {
        logger.error("Data Integrity Violation", ex);

        String message = ex.getMostSpecificCause().getMessage();
        logger.error("Root cause message: {}", message);

        // Check for unique_email constraint violation
        if (message.contains("UK_fopic1oh5oln2khj8eat6ino0") ||
                message.contains("Duplicate entry") && message.contains("email")) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT) // Using 409 instead of 500
                    .body("This email address is already registered. Please use a different email.");
        }

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body("Duplicate entry detected. Please check your input.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAllExceptions(Exception ex) {
        logger.error("Unexpected error", ex);

        if (ex instanceof UnexpectedRollbackException) {
            // Get the root cause
            Throwable rootCause = ex;
            while (rootCause.getCause() != null) {
                rootCause = rootCause.getCause();
            }

            // Check if root cause is a data integrity violation
            if (rootCause instanceof DataIntegrityViolationException) {
                String message = rootCause.getMessage();
                if (message.contains("UK_fopic1oh5oln2khj8eat6ino0") ||
                        message.contains("Duplicate entry") && message.contains("email")) {
                    return ResponseEntity
                            .status(HttpStatus.CONFLICT)
                            .body("This email address is already registered. Please use a different email.");
                }
            }
        }

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("This email address is already registered. Please use a different email.");
    }
}