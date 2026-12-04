package com.dmsBackend.controller;

import com.dmsBackend.response.AdvancedSearchPage;
import com.dmsBackend.response.AdvancedSearchRequest;
import com.dmsBackend.service.AdvancedSearchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * POST /api/documents/search/advanced
 * Body = { root: <search tree>, page: 0, size: 5 }. Returns one page of results.
 * The old POST /api/documents/search is not touched.
 */
@RestController
@Slf4j
@RequestMapping("/api/documents/search/advanced")
public class AdvancedSearchController {

    @Autowired
    private AdvancedSearchService advancedSearchService;

    @PostMapping
    public AdvancedSearchPage search(@RequestBody AdvancedSearchRequest request) {
        log.info("API CALL → Advanced Search Documents");
        return advancedSearchService.search(request);
    }

    // wrong / too big searches -> 400 with a readable message
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }
}
