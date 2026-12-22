package com.dmsBackend.controller;

import com.dmsBackend.exception.DisposalException;
import com.dmsBackend.response.DisposalDtos;
import com.dmsBackend.response.DisposalDtos.*;   // 🆕 was com.dmsBackend.disposal.DisposalDtos.*
import com.dmsBackend.service.DisposalService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;   // 🆕
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;   // 🆕
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/Disposal")
@RequiredArgsConstructor
public class DisposalController {

    private static final int MAX_BULK = 200;

    private final DisposalService service;

    // ---------- rules (System Admin) ----------
    @GetMapping("/rules")
    public List<DisposalDtos.RuleView> rules() {
        return service.listRules();
    }

    @PostMapping("/rules")
    public DisposalDtos.RuleView createRule(@RequestBody DisposalDtos.RuleRequest req) {
        return service.createRule(req);
    }

    @PutMapping("/rules/{id}")
    public DisposalDtos.RuleView updateRule(@PathVariable Integer id, @RequestBody RuleRequest req) {
        return service.updateRule(id, req);
    }

    @PatchMapping("/rules/{id}/status")
    public DisposalDtos.RuleView ruleStatus(@PathVariable Integer id, @RequestBody StatusRequest req) {
        return service.setRuleActive(id, Boolean.TRUE.equals(req.active()));
    }

    // ---------- queue ----------
    @PostMapping("/scan")
    public Map<String, Object> scan() {
        return Map.of("added", service.scanNow());
    }

    /** view = ELIGIBLE | KEPT | DISPOSED */
    @GetMapping("/queue")
    public List<DisposalDtos.DisposalView> queue(@RequestParam(defaultValue = "ELIGIBLE") String view) {
        return service.queue(view);
    }

    /** active legal holds (placed / released with your own /api/legal-holds API) */
    @GetMapping("/holds")
    public List<DisposalDtos.HoldView> holds() {
        return service.holds();
    }

    @GetMapping("/certificate")
    public List<DisposalDtos.DisposalView> certificate(@RequestParam(required = false) String from,
                                                       @RequestParam(required = false) String to) {
        return service.certificate(from, to);
    }

    // ---------- decisions (all PATCH = status change) ----------
    @PatchMapping("/{id}/dispose")
    public DisposalDtos.DisposalView dispose(@PathVariable Integer id, @RequestBody DisposalDtos.ReasonRequest req,
                                             HttpServletRequest request) {
        return service.dispose(id, req.reason(), request);
    }

    /** Dispose many at once. Every document is checked and logged on its own; blocked ones are listed in "skipped". */
    @PostMapping("/dispose-bulk")
    public DisposalDtos.BulkResult disposeBulk(@RequestBody DisposalDtos.BulkRequest req, HttpServletRequest request) {
        if (req.ids() == null || req.ids().isEmpty()) {
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Select at least one document.");
        }
        if (req.ids().size() > MAX_BULK) {
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Select at most " + MAX_BULK + " documents at a time.");
        }
        List<DisposalDtos.BulkSkip> skipped = new ArrayList<>();
        int done = 0;
        for (Integer id : req.ids()) {
            try {
                service.dispose(id, req.reason(), request);   // each call is its own transaction
                done++;
            } catch (DisposalException ex) {
                if (ex.getStatus() == HttpStatus.FORBIDDEN || ex.getStatus() == HttpStatus.BAD_REQUEST) throw ex;
                skipped.add(new DisposalDtos.BulkSkip(id, ex.getMessage()));
            } catch (Exception ex) {
                skipped.add(new DisposalDtos.BulkSkip(id, String.valueOf(ex.getMessage())));
            }
        }
        return new BulkResult(done, skipped);
    }

    @PatchMapping("/{id}/reject")
    public DisposalDtos.DisposalView reject(@PathVariable Integer id, @RequestBody DisposalDtos.ReasonRequest req,
                                            HttpServletRequest request) {
        return service.reject(id, req.reason(), request);
    }

    @PatchMapping("/{id}/reopen")
    public DisposalDtos.DisposalView reopen(@PathVariable Integer id, HttpServletRequest request) {
        return service.reopen(id, request);
    }

    @PatchMapping("/{id}/undo")
    public DisposalDtos.DisposalView undo(@PathVariable Integer id, HttpServletRequest request) {
        return service.undo(id, request);
    }

    @PatchMapping("/{id}/purge")
    public DisposalDtos.DisposalView purge(@PathVariable Integer id, @RequestBody ReasonRequest req,
                                           HttpServletRequest request) {
        return service.purgeNow(id, req.reason(), request);
    }

    // ---------- lookup + lifecycle timeline (all roles) ----------
    @GetMapping("/lookup")
    public List<DisposalDtos.DocLookup> lookup(@RequestParam String q) {
        return service.lookup(q);
    }

    /** 🆕 All documents the user may see (paged). q empty = all. */
    @GetMapping("/documents")
    public Map<String, Object> documents(@RequestParam(defaultValue = "") String q,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "10") int size) {
        Page<Map<String, Object>> p = service.documents(q, page, size);
        Map<String, Object> out = new HashMap<>();
        out.put("content", p.getContent());
        out.put("total", p.getTotalElements());
        out.put("page", p.getNumber());
        out.put("size", p.getSize());
        return out;
    }

    /** 🆕 Where the document is now (storage / tape / trash / bin), its files, legal hold and retention clock. */
    @GetMapping("/location/{documentId}")
    public Map<String, Object> location(@PathVariable Integer documentId) {
        return service.location(documentId);
    }

    @GetMapping("/timeline/{documentId}")
    public DisposalDtos.Timeline timeline(@PathVariable Integer documentId) {
        return service.timeline(documentId);
    }

    // ---------- errors: always answer {"message": "..."} ----------
    @ExceptionHandler(DisposalException.class)
    public ResponseEntity<Map<String, String>> handle(DisposalException ex) {
        return ResponseEntity.status(ex.getStatus()).body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBad(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", String.valueOf(ex.getMessage())));
    }
}
