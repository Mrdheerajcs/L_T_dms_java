package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.DocumentActivityReportRopository;
import com.dmsBackend.service.DocumentActivityReportService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Service
@Transactional
public class DocumentActivityReportServiceImpl
        implements DocumentActivityReportService {

    @Autowired
    private DocumentActivityReportRopository repository;

    @PersistenceContext
    private EntityManager entityManager;


    @Override
    public void logAction(
            DocumentHeader header,
            DocumentDetails detail,
            ActionTypeForReport actionType,
            String status,
            Employee actor,
            HttpServletRequest request,
            Map<String, Object> extra) {

        header = entityManager.merge(header);

        DocumentActivityReport r = new DocumentActivityReport();

        // -------- Header data --------
        r.setDocumentHdId(Long.valueOf(header.getId()));
        r.setDocumentName(header.getFileNo());
        r.setTitle(header.getTitle());
        r.setSubject(header.getSubject());
        r.setDepartmentId(Long.valueOf(header.getDepartmentMaster().getId()));
        r.setBranchId(Long.valueOf(header.getBranchMaster().getId()));
        if (header.getCategoryMaster() != null) {
            r.setCategory(header.getCategoryMaster().getName());
            r.setCategoryId(Long.valueOf(header.getCategoryMaster().getId()));
        }

        // -------- Detail data --------
        if (detail != null) {
            r.setDocumentDtId(Long.valueOf(detail.getId()));
            r.setFileName(detail.getDocName());
            r.setVersion(detail.getVersion());
            r.setFileSize(detail.getFileSizeHuman());
        }

        // -------- Action --------
        r.setActionType(actionType);
        r.setActionDate(LocalDateTime.now());
        r.setActionBy(actor.getEmail());
        r.setEmpId(Long.valueOf(actor.getId()));
        r.setUserRole(actor.getRole() != null ? actor.getRole().getRole() : null);
        r.setStatus(status);

        // -------- Tracking --------
        if (request != null) {
            r.setIpAddress(request.getRemoteAddr());
        } else {
            r.setIpAddress("SYSTEM");
        }


        if (extra != null) {
            r.setRemarks(extra.toString()); // simple JSON-style storage
            if (extra.containsKey("jobId")) {
                r.setJobId(String.valueOf(extra.get("jobId")));
            }
            if (extra.containsKey("location")) {
                r.setLocation(String.valueOf(extra.get("location")));
            }
            if (extra.containsKey("retentionUntil")) {
                r.setRetentionUntil((LocalDate) extra.get("retentionUntil"));
            }
        }

        repository.save(r);
    }
}
