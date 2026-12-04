package com.dmsBackend.controller;

import com.dmsBackend.response.SavedSearchRequest;
import com.dmsBackend.response.SavedSearchResponse;
import com.dmsBackend.service.SavedSearchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 *   GET    /api/documents/saved-searches?kind=SAVED|HISTORY   my list
 *   POST   /api/documents/saved-searches                      save with a name
 *   POST   /api/documents/saved-searches/history              remember a search I just ran
 *   DELETE /api/documents/saved-searches/{id}                 delete one of mine
 *   DELETE /api/documents/saved-searches/history              clear my recent searches
 */
@RestController
@Slf4j
@RequestMapping("/api/documents/saved-searches")
public class SavedSearchController {

    @Autowired
    private SavedSearchService savedSearchService;

    @GetMapping
    public List<SavedSearchResponse> list(@RequestParam(defaultValue = "SAVED") String kind) {
        return savedSearchService.list(kind);
    }

    @PostMapping
    public SavedSearchResponse save(@RequestBody SavedSearchRequest request) {
        return savedSearchService.save(request);
    }

    @PostMapping("/history")
    public Map<String, Boolean> addHistory(@RequestBody SavedSearchRequest request) {
        savedSearchService.addHistory(request);
        return Map.of("recorded", true);
    }

    @DeleteMapping("/{id}")
    public Map<String, Boolean> delete(@PathVariable Long id) {
        savedSearchService.delete(id);
        return Map.of("deleted", true);
    }

    @DeleteMapping("/history")
    public Map<String, Boolean> clearHistory() {
        savedSearchService.clearHistory();
        return Map.of("cleared", true);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }
}
