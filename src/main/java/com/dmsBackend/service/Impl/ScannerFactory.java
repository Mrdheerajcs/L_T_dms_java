//package com.dmsBackend.service.Impl;
//
//import com.dmsBackend.service.ScannersService;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.beans.factory.annotation.Qualifier;
//import org.springframework.stereotype.Service;
//
//@Service
//public class ScannerFactory {
//
//    @Autowired
//    @Qualifier("usbScanner")
//    private ScannersService usbScannerService;
//
//    @Autowired
//    @Qualifier("twainScanner")
//    private ScannersService twainScannerService;
//
//    public ScannersService getScanner(String type) {
//        return switch (type.toLowerCase()) {
//            case "usb" -> usbScannerService;
//            case "twain" -> twainScannerService;
//            default -> throw new IllegalArgumentException("Unknown scanner type: " + type);
//        };
//    }
//}