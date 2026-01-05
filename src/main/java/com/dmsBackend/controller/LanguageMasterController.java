package com.dmsBackend.controller;

import com.dmsBackend.entity.LanguageMaster;
import com.dmsBackend.response.LanguageMasterRequest;
import com.dmsBackend.service.LanguageMasterService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/languageMaster")
@CrossOrigin
public class LanguageMasterController {

    @Autowired
    private LanguageMasterService languageMasterService;

    // ================= GET ALL =================
    @GetMapping("/getAll/{flag}")
    public ResponseEntity<List<LanguageMaster>> getAllLanguageMaster(
            @PathVariable int flag) {

        return ResponseEntity.ok(
                languageMasterService.findAllLanguageMaster(flag)
        );
    }

    // ================= GET BY ID =================
    @GetMapping("/getById/{id}")
    public ResponseEntity<LanguageMaster> getLanguageMasterById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                languageMasterService.findLanguageMasterById(id)
        );
    }

    // ================= CREATE =================
    @PostMapping("/create")
    public ResponseEntity<LanguageMaster> createLanguageMaster(
            @RequestBody LanguageMasterRequest request,
            HttpServletRequest httpRequest) {

        LanguageMaster saved =
                languageMasterService.saveLanguageMaster(request, httpRequest);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<LanguageMaster> updateLanguageMaster(
            @PathVariable Long id,
            @RequestBody LanguageMasterRequest request,
            HttpServletRequest httpRequest) {

        return ResponseEntity.ok(
                languageMasterService.updateLanguageMaster(request, id, httpRequest)
        );
    }


    // ================= STATUS UPDATE =================
    @PutMapping("/status/{id}")
    public ResponseEntity<LanguageMaster> updateLanguageStatus(
            @PathVariable Long id,
            @RequestParam Boolean isActive,
            HttpServletRequest request) {

        return ResponseEntity.ok(
                languageMasterService.updateStatus(id, isActive, request)
        );
    }
}
