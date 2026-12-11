package com.dmsBackend.controller;

import com.dmsBackend.response.PasteRequest;
import com.dmsBackend.response.PasteResult;
import com.dmsBackend.service.DocumentPasteService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 *   POST /api/documents/paste     copy or move records / a whole folder
 * Nothing existing is changed; this is a new endpoint only.
 */
@RestController
@Slf4j
@RequestMapping("/api/documents")
public class DocumentPasteController {

    @Autowired
    private DocumentPasteService documentPasteService;

    @PostMapping("/paste")
    public PasteResult paste(@RequestBody PasteRequest request, HttpServletRequest http) {
        return documentPasteService.paste(request, http);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", String.valueOf(e.getReason())));
    }
}
