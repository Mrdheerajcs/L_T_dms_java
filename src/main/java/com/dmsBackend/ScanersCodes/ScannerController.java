package com.dmsBackend.ScanersCodes;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/scanner")
public class ScannerController {
    @Autowired
    private ScanService scanService;

    @PostMapping
    public String scanDoc(@RequestBody ScannerRequest request) {
       try{
            return scanService.scanDocument(request);
        } catch (Exception e) {
           return "Scan failed :" + e.getMessage();
       }
    }
}
