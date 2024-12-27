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

    // Handle DataIntegrityViolationException specifically for duplicate entries
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolationException(DataIntegrityViolationException ex) {
        logger.error("Data Integrity Violation", ex);

        // Extract message from the most specific cause
        String message = ex.getMostSpecificCause().getMessage();
        logger.error("Root cause message: {}", message);

        // Handle specific unique constraint violations (for email, in this case)
        if (message.contains("UK_fopic1oh5oln2khj8eat6ino0") ||
                (message.contains("Duplicate entry") && message.contains("email"))) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)  // 409 Conflict for duplicate email
                    .body("This email address is already registered. Please use a different email.");
        }

        // If the violation is generic
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body("Duplicate entry detected. Please check your input.");
    }

    // Handle all other exceptions
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAllExceptions(Exception ex) {
        logger.error("Unexpected error", ex);

        // If the exception is caused by a rollback, try to get the root cause
        if (ex instanceof UnexpectedRollbackException) {
            Throwable rootCause = ex;
            while (rootCause.getCause() != null) {
                rootCause = rootCause.getCause();
            }

            // If the root cause is a data integrity violation related to email, handle it
            if (rootCause instanceof DataIntegrityViolationException) {
                String message = rootCause.getMessage();
                if (message.contains("UK_fopic1oh5oln2khj8eat6ino0") ||
                        (message.contains("Duplicate entry") && message.contains("email"))) {
                    return ResponseEntity
                            .status(HttpStatus.CONFLICT)
                            .body("This email address is already registered. Please use a different email.");
                }
            }
        }

        // Generic fallback message for unexpected errors
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("An unexpected error occurred. Please try again later.");
    }

    // Handle Access Denied exceptions (if needed)
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDeniedException(AccessDeniedException ex) {
        logger.error("Access Denied", ex);
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body("You do not have permission to access this resource.");
    }
}
