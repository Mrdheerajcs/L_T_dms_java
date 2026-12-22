package com.dmsBackend.controller;

import com.dmsBackend.response.TransferLogFilterRequest;
import com.dmsBackend.response.TransferLogResponse;
import com.dmsBackend.service.DocumentTransferLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/transfer-log")
@RequiredArgsConstructor
@Slf4j
public class DocumentTransferLogController {

    private final DocumentTransferLogService transferLogService;

    @PostMapping("/search")
    public ResponseEntity<List<TransferLogResponse>> search(
            @RequestBody TransferLogFilterRequest request) {
        return ResponseEntity.ok(transferLogService.search(request));
    }
}