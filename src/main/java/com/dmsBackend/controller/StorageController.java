package com.dmsBackend.controller;


import com.dmsBackend.response.StorageStatusDTO;
import com.dmsBackend.service.Impl.StorageMonitorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/storage")
@RequiredArgsConstructor
public class StorageController {

    private final StorageMonitorService storageMonitorService;

    /** Dashboard card ke liye — sirf admin */
    @GetMapping("/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getStorageStatus() {
        List<StorageStatusDTO> statuses = storageMonitorService.getStorageStatuses();

        boolean anyCrossed = statuses.stream().anyMatch(StorageStatusDTO::isThresholdCrossed);
        boolean anyCritical = statuses.stream()
                .anyMatch(s -> "CRITICAL".equals(s.getStatus()));

        Map<String, Object> response = new HashMap<>();
        response.put("statuses", statuses);
        response.put("anyThresholdCrossed", anyCrossed);
        response.put("anyCritical", anyCritical);
        response.put("timestamp", System.currentTimeMillis());

        return ResponseEntity.ok(response);
    }
}