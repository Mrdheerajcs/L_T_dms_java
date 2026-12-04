package com.dmsBackend.controller;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.DocumentDetailsRepository;
import com.dmsBackend.response.*;
import com.dmsBackend.service.*;
import com.dmsBackend.utils.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Owner's documentation notice board.
 *
 *   GET  /api/manuals                      any logged-in user : list published manuals
 *   GET  /api/manuals/files/{detailId}     any logged-in user : open (view) or download one file
 *   POST /api/manuals/{headerId}/publish   admin only       : publish a document to operators
 *   POST /api/manuals/{headerId}/unpublish admin only       : withdraw it
 */
@RestController
@Slf4j
@RequestMapping("/manuals")
public class OperatorManualController {

    @Autowired
    private OperatorManualService operatorManualService;

    @Autowired
    private DocumentDetailsRepository documentDetailsRepository;

    @Autowired
    private FileEncryptionUtil fileEncryptionUtil;

    @Autowired
    private DocumentActivityReportService documentActivityReportService;

    @Autowired
    private AuditLogUtil auditLogUtil;

    @Autowired
    private CurrentUser currentUser;

    // Role names come from application.properties (same place as the other dms.roles.*)
    @Value("${dms.roles.system-admin}")
    private String adminRole;

    // false = everyone except admin can only VIEW; true = they can also download
    @Value("${dms.manuals.download-allowed:false}")
    private boolean downloadAllowed;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    // ------------------------------------------------------------------
    // Any logged-in user: list
    // ------------------------------------------------------------------
    @GetMapping
    public ResponseEntity<List<OperatorManualResponse>> listManuals() {
        currentUser.getCurrentEmployeeOrThrow();   // any logged-in user
        return ResponseEntity.ok(operatorManualService.listPublishedManuals());
    }

    // ------------------------------------------------------------------
    // Any logged-in user: open one file
    // ------------------------------------------------------------------
    @GetMapping("/files/{detailId}")
    public ResponseEntity<?> openFile(@PathVariable Integer detailId,
                                      @RequestParam(defaultValue = "view") String action,
                                      HttpServletRequest request) {

        Employee emp = currentUser.getCurrentEmployeeOrThrow();   // any logged-in user
        boolean download = "download".equalsIgnoreCase(action);
        boolean isAdmin = isRole(emp, adminRole);

        if (download && !downloadAllowed && !isAdmin) {
            return message(HttpStatus.FORBIDDEN, "Download is not enabled. You can view this manual online.");
        }

        DocumentDetails detail = documentDetailsRepository.findById(detailId).orElse(null);
        if (detail == null) {
            return message(HttpStatus.NOT_FOUND, "Manual file not found.");
        }

        DocumentHeader header = detail.getDocumentHeader();

        // The rule that protects the owner's documents:
        // only files of a PUBLISHED manual that are APPROVED (and not trashed) can be opened here.
        boolean allowed = header != null
                && Boolean.TRUE.equals(header.getOperatorManual())
                && detail.getStatus() == DocApprovalStatus.APPROVED
                && !Boolean.TRUE.equals(detail.getIsDeleted());
        if (!allowed) {
            return message(HttpStatus.NOT_FOUND, "This manual is not available.");
        }

        Path file = Paths.get(documentStoragePath, detail.getPath());
        if (!Files.exists(file)) {
            if (Boolean.TRUE.equals(detail.getArchive()) && !Boolean.TRUE.equals(detail.getRestored())) {
                return message(HttpStatus.CONFLICT,
                        "This manual is archived. Please ask the administrator to restore it.");
            }
            return message(HttpStatus.NOT_FOUND, "Manual file is missing on the server.");
        }

        InputStream raw = null;
        try {
            raw = Files.newInputStream(file);
            InputStream plain = fileEncryptionUtil.decrypt(raw);   // files are stored encrypted

            String mime = Files.probeContentType(file);
            if (mime == null) mime = "application/octet-stream";

            logAccess(emp, header, detail, download, request);

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(mime))
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            (download ? "attachment" : "inline") + "; filename=\"" + detail.getDocName() + "\"")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .body(new InputStreamResource(plain));

        } catch (Exception e) {
            if (raw != null) {
                try { raw.close(); } catch (IOException ignored) { }
            }
            log.error("FAILED → Open manual file | detailId={} reason={}", detailId, e.getMessage(), e);
            return message(HttpStatus.INTERNAL_SERVER_ERROR, "Could not open the manual file.");
        }
    }

    // ------------------------------------------------------------------
    // Admin only: publish / unpublish
    // ------------------------------------------------------------------
    @PostMapping("/{headerId}/publish")
    public ResponseEntity<OperatorManualResponse> publish(@PathVariable Integer headerId,
                                                          HttpServletRequest request) {
        requireRole(adminRole);
        return ResponseEntity.ok(operatorManualService.publish(headerId, request));
    }

    @PostMapping("/{headerId}/unpublish")
    public ResponseEntity<?> unpublish(@PathVariable Integer headerId, HttpServletRequest request) {
        requireRole(adminRole);
        operatorManualService.unpublish(headerId, request);
        return ResponseEntity.ok(Map.of("unpublished", true));
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------
    private Employee requireRole(String... allowedRoles) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        for (String allowed : allowedRoles) {
            if (isRole(emp, allowed)) {
                return emp;
            }
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to operator manuals.");
    }

    private boolean isRole(Employee emp, String roleName) {
        return emp.getRole() != null
                && emp.getRole().getRole() != null
                && emp.getRole().getRole().equalsIgnoreCase(roleName);
    }

    private ResponseEntity<Map<String, String>> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(Map.of("message", text));
    }

    /** Same two audit trails the normal download endpoint writes (View / Download). */
    private void logAccess(Employee emp, DocumentHeader header, DocumentDetails detail,
                           boolean download, HttpServletRequest request) {
        try {
            String activity = download ? "Download" : "View";

            Map<String, Object> reportInfo = new HashMap<>();
            reportInfo.put("version", Objects.toString(detail.getVersion(), ""));
            reportInfo.put("fileSize", Objects.toString(detail.getFileSizeHuman(), ""));
            documentActivityReportService.logAction(
                    header, detail,
                    download ? ActionTypeForReport.DOWNLOAD : ActionTypeForReport.VIEW,
                    "SUCCESS", emp, request, reportInfo);

            DocumentDetailsResponse file = new DocumentDetailsResponse();
            file.setId(detail.getId());
            file.setDocName(detail.getDocName());

            Map<String, Object> auditInfo = new HashMap<>();
            auditInfo.put("action", activity);
            auditInfo.put("source", "OperatorManual");
            auditInfo.put("version", Objects.toString(detail.getVersion(), ""));
            auditInfo.put("fileSizeHuman", Objects.toString(detail.getFileSizeHuman(), ""));
            auditLogUtil.logDocumentAction(
                    emp, "OperatorManual", activity, "Success",
                    header.getId(), List.of(file), auditInfo, request);
        } catch (Exception e) {
            log.warn("Manual access audit failed (non-fatal) | detailId={} reason={}", detail.getId(), e.getMessage());
        }
    }
}
