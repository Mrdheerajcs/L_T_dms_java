package com.dmsBackend.controller;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.response.ApiResponse; // Import from response package
import com.dmsBackend.response.DocumentShareRequest;
import com.dmsBackend.response.BulkShareRequest;
import com.dmsBackend.response.DocumentShareResponse;
import com.dmsBackend.response.ShareRevokeRequest;
import com.dmsBackend.response.MessageResponse;
import com.dmsBackend.service.DocumentShareService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/document-share")
@CrossOrigin(origins = "*")
public class DocumentShareController {

    @Autowired
    private DocumentShareService documentShareService;

    /**
     * Share a document with employees in the same department
     */
    @PostMapping("/share")
    public ResponseEntity<ApiResponse<DocumentShareResponse>> shareDocument(
            @RequestBody DocumentShareRequest request,
            HttpServletRequest httpRequest) {

        ApiResponse<DocumentShareResponse> response = documentShareService.shareDocument(request, httpRequest);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    /**
     * Bulk share multiple documents with employees in the same department
     */
    @PostMapping("/bulk-share")
    public ResponseEntity<ApiResponse<DocumentShareResponse>> bulkShareDocuments(
            @RequestBody BulkShareRequest request,
            HttpServletRequest httpRequest) {

        ApiResponse<DocumentShareResponse> response = documentShareService.bulkShareDocuments(request, httpRequest);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    /**
     * Get all documents shared with current user
     */
    @GetMapping("/shared-with-me")
    public ResponseEntity<List<DocumentShareResponse.ShareInfoResponse>> getSharedDocuments() {
        List<DocumentShareResponse.ShareInfoResponse> sharedDocuments =
                documentShareService.getDocumentsSharedWithCurrentUser();
        return ResponseEntity.ok(sharedDocuments);
    }

    /**
     * Get all documents shared by current user
     */
    @GetMapping("/shared-by-me")
    public ResponseEntity<List<DocumentShareResponse.ShareInfoResponse>> getDocumentsSharedByMe() {
        List<DocumentShareResponse.ShareInfoResponse> sharedDocuments = documentShareService.getDocumentsSharedByCurrentUser();
        return ResponseEntity.ok(sharedDocuments);
    }

    /**
     * Get shares for a specific document
     */
    @GetMapping("/document/{documentHeaderId}/shares")
    public ResponseEntity<List<DocumentShareResponse.ShareInfoResponse>> getDocumentShares(
            @PathVariable Integer documentHeaderId) {

        List<DocumentShareResponse.ShareInfoResponse> shares = documentShareService.getSharesForDocument(documentHeaderId);
        return ResponseEntity.ok(shares);
    }

    /**
     * Revoke a document share
     */
    @PostMapping("/revoke")
    public ResponseEntity<ApiResponse<MessageResponse>> revokeShare(
            @RequestBody ShareRevokeRequest request,
            HttpServletRequest httpRequest) {

        ApiResponse<MessageResponse> response = documentShareService.revokeShare(request, httpRequest);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    /**
     * Check if document is shared with current user
     */
    @GetMapping("/check/{documentId}")
    public ResponseEntity<Boolean> checkDocumentShare(@PathVariable Integer documentId) {
        boolean isShared = documentShareService.isDocumentSharedWithUser(documentId);
        return ResponseEntity.ok(isShared);
    }

    /**
     * Get employees in same department for sharing
     */
    @GetMapping("/same-department-employees")
    public ResponseEntity<List<Employee>> getSameDepartmentEmployees() {
        List<Employee> employees = documentShareService.getSameDepartmentEmployees();
        return ResponseEntity.ok(employees);
    }

    /**
     * Get shared document headers for current user
     */
    @GetMapping("/shared-headers")
    public ResponseEntity<List<DocumentHeader>> getSharedDocumentHeaders() {
        List<DocumentHeader> sharedHeaders = documentShareService.getSharedDocumentHeadersForCurrentUser();
        return ResponseEntity.ok(sharedHeaders);
    }

    /**
     * Check if a document has any shares
     */
    @GetMapping("/document/{documentHeaderId}/has-shares")
    public ResponseEntity<Boolean> hasDocumentShares(@PathVariable Integer documentHeaderId) {
        boolean hasShares = documentShareService.hasDocumentShares(documentHeaderId);
        return ResponseEntity.ok(hasShares);
    }

    /**
     * Get share count for a document
     */
    @GetMapping("/document/{documentHeaderId}/share-count")
    public ResponseEntity<Integer> getShareCountForDocument(@PathVariable Integer documentHeaderId) {
        int shareCount = documentShareService.getShareCountForDocument(documentHeaderId);
        return ResponseEntity.ok(shareCount);
    }

    /**
     * Clean up expired shares (admin endpoint - can be scheduled)
     */
    @PostMapping("/cleanup-expired")
    public ResponseEntity<String> cleanupExpiredShares() {
        documentShareService.cleanupExpiredShares();
        return ResponseEntity.ok("Expired shares cleanup completed");
    }
}