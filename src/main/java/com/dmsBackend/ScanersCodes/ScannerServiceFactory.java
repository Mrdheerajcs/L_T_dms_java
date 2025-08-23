//package com.dmsBackend.ScanersCodes;
//
//import com.dmsBackend.ScanersCodes.JacobTwainService;
//import com.dmsBackend.ScanersCodes.ScannerService;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.context.ApplicationContext;
//import org.springframework.stereotype.Component;
//
//@Component
//public class ScannerServiceFactory {
//
//    @Autowired
//    private ApplicationContext context;
//
//    public ScannerService getScannerService(String type) {
//        switch (type.toLowerCase()) {
//            case "twain":
//                return context.getBean(JacobTwainService.class);
//            // Add other scanner types here
//            default:
//                throw new IllegalArgumentException("Unknown scanner type: " + type);
//        }
//    }
//}