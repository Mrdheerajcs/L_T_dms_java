package com.dmsBackend.controller;

import com.dmsBackend.response.FavoriteDtos.*;
import com.dmsBackend.service.FavoriteClassificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 *   GET    /api/favorites?classificationId=     my favorites (dashboard card)
 *   GET    /api/favorites/ids                   header ids I starred
 *   POST   /api/favorites/{headerId}            star a record
 *   PATCH  /api/favorites/{headerId}/remove     un-star (soft delete: status only)
 *
 *   GET    /api/classifications                 my labels (+ how many records each has)
 *   POST   /api/classifications                 create a label
 *   PUT    /api/classifications/{id}            rename / recolour
 *   PATCH  /api/classifications/{id}/deactivate delete a label (soft delete: status only, records not touched)
 *   GET    /api/classifications/links           headerId -> my label ids
 *   PUT    /api/classifications/record/{headerId}   set the labels of one record
 *
 * Everything is private to the logged-in user. New endpoints only.
 */
@RestController
@Slf4j
@RequestMapping("/api")
public class FavoriteController {

    @Autowired
    private FavoriteClassificationService service;

    // ---- favorites
    @GetMapping("/favorites")
    public List<FavoriteItem> favorites(@RequestParam(required = false) Long classificationId) {
        return service.listFavorites(classificationId);
    }

    @GetMapping("/favorites/ids")
    public List<Integer> favoriteIds() {
        return service.favoriteIds();
    }

    @PostMapping("/favorites/{headerId}")
    public Map<String, Boolean> add(@PathVariable Integer headerId) {
        service.addFavorite(headerId);
        return Map.of("favorite", true);
    }

    @PatchMapping("/favorites/{headerId}/remove")   // 🆕 PATCH = status change, nothing is deleted
    public Map<String, Boolean> remove(@PathVariable Integer headerId) {
        service.removeFavorite(headerId);
        return Map.of("favorite", false);
    }

    // ---- classifications
    @GetMapping("/classifications")
    public List<ClassificationDto> classifications() {
        return service.myClassifications();
    }

    @PostMapping("/classifications")
    public ClassificationDto create(@RequestBody ClassificationRequest request) {
        return service.create(request);
    }

    @PutMapping("/classifications/{id}")
    public ClassificationDto update(@PathVariable Long id, @RequestBody ClassificationRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/classifications/{id}/deactivate")   // 🆕 PATCH = status change, nothing is deleted
    public Map<String, Boolean> delete(@PathVariable Long id) {
        service.delete(id);
        return Map.of("deleted", true);
    }

    @GetMapping("/classifications/links")
    public Map<Integer, List<Long>> links() {
        return service.recordLinks();
    }

    @PutMapping("/classifications/record/{headerId}")
    public Map<String, Boolean> setRecordLabels(@PathVariable Integer headerId, @RequestBody RecordLabelsRequest request) {
        service.setRecordLabels(headerId, request.classificationIds());
        return Map.of("saved", true);
    }

    // ---- errors
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", String.valueOf(e.getReason())));
    }
}