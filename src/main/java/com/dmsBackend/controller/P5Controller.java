package com.dmsBackend.controller;


import com.dmsBackend.P5Archive.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/p5/apis")
@RequiredArgsConstructor
@Slf4j
public class P5Controller {
    private final P5RestoreApiService restoreApiService;
    private final ArchiveDashboardP5Service dashboardService;

    @Value("${document.storage.path}")
    private String restoreBasePath;

    @PostMapping("/restore/{documentId}")
    public ResponseEntity<?> restoreDocument(
            @PathVariable Integer documentId
    ) {

        restoreApiService.restoreFile(documentId, restoreBasePath);

        return ResponseEntity.ok("Restore request submitted successfully");
    }

    @PostMapping("/restoreBulk/{policyId}")
    public ResponseEntity<String> restoreDocumentsBulk(
            @PathVariable Long policyId
    ) {

        restoreApiService.restoreFilesBulk(policyId, restoreBasePath);

        return ResponseEntity
                .accepted()
                .body("Your Policy Restore Request is Accepted");
    }



    @GetMapping("/counts")
    public ResponseEntity<DashboardCountResponse> getDashboardCounts() {
        return ResponseEntity.ok(dashboardService.getDashboardCounts());
    }


    @GetMapping("/dashboardByPolicy/{policyId}")
    public ResponseEntity<List<P5DashboardRes2>> getDashboardByPolicy(
            @PathVariable Integer policyId) {

        return ResponseEntity.ok(dashboardService.getDashboardByPolicy(policyId));
    }

    @GetMapping("/dashboardByPolicy/{policyId}/document/{headerId}")
    public ResponseEntity<List<P5DashboardRes3>> getDashboardByDocumentHeader(
            @PathVariable Integer policyId,
            @PathVariable Integer headerId) {

        return ResponseEntity.ok(
                dashboardService.getDashboardByDocumentHeader(policyId, headerId)
        );
    }


    @GetMapping("/files")
    public ResponseEntity<List<P5DashboardRes4>> getDocumentDetails(
            @RequestParam("ids") String idsCsv) {

        List<P5DashboardRes4> documents = dashboardService.getDocumentDetailsByIds(idsCsv);
        return ResponseEntity.ok(documents);
    }

}
