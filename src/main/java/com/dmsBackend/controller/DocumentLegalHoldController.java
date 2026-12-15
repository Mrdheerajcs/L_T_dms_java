package com.dmsBackend.controller;

import com.dmsBackend.entity.DocumentLegalHold;
import com.dmsBackend.service.DocumentLegalHoldService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/legal-holds")
@RequiredArgsConstructor
public class DocumentLegalHoldController {

    private final DocumentLegalHoldService legalHoldService;

    @PostMapping("/place/{headerId}")
    public ResponseEntity<?> placeHold(
            @PathVariable Integer headerId,
            @RequestBody Map<String, String> body
    ) {
        String caseRef = body.get("caseReference");
        String reason = body.get("reason");
        Integer placedBy = 1; // TODO: get from session / current user

        try {
            DocumentLegalHold hold = legalHoldService.placeHold(headerId, caseRef, reason, placedBy);
            return ResponseEntity.ok(hold);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/release/{holdId}")
    public ResponseEntity<?> releaseHold(@PathVariable Long holdId) {
        Integer releasedBy = 1; // TODO: current user

        try {
            DocumentLegalHold hold = legalHoldService.releaseHold(holdId, releasedBy);

            // 🔥 Entity ke bajaye simple Map return karein
            Map<String, Object> response = new java.util.HashMap<>();
            response.put("id", hold.getId());
            response.put("status", hold.getStatus());
            response.put("releasedOn", hold.getReleasedOn());
            response.put("releasedBy", hold.getReleasedBy());
            response.put("documentHeaderId", hold.getDocumentHeader() != null ? hold.getDocumentHeader().getId() : null);
            response.put("message", "Legal hold released successfully");

            return ResponseEntity.ok(response);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}