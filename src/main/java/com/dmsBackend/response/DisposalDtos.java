package com.dmsBackend.response;

import java.util.List;

/** Request / response shapes. All dates are sent as text "yyyy-MM-dd HH:mm:ss". */
public final class DisposalDtos {

    private DisposalDtos() {
    }

    public record RuleRequest(Integer categoryId, Integer branchId, Integer departmentId,
                              Integer retainYears, Integer retainMonths, String description) {
    }

    public record RuleView(Integer id, Integer categoryId, String categoryName,
                           Integer branchId, String branchName,
                           Integer departmentId, String departmentName,
                           Integer retainYears, Integer retainMonths,
                           String description, Boolean active, String createdOn) {
    }

    public record StatusRequest(Boolean active) {
    }

    public record ReasonRequest(String reason) {
    }

    public record BulkRequest(List<Integer> ids, String reason) {
    }

    public record BulkSkip(Integer id, String message) {
    }

    public record BulkResult(int done, List<BulkSkip> skipped) {
    }

    /** legalHold / holdId / holdCase / holdReason come from the existing legal hold table. */
    public record DisposalView(Integer id, Integer documentId, String fileNo, String title,
                               String categoryName, String branchName, String departmentName,
                               Integer retainYears, Integer retainMonths,
                               String baseDate, String eligibleOn,
                               String status, Boolean legalHold, Long holdId, String holdCase, String holdReason,
                               String decisionBy, String decisionOn, String decisionReason,
                               Integer filesTotal, Integer filesRemoved, Integer filesMissing,
                               Integer tapeFiles, String tapeNote,
                               String purgeOn, String purgedOn) {
    }

    public record HoldView(Long holdId, Integer documentId, String fileNo, String title,
                           String categoryName, String branchName,
                           String caseReference, String reason, String placedOn,
                           String disposalStatus) {
    }

    public record DocLookup(Integer id, String fileNo, String title, String subject,
                            String categoryName, String branchName, String departmentName,
                            String approvalStatus, String createdOn,
                            String disposalStatus, Boolean legalHold) {
    }

    public record TimelineEvent(String stage, String activity, String formName, String by,
                                String at, String status) {
    }

    public record Timeline(DocLookup document, DisposalView disposal, List<TimelineEvent> events) {
    }
}