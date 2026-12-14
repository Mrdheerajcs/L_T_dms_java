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
    public ResponseEntity<?> releaseHold(
            @PathVariable Long holdId
    ) {
        Integer releasedBy = 1; // TODO: from session

        try {
            DocumentLegalHold hold = legalHoldService.releaseHold(holdId, releasedBy);
            return ResponseEntity.ok(hold);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}