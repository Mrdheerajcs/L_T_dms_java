package com.dmsBackend.service;

import com.dmsBackend.entity.ActionTypeForReport;
import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.Employee;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;

public interface DocumentActivityReportService {

    void logAction(
            DocumentHeader header,
            DocumentDetails detail,
            ActionTypeForReport actionType,
            String status,
            Employee actor,
            HttpServletRequest request,
            Map<String, Object> extra
    );
}
