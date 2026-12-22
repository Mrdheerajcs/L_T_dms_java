package com.dmsBackend.service;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.DisposalException;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.DisposalDtos;
import com.dmsBackend.response.DisposalDtos.*;
import com.dmsBackend.response.DocumentDetailsResponse;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

@Service
@Slf4j
public class DisposalService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static final String WAITING = "WAITING";
    public static final String ELIGIBLE = "ELIGIBLE";
    public static final String REJECTED = "REJECTED";
    public static final String DISPOSED = "DISPOSED";

    @Autowired private DisposalRuleRepository ruleRepo;
    @Autowired private DocumentDisposalRepository disposalRepo;
    @Autowired private DocumentDisposalFileRepository fileRepo;
    @Autowired private DisposalHeaderRepository headerRepo;
    @Autowired private DisposalHoldRepository holdQueries;
    @Autowired private DocumentLegalHoldRepository legalHoldRepository;
    @Autowired private DocumentDetailsRepository detailsRepo;
    @Autowired private CategoryMasterRepository categoryRepo;
    @Autowired private BranchMasterRepository branchRepo;
    @Autowired private DepartmentMasterRepository deptRepo;
    @Autowired private EmployeeRepository employeeRepo;
    @Autowired @Lazy private CurrentUser currentUser;
    @Autowired private AuditLogUtil auditLogUtil;
    @Autowired private DocumentsAuditLogService auditLogService;

    @Value("${document.storage.path}") private String documentStoragePath;
    @Value("${document.archive.path}") private String documentArchivePath;
    @Value("${disposal.bin.path:}") private String binPathProperty;
    @Value("${disposal.grace.days:30}") private int graceDays;
    @Value("${dms.roles.system-admin}") private String systemAdminRole;
    @Value("${dms.roles.branch-admin}") private String branchAdminRole;
    @Value("${dms.roles.department-admin}") private String departmentAdminRole;

    // =====================================================================
    // roles
    // =====================================================================
    private enum Who {SYSTEM, BRANCH, DEPT, USER}

    private Who whoIs(Employee e) {
        String role = (e.getRole() != null) ? e.getRole().getRole() : null;
        if (role != null && role.equalsIgnoreCase(systemAdminRole)) return Who.SYSTEM;
        if (role != null && role.equalsIgnoreCase(branchAdminRole)) return Who.BRANCH;
        if (role != null && role.equalsIgnoreCase(departmentAdminRole)) return Who.DEPT;
        return Who.USER;
    }
    private Integer branchOf(Employee e) { return e.getBranch() != null ? e.getBranch().getId() : null; }
    private Integer deptOf(Employee e) { return e.getDepartment() != null ? e.getDepartment().getId() : null; }

    private Employee requireSystem() {
        Employee e = currentUser.getCurrentEmployeeOrThrow();
        if (whoIs(e) != Who.SYSTEM)
            throw new DisposalException(HttpStatus.FORBIDDEN, "Only the System Admin can do this.");
        return e;
    }
    private Employee requireSystemOrBranch() {
        Employee e = currentUser.getCurrentEmployeeOrThrow();
        Who w = whoIs(e);
        if (w != Who.SYSTEM && w != Who.BRANCH)
            throw new DisposalException(HttpStatus.FORBIDDEN, "You are not allowed to do this.");
        return e;
    }

    // =====================================================================
    // rules
    // =====================================================================
    @Transactional(readOnly = true)
    public List<RuleView> listRules() {
        requireSystem();
        List<RuleView> out = new ArrayList<>();
        for (DisposalRule r : ruleRepo.findAllByOrderByIdDesc()) out.add(toView(r));
        return out;
    }

    @Transactional
    public RuleView createRule(RuleRequest req) {
        Employee emp = requireSystem();
        validateRule(req, null);
        DisposalRule r = new DisposalRule();
        applyRule(r, req);
        r.setActive(true);
        r.setCreatedBy(emp.getEmail());
        r.setCreatedOn(LocalDateTime.now());
        r.setUpdatedOn(LocalDateTime.now());
        return toView(ruleRepo.save(r));
    }

    @Transactional
    public RuleView updateRule(Integer id, RuleRequest req) {
        requireSystem();
        DisposalRule r = ruleRepo.findById(id)
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Rule not found."));
        validateRule(req, id);
        applyRule(r, req);
        r.setUpdatedOn(LocalDateTime.now());
        return toView(ruleRepo.save(r));
    }

    @Transactional
    public RuleView setRuleActive(Integer id, boolean active) {
        requireSystem();
        DisposalRule r = ruleRepo.findById(id)
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Rule not found."));
        if (active) {
            RuleRequest same = new RuleRequest(r.getCategoryId(), r.getBranchId(), r.getDepartmentId(),
                    r.getRetainYears(), r.getRetainMonths(), r.getDescription());
            validateRule(same, id);
        }
        r.setActive(active);
        r.setUpdatedOn(LocalDateTime.now());
        return toView(ruleRepo.save(r));
    }

    private int monthsOf(RuleRequest req) {
        if (req.retainMonths() != null && req.retainMonths() > 0) return req.retainMonths();
        if (req.retainYears() != null && req.retainYears() > 0) return req.retainYears() * 12;
        return 0;
    }

    private void validateRule(RuleRequest req, Integer excludeId) {
        if (req == null || req.categoryId() == null)
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Please choose a category.");
        if (!categoryRepo.existsById(req.categoryId()))
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Category not found.");

        int months = monthsOf(req);
        if (months < 1 || months > 1200)
            throw new DisposalException(HttpStatus.BAD_REQUEST,
                    "Keep period must be between 1 month and 100 years (1200 months).");

        if (req.branchId() != null && !branchRepo.existsById(req.branchId()))
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Branch not found.");
        if (req.departmentId() != null && !deptRepo.existsById(req.departmentId()))
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Department not found.");

        for (DisposalRule other : ruleRepo.findByActiveTrue()) {
            if (excludeId != null && excludeId.equals(other.getId())) continue;
            if (Objects.equals(other.getCategoryId(), req.categoryId())
                    && Objects.equals(other.getBranchId(), req.branchId())
                    && Objects.equals(other.getDepartmentId(), req.departmentId())) {
                throw new DisposalException(HttpStatus.CONFLICT,
                        "An active rule already exists for this category, branch and department.");
            }
        }
    }

    private void applyRule(DisposalRule r, RuleRequest req) {
        r.setCategoryId(req.categoryId());
        r.setBranchId(req.branchId());         // null = All Branches
        r.setDepartmentId(req.departmentId()); // null = All Departments
        int months = monthsOf(req);
        r.setRetainMonths(months);
        r.setRetainYears(Math.max(1, (months + 11) / 12)); // backward compat
        String d = req.description();
        r.setDescription(d == null || d.isBlank() ? null : d.trim());
    }

    private RuleView toView(DisposalRule r) {
        String cat = categoryRepo.findById(r.getCategoryId()).map(CategoryMaster::getName).orElse("Unknown");
        String br = r.getBranchId() == null ? "All Branches"
                : branchRepo.findById(r.getBranchId()).map(BranchMaster::getName).orElse("Unknown");
        String dp = r.getDepartmentId() == null ? "All Departments"
                : deptRepo.findById(r.getDepartmentId()).map(DepartmentMaster::getName).orElse("Unknown");
        return new RuleView(r.getId(), r.getCategoryId(), cat, r.getBranchId(), br,
                r.getDepartmentId(), dp, r.getRetainYears(), r.getRetainMonths(),
                r.getDescription(), r.getActive(), fmt(r.getCreatedOn()));
    }

    // =====================================================================
    // scan
    // =====================================================================
    @Transactional
    public int scanNow() {
        requireSystem();
        return scan();
    }

    @Transactional
    public int scan() {
        LocalDateTime now = LocalDateTime.now();
        List<DisposalRule> rules = new ArrayList<>(ruleRepo.findByActiveTrue());
        rules.sort((a, b) -> specificity(b) - specificity(a));

        int added = 0;
        for (DisposalRule rule : rules) {
            int months = rule.getRetainMonths() != null && rule.getRetainMonths() > 0
                    ? rule.getRetainMonths()
                    : (rule.getRetainYears() != null ? rule.getRetainYears() * 12 : 12);
            LocalDateTime cutoff = now.minusMonths(months);

            // null branch/department => repository ignores that filter (All Branches/Departments)
            List<Object[]> due = headerRepo.findDueHeaders(rule.getCategoryId(), rule.getBranchId(),
                    rule.getDepartmentId(), Timestamp.valueOf(cutoff));

            for (Object[] row : due) {
                Integer headerId = ((Number) row[0]).intValue();
                LocalDateTime base = toLocal(row[1]);
                if (base == null) continue;

                DocumentDisposal dd = disposalRepo.findByDocumentHeaderId(headerId).orElse(null);
                if (dd != null && !WAITING.equals(dd.getStatus())) continue;

                DocumentHeader h = headerRepo.findById(headerId).orElse(null);
                if (h == null) continue;
                if (dd == null) dd = snapshot(h);

                dd.setRuleId(rule.getId());
                dd.setRetainYears(rule.getRetainYears());
                dd.setBaseDate(base);
                dd.setEligibleOn(base.plusMonths(months));
                dd.setStatus(ELIGIBLE);
                disposalRepo.save(dd);
                added++;
            }
        }
        log.info("Disposal scan finished. {} document(s) moved to the disposal queue.", added);
        return added;
    }

    private int specificity(DisposalRule r) {
        return (r.getBranchId() != null ? 1 : 0) + (r.getDepartmentId() != null ? 1 : 0);
    }

    private LocalDateTime toLocal(Object o) {
        if (o instanceof Timestamp t) return t.toLocalDateTime();
        if (o instanceof LocalDateTime l) return l;
        if (o instanceof java.util.Date d) return new Timestamp(d.getTime()).toLocalDateTime();
        return null;
    }

    private DocumentDisposal snapshot(DocumentHeader h) {
        DocumentDisposal dd = new DocumentDisposal();
        dd.setDocumentHeaderId(h.getId());
        dd.setFileNo(h.getFileNo());
        dd.setTitle(h.getTitle());
        if (h.getCategoryMaster() != null) {
            dd.setCategoryId(h.getCategoryMaster().getId());
            dd.setCategoryName(h.getCategoryMaster().getName());
        }
        if (h.getBranchMaster() != null) {
            dd.setBranchId(h.getBranchMaster().getId());
            dd.setBranchName(h.getBranchMaster().getName());
        }
        if (h.getDepartmentMaster() != null)
            dd.setDepartmentName(h.getDepartmentMaster().getName());
        dd.setStatus(WAITING);
        dd.setCreatedOn(LocalDateTime.now());
        return dd;
    }

    // =====================================================================
    // legal hold
    // =====================================================================
    private Map<Integer, Object[]> activeHolds() {
        Map<Integer, Object[]> map = new HashMap<>();
        for (Object[] row : holdQueries.findRowsByStatus(LegalHoldStatus.ACTIVE)) {
            map.put(((Number) row[0]).intValue(), row);
        }
        return map;
    }
    private boolean isHeld(Integer headerId) {
        return legalHoldRepository.existsByDocumentHeaderIdAndStatus(headerId, LegalHoldStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    public List<HoldView> holds() {
        Employee emp = requireSystemOrBranch();
        List<HoldView> out = new ArrayList<>();
        for (Object[] row : holdQueries.findRowsByStatus(LegalHoldStatus.ACTIVE)) {
            Integer headerId = ((Number) row[0]).intValue();
            DocumentHeader h = headerRepo.findById(headerId).orElse(null);
            if (h == null) continue;
            Integer hb = h.getBranchMaster() != null ? h.getBranchMaster().getId() : null;
            if (whoIs(emp) == Who.BRANCH && !Objects.equals(hb, branchOf(emp))) continue;
            DocumentDisposal dd = disposalRepo.findByDocumentHeaderId(headerId).orElse(null);
            out.add(new HoldView(((Number) row[1]).longValue(), headerId, h.getFileNo(), h.getTitle(),
                    h.getCategoryMaster() != null ? h.getCategoryMaster().getName() : null,
                    h.getBranchMaster() != null ? h.getBranchMaster().getName() : null,
                    (String) row[2], (String) row[3], fmt(toLocal(row[4])),
                    dd != null ? dd.getStatus() : null));
        }
        out.sort((a, b) -> String.valueOf(b.placedOn()).compareTo(String.valueOf(a.placedOn())));
        return out;
    }

    // =====================================================================
    // queue / lists
    // =====================================================================
    @Transactional(readOnly = true)
    public List<DisposalView> queue(String view) {
        Employee emp = requireSystemOrBranch();
        String v = view == null ? ELIGIBLE : view.toUpperCase();
        List<DocumentDisposal> rows;
        switch (v) {
            case "KEPT" -> rows = disposalRepo.findByStatusOrderByDecisionOnDesc(REJECTED);
            case "DISPOSED" -> rows = disposalRepo.findByStatusOrderByDecisionOnDesc(DISPOSED);
            default -> rows = disposalRepo.findByStatusOrderByEligibleOnAsc(ELIGIBLE);
        }
        Map<Integer, Object[]> holds = activeHolds();
        return rows.stream()
                .filter(r -> whoIs(emp) != Who.BRANCH || Objects.equals(r.getBranchId(), branchOf(emp)))
                .map(r -> toView(r, holds))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DisposalView> certificate(String from, String to) {
        Employee emp = requireSystemOrBranch();
        LocalDateTime f = (from == null || from.isBlank())
                ? LocalDateTime.of(2000, 1, 1, 0, 0) : LocalDate.parse(from).atStartOfDay();
        LocalDateTime t = (to == null || to.isBlank())
                ? LocalDateTime.now().plusDays(1) : LocalDate.parse(to).plusDays(1).atStartOfDay();
        Map<Integer, Object[]> holds = activeHolds();
        return disposalRepo.findByStatusAndDecisionOnBetweenOrderByDecisionOnDesc(DISPOSED, f, t).stream()
                .filter(r -> whoIs(emp) != Who.BRANCH || Objects.equals(r.getBranchId(), branchOf(emp)))
                .map(r -> toView(r, holds))
                .toList();
    }

    // =====================================================================
    // decisions
    // =====================================================================
    @Transactional
    public DisposalView reject(Integer id, String reason, HttpServletRequest request) {
        Employee emp = requireSystem();
        DocumentDisposal dd = load(id);
        if (!ELIGIBLE.equals(dd.getStatus()))
            throw new DisposalException(HttpStatus.CONFLICT, "Only documents that are ready for disposal can be kept.");
        dd.setStatus(REJECTED);
        stampDecision(dd, emp, reason);
        disposalRepo.save(dd);
        audit(emp, dd, "Disposal Rejected", "Success", reason, request, null);
        return toView(dd, activeHolds());
    }

    @Transactional
    public DisposalView reopen(Integer id, HttpServletRequest request) {
        Employee emp = requireSystem();
        DocumentDisposal dd = load(id);
        if (!REJECTED.equals(dd.getStatus()))
            throw new DisposalException(HttpStatus.CONFLICT, "Only kept documents can be sent back to the queue.");
        dd.setStatus(ELIGIBLE);
        clearDecision(dd);
        disposalRepo.save(dd);
        audit(emp, dd, "Disposal Reopened", "Success", null, request, null);
        return toView(dd, activeHolds());
    }

    @Transactional
    public DisposalView dispose(Integer id, String reason, HttpServletRequest request) {
        Employee emp = requireSystem();
        if (reason == null || reason.trim().length() < 3)
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Please write the reason for disposal.");
        DocumentDisposal dd = load(id);
        if (!ELIGIBLE.equals(dd.getStatus()))
            throw new DisposalException(HttpStatus.CONFLICT, "Only documents that are ready for disposal can be disposed.");
        if (isHeld(dd.getDocumentHeaderId()))
            throw new DisposalException(HttpStatus.CONFLICT, "On legal hold. Release the hold first.");
        DocumentHeader h = headerRepo.findById(dd.getDocumentHeaderId())
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Document not found."));
        if (Boolean.TRUE.equals(h.getCheckedOut()))
            throw new DisposalException(HttpStatus.CONFLICT, "Checked out. Check it in first.");

        List<DocumentDetails> details = h.getDocumentDetails() == null
                ? List.of() : new ArrayList<>(h.getDocumentDetails());

        List<Path[]> moves = new ArrayList<>();
        List<DocumentDisposalFile> fileRows = new ArrayList<>();
        int removed = 0, missing = 0, tape = 0;
        StringBuilder tapeNote = new StringBuilder();

        try {
            for (DocumentDetails d : details) {
                DocumentDisposalFile main = newFileRow(dd.getId(), d, "MAIN", d.getPath());
                String binRel = moveToBin(documentStoragePath, d.getPath(), "main", dd.getId(), moves);
                main.setBinPath(binRel);
                fileRows.add(main);
                boolean moved = binRel != null;   // 🆕 a file counts as moved from storage OR archive

                Set<String> rels = new LinkedHashSet<>();
                if (d.getArchivedPath() != null) rels.add(d.getArchivedPath());
                if (d.getPath() != null) rels.add(d.getPath());
                for (String rel : rels) {
                    String b = moveToBin(documentArchivePath, rel, "archive", dd.getId(), moves);
                    if (b != null) {
                        moved = true;   // 🆕
                        DocumentDisposalFile a = newFileRow(dd.getId(), d, "ARCHIVE", rel);
                        a.setBinPath(b);
                        fileRows.add(a);
                    }
                }
                if (moved) removed++; else missing++;   // 🆕

                boolean onTape = Boolean.TRUE.equals(d.getLtoArchived()) || d.getLtoTapePath() != null;
                if (onTape) {
                    tape++;
                    if (tapeNote.length() < 1800) {
                        tapeNote.append(d.getDocName()).append(" - tape ")
                                .append(d.getLtoTapePath() == null ? "" : d.getLtoTapePath())
                                .append(d.getCartridgeId() == null ? "" : " (cartridge " + d.getCartridgeId() + ")")
                                .append("; ");
                    }
                }
            }

            Timestamp nowTs = new Timestamp(System.currentTimeMillis());
            for (DocumentDetails d : details) {
                d.setArchive(true);
                d.setArchivalStatus(DISPOSED);
                d.setLtoStatus(DISPOSED);
                d.setUpdatedOn(nowTs);
                d.setUpdatedBy(emp.getEmail());
                detailsRepo.save(d);
            }
            fileRepo.saveAll(fileRows);

            dd.setStatus(DISPOSED);
            dd.setFilesTotal(details.size());
            dd.setFilesRemoved(removed);
            dd.setFilesMissing(missing);
            dd.setTapeFiles(tape);
            dd.setTapeNote(tape == 0 ? null : tapeNote.toString());
            dd.setPurgeOn(LocalDateTime.now().plusDays(Math.max(graceDays, 0)));
            dd.setPurgedOn(null);
            stampDecision(dd, emp, reason);
            disposalRepo.save(dd);
        } catch (IOException | RuntimeException ex) {
            revertMoves(moves);
            log.error("Disposal failed for document {}: {}", dd.getDocumentHeaderId(), ex.getMessage(), ex);
            audit(emp, dd, "Disposal Failed", "Failed", ex.getMessage(), request, null);
            throw new DisposalException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Disposal failed, nothing was changed: " + ex.getMessage());
        }

        Map<String, Object> extra = new HashMap<>();
        extra.put("filesTotal", details.size());
        extra.put("filesMovedToBin", removed);
        extra.put("filesMissing", missing);
        if (missing > 0) extra.put("warning", missing + " file(s) were not found on disk");   // 🆕
        extra.put("tapeFiles", tape);
        extra.put("deletedForGoodOn", fmt(dd.getPurgeOn()));
        audit(emp, dd, "Dispose", "Success", reason, request, extra);
        return toView(dd, activeHolds());
    }

    @Transactional
    public DisposalView undo(Integer id, HttpServletRequest request) {
        Employee emp = requireSystem();
        DocumentDisposal dd = load(id);
        if (!DISPOSED.equals(dd.getStatus()) || dd.getPurgedOn() != null)
            throw new DisposalException(HttpStatus.CONFLICT, "Undo is only possible while the files are still in the disposal bin.");
        List<DocumentDisposalFile> rows = fileRepo.findByDisposalId(id);
        Path bin = binRoot();

        for (DocumentDisposalFile r : rows) {
            if (r.getBinPath() == null) continue;
            Path src = safe(bin.toString(), r.getBinPath());
            Path dst = safe(rootOf(r.getKind()), r.getOriginalPath());
            if (!Files.exists(src))
                throw new DisposalException(HttpStatus.CONFLICT, "A file is missing in the disposal bin: " + r.getOriginalPath());
            if (Files.exists(dst))
                throw new DisposalException(HttpStatus.CONFLICT, "A file already exists at the original place: " + r.getOriginalPath());
        }

        List<Path[]> moves = new ArrayList<>();
        try {
            for (DocumentDisposalFile r : rows) {
                if (r.getBinPath() == null) continue;
                Path src = safe(bin.toString(), r.getBinPath());
                Path dst = safe(rootOf(r.getKind()), r.getOriginalPath());
                Files.createDirectories(dst.getParent());
                Files.move(src, dst);
                moves.add(new Path[]{dst, src});
            }
            Timestamp nowTs = new Timestamp(System.currentTimeMillis());
            for (DocumentDisposalFile r : rows) {
                if (!"MAIN".equals(r.getKind())) continue;
                detailsRepo.findById(r.getDetailId()).ifPresent(d -> {
                    d.setArchive(Boolean.TRUE.equals(r.getPrevArchive()));
                    d.setArchivalStatus(r.getPrevArchivalStatus());
                    d.setLtoStatus(r.getPrevLtoStatus());
                    d.setUpdatedOn(nowTs);
                    d.setUpdatedBy(emp.getEmail());
                    detailsRepo.save(d);
                });
            }
            fileRepo.deleteByDisposalId(id);
            dd.setStatus(ELIGIBLE);
            clearDecision(dd);
            dd.setFilesTotal(null);
            dd.setFilesRemoved(null);
            dd.setFilesMissing(null);
            dd.setTapeFiles(null);
            dd.setTapeNote(null);
            dd.setPurgeOn(null);
            disposalRepo.save(dd);
        } catch (IOException | RuntimeException ex) {
            revertMoves(moves);
            throw new DisposalException(HttpStatus.INTERNAL_SERVER_ERROR, "Undo failed, nothing was changed: " + ex.getMessage());
        }
        removeBinFolder(id);
        audit(emp, dd, "Disposal Undone", "Success", null, request, null);
        return toView(dd, activeHolds());
    }

    @Transactional
    public DisposalView purgeNow(Integer id, String reason, HttpServletRequest request) {
        Employee emp = requireSystem();
        if (reason == null || reason.trim().length() < 3)
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Please write the reason.");
        DocumentDisposal dd = load(id);
        if (!DISPOSED.equals(dd.getStatus()) || dd.getPurgedOn() != null)
            throw new DisposalException(HttpStatus.CONFLICT, "These files are not in the disposal bin.");
        try { purgeFiles(dd); }
        catch (IOException ex) {
            throw new DisposalException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not delete the bin files: " + ex.getMessage());
        }
        dd.setPurgedOn(LocalDateTime.now());
        disposalRepo.save(dd);
        audit(emp, dd, "Disposal Purged", "Success", reason, request, null);
        return toView(dd, activeHolds());
    }

    @Transactional
    public int purgeDue() {
        List<DocumentDisposal> due = disposalRepo
                .findByStatusAndPurgedOnIsNullAndPurgeOnLessThanEqual(DISPOSED, LocalDateTime.now());
        int n = 0;
        for (DocumentDisposal dd : due) {
            try {
                purgeFiles(dd);
                dd.setPurgedOn(LocalDateTime.now());
                disposalRepo.save(dd);
                n++;
            } catch (IOException | RuntimeException ex) {
                log.error("Could not purge disposal bin of document {}: {}", dd.getDocumentHeaderId(), ex.getMessage(), ex);
            }
        }
        if (n > 0) log.info("Disposal bin cleaned: {} document(s) deleted for good.", n);
        return n;
    }

    // ---------- file helpers ----------
    private Path binRoot() {
        if (binPathProperty != null && !binPathProperty.isBlank())
            return Paths.get(binPathProperty).toAbsolutePath().normalize();
        Path storage = Paths.get(documentStoragePath).toAbsolutePath().normalize();
        Path parent = storage.getParent() != null ? storage.getParent() : storage;
        return parent.resolve("DMS_Disposal_Bin").normalize();
    }
    private String rootOf(String kind) { return "ARCHIVE".equals(kind) ? documentArchivePath : documentStoragePath; }

    private Path safe(String root, String relative) throws DisposalException {
        if (root == null || root.isBlank() || relative == null || relative.isBlank())
            throw new DisposalException(HttpStatus.INTERNAL_SERVER_ERROR, "Empty path.");
        Path base = Paths.get(root).toAbsolutePath().normalize();
        Path target = Paths.get(root, relative).toAbsolutePath().normalize();
        if (!target.startsWith(base) || target.equals(base))
            throw new DisposalException(HttpStatus.INTERNAL_SERVER_ERROR, "Unsafe path: " + relative);
        return target;
    }

    private String moveToBin(String root, String relative, String folder, Integer disposalId,
                             List<Path[]> moves) throws IOException {
        if (root == null || root.isBlank() || relative == null || relative.isBlank()) return null;
        Path src = safe(root, relative);
        if (!Files.exists(src)) return null;
        String clean = relative.replace("\\", "/");
        while (clean.startsWith("/")) clean = clean.substring(1);
        String binRel = disposalId + "/" + folder + "/" + clean;
        Path dst = safe(binRoot().toString(), binRel);
        Files.createDirectories(dst.getParent());
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        moves.add(new Path[]{dst, src});
        return binRel;
    }

    private void revertMoves(List<Path[]> moves) {
        for (int i = moves.size() - 1; i >= 0; i--) {
            Path now = moves.get(i)[0];
            Path origin = moves.get(i)[1];
            try {
                Files.createDirectories(origin.getParent());
                Files.move(now, origin, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                log.error("Could not move {} back to {}: {}", now, origin, e.getMessage());
            }
        }
    }

    private void purgeFiles(DocumentDisposal dd) throws IOException {
        Path bin = binRoot();
        for (DocumentDisposalFile r : fileRepo.findByDisposalId(dd.getId())) {
            if (r.getBinPath() != null) Files.deleteIfExists(safe(bin.toString(), r.getBinPath()));
        }
        removeBinFolder(dd.getId());
    }

    private void removeBinFolder(Integer disposalId) {
        try {
            Path dir = safe(binRoot().toString(), String.valueOf(disposalId));
            if (!Files.exists(dir)) return;
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        } catch (Exception ex) {
            log.warn("Could not clean bin folder {}: {}", disposalId, ex.getMessage());
        }
    }

    private DocumentDisposalFile newFileRow(Integer disposalId, DocumentDetails d, String kind, String originalPath) {
        DocumentDisposalFile f = new DocumentDisposalFile();
        f.setDisposalId(disposalId);
        f.setDetailId(d.getId());
        f.setKind(kind);
        f.setOriginalPath(originalPath);
        f.setPrevArchive(d.getArchive());
        f.setPrevArchivalStatus(d.getArchivalStatus());
        f.setPrevLtoStatus(d.getLtoStatus());
        return f;
    }

    private void stampDecision(DocumentDisposal dd, Employee emp, String reason) {
        dd.setDecisionBy(emp.getName());
        dd.setDecisionOn(LocalDateTime.now());
        dd.setDecisionReason(reason == null ? null : reason.trim());
    }

    private void clearDecision(DocumentDisposal dd) {
        dd.setDecisionBy(null);
        dd.setDecisionOn(null);
        dd.setDecisionReason(null);
    }

    private DocumentDisposal load(Integer id) {
        return disposalRepo.findById(id)
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Disposal record not found."));
    }

    private void audit(Employee emp, DocumentDisposal dd, String activity, String result,
                       String reason, HttpServletRequest request, Map<String, Object> extra) {
        try {
            // 🆕 convert the files to the response type the audit log expects
            List<DocumentDetailsResponse> files = new ArrayList<>();
            List<String> names = new ArrayList<>();
            DocumentHeader h = headerRepo.findById(dd.getDocumentHeaderId()).orElse(null);
            if (h != null && h.getDocumentDetails() != null) {
                for (DocumentDetails d : h.getDocumentDetails()) {
                    DocumentDetailsResponse f = new DocumentDetailsResponse();
                    f.setId(d.getId());
                    f.setYear(d.getYearMaster() != null ? d.getYearMaster().getName() : null);
                    f.setVersion(d.getVersion());
                    f.setDocName(d.getDocName());
                    files.add(f);
                    names.add(d.getDocName());
                }
            }

            Map<String, Object> json = new HashMap<>();
            json.put("fileNo", dd.getFileNo());
            json.put("title", dd.getTitle());
            json.put("action", activity);
            if (reason != null) json.put("reason", reason);
            if (!names.isEmpty()) json.put("files", names);
            if (extra != null) json.putAll(extra);

            auditLogUtil.logDocumentAction(emp, "Document", activity, result,
                    dd.getDocumentHeaderId(), files.isEmpty() ? null : files, json, request);
        } catch (Exception ex) {
            log.error("Could not write audit log for {} on document {}: {}",
                    activity, dd.getDocumentHeaderId(), ex.getMessage(), ex);
        }
    }
    // =====================================================================
    // lookup + lifecycle timeline
    // =====================================================================
    @Transactional(readOnly = true)
    public List<DocLookup> lookup(String q) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        if (q == null || q.trim().length() < 2)
            throw new DisposalException(HttpStatus.BAD_REQUEST, "Type at least 2 characters.");
        Who w = whoIs(emp);
        Integer branch = w == Who.BRANCH ? branchOf(emp) : null;
        Integer dept = w == Who.DEPT ? deptOf(emp) : null;
        Integer owner = w == Who.USER ? emp.getId() : null;
        if (w == Who.BRANCH && branch == null || w == Who.DEPT && dept == null) return List.of();

        List<DocLookup> out = new ArrayList<>();
        for (DocumentHeader h : headerRepo.lookup(q.trim(), branch, dept, owner, PageRequest.of(0, 30))) {
            out.add(toLookup(h));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> documents(String q, int page, int size) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        Who w = whoIs(emp);
        Integer branch = w == Who.BRANCH ? branchOf(emp) : null;
        Integer dept = w == Who.DEPT ? deptOf(emp) : null;
        Integer owner = w == Who.USER ? emp.getId() : null;
        if (w == Who.BRANCH && branch == null || w == Who.DEPT && dept == null) return Page.empty();

        String term = q == null ? "" : q.trim();
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), 100);
        return headerRepo.browse(term, branch, dept, owner, PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "id")))
                .map(this::toRow);
    }

    private Map<String, Object> toRow(DocumentHeader h) {
        DocLookup l = toLookup(h);
        DocumentDisposal dd = disposalRepo.findByDocumentHeaderId(h.getId()).orElse(null);
        String[] where = docWhere(h, dd);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.id());
        m.put("fileNo", l.fileNo());
        m.put("title", l.title());
        m.put("subject", l.subject());
        m.put("categoryName", l.categoryName());
        m.put("branchName", l.branchName());
        m.put("departmentName", l.departmentName());
        m.put("approvalStatus", l.approvalStatus());
        m.put("createdOn", l.createdOn());
        m.put("disposalStatus", l.disposalStatus());
        m.put("legalHold", l.legalHold());
        m.put("owner", h.getEmployee() != null ? h.getEmployee().getName() : null);
        m.put("filesCount", h.getDocumentDetails() == null ? 0 : h.getDocumentDetails().size());
        m.put("where", where[0]);
        m.put("whereLabel", where[1]);
        m.put("whereDetail", where[2]);
        return m;
    }

    private String[] fileWhere(DocumentDetails d, DocumentDisposal dd) {
        if (dd != null && DISPOSED.equals(dd.getStatus())) {
            if (dd.getPurgedOn() != null)
                return new String[]{"DELETED", "Deleted for good", "Deleted on " + fmt(dd.getPurgedOn())};
            return new String[]{"BIN", "In disposal bin", "Can be brought back until " + fmt(dd.getPurgeOn())};
        }
        if (Boolean.TRUE.equals(d.getIsDeleted()))
            return new String[]{"TRASH", "In trash", "Can be restored from the Trash page"};
        if (Boolean.TRUE.equals(d.getLtoArchived())) {
            if (Boolean.TRUE.equals(d.getRestored()))
                return new String[]{"RESTORED", "Restored from tape", "A copy is back on the server"};
            String tape = (d.getLtoTapePath() == null ? "" : d.getLtoTapePath())
                    + (d.getCartridgeId() == null ? "" : " (cartridge " + d.getCartridgeId() + ")");
            return new String[]{"TAPE", "On LTO tape", tape.isBlank() ? "Stored on tape" : tape.trim()};
        }
        if (Boolean.TRUE.equals(d.getArchive()))
            return new String[]{"ARCHIVE", "In archive", d.getArchivedPath() == null ? "" : d.getArchivedPath()};
        String st = d.getStatus() == null ? "" : d.getStatus().name();
        if ("PENDING".equals(st)) return new String[]{"PENDING", "Waiting for approval", ""};
        if ("REJECTED".equals(st)) return new String[]{"REJECTED", "Rejected", ""};
        return new String[]{"ACTIVE", "Active storage", ""};
    }

    private String[] docWhere(DocumentHeader h, DocumentDisposal dd) {
        List<DocumentDetails> list = h.getDocumentDetails() == null ? List.of() : h.getDocumentDetails();
        if (list.isEmpty()) return new String[]{"NOFILE", "No file attached", ""};

        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        String[] first = null;
        for (DocumentDetails d : list) {
            String[] w = fileWhere(d, dd);
            counts.merge(w[0], 1, Integer::sum);
            labels.put(w[0], w[1]);
            if (first == null) first = w;
        }
        if (counts.size() == 1) {
            String extra = first[2] == null || first[2].isBlank() ? "" : " - " + first[2];
            return new String[]{first[0], first[1], list.size() + " file(s)" + extra};
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append(" ").append(labels.get(e.getKey()));
        }
        return new String[]{"MIXED", "In several places", sb.toString()};
    }

    private boolean canSee(Employee emp, DocumentHeader h) {
        return switch (whoIs(emp)) {
            case SYSTEM -> true;
            case BRANCH -> h.getBranchMaster() != null && Objects.equals(h.getBranchMaster().getId(), branchOf(emp));
            case DEPT -> h.getDepartmentMaster() != null && Objects.equals(h.getDepartmentMaster().getId(), deptOf(emp));
            case USER -> h.getEmployee() != null && Objects.equals(h.getEmployee().getId(), emp.getId());
        };
    }

    @Transactional(readOnly = true)
    public Map<String, Object> location(Integer documentId) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader h = headerRepo.findById(documentId)
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Document not found."));
        if (!canSee(emp, h))
            throw new DisposalException(HttpStatus.FORBIDDEN, "You cannot see this document.");
        DocumentDisposal dd = disposalRepo.findByDocumentHeaderId(documentId).orElse(null);
        String[] where = docWhere(h, dd);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("where", where[0]);
        out.put("whereLabel", where[1]);
        out.put("whereDetail", where[2]);

        Object[] hold = activeHolds().get(documentId);
        out.put("legalHold", hold != null);
        out.put("holdCase", hold != null ? hold[2] : null);
        out.put("holdReason", hold != null ? hold[3] : null);
        out.put("holdSince", hold != null ? fmt(toLocal(hold[4])) : null);

        boolean locked = Boolean.TRUE.equals(h.getCheckedOut()) && h.getLockExpiresOn() != null
                && h.getLockExpiresOn().after(new Timestamp(System.currentTimeMillis()));
        out.put("lockedBy", locked ? h.getCheckedOutByName() : null);

        out.put("owner", h.getEmployee() != null ? h.getEmployee().getName() : null);
        out.put("createdBy", h.getCreatedBy());

        boolean showFolder = whoIs(emp) != Who.USER;
        List<Map<String, Object>> files = new ArrayList<>();
        LocalDateTime lastApproved = null;
        int approvedN = 0, pendingN = 0, rejectedN = 0;
        if (h.getDocumentDetails() != null) {
            for (DocumentDetails d : h.getDocumentDetails()) {
                String stName = d.getStatus() == null ? "" : d.getStatus().name();
                if ("APPROVED".equals(stName)) approvedN++;
                else if ("REJECTED".equals(stName)) rejectedN++;
                else pendingN++;
                String[] fw = fileWhere(d, dd);
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("name", d.getDocName());
                f.put("version", d.getVersion());
                f.put("status", d.getStatus() == null ? null : d.getStatus().name());
                f.put("size", d.getFileSizeHuman());
                f.put("approvedOn", d.getApprovedOn() == null ? null : fmt(d.getApprovedOn().toLocalDateTime()));
                f.put("approvedBy", d.getApprovedBy());
                f.put("createdOn", d.getCreatedOn() == null ? null : fmt(d.getCreatedOn().toLocalDateTime()));
                f.put("where", fw[0]);
                f.put("whereLabel", fw[1]);
                f.put("whereDetail", fw[2]);
                f.put("folder", showFolder ? d.getPath() : null);
                files.add(f);
                if (d.getApprovedOn() != null) {
                    LocalDateTime a = d.getApprovedOn().toLocalDateTime();
                    if (lastApproved == null || a.isAfter(lastApproved)) lastApproved = a;
                }
            }
        }
        out.put("files", files);
        out.put("approvedOn", fmt(lastApproved));
        String headerStatus = h.getApprovalStatus() == null ? null : h.getApprovalStatus().name();
        out.put("headerStatus", headerStatus);
        out.put("filesTotal", approvedN + pendingN + rejectedN);
        out.put("approvedCount", approvedN);
        out.put("pendingCount", pendingN);
        out.put("rejectedCount", rejectedN);
        out.put("retention", retentionOf(h, "APPROVED".equals(headerStatus) ? lastApproved : null));
        return out;
    }

    /** The retention clock: which rule applies, from when, and how many days are left. */
    private Map<String, Object> retentionOf(DocumentHeader h, LocalDateTime base) {
        Integer cat = h.getCategoryMaster() != null ? h.getCategoryMaster().getId() : null;
        Integer br = h.getBranchMaster() != null ? h.getBranchMaster().getId() : null;
        Integer dp = h.getDepartmentMaster() != null ? h.getDepartmentMaster().getId() : null;

        DisposalRule best = null;
        for (DisposalRule r : ruleRepo.findByActiveTrue()) {
            if (!Objects.equals(r.getCategoryId(), cat)) continue;
            if (r.getBranchId() != null && !Objects.equals(r.getBranchId(), br)) continue;
            if (r.getDepartmentId() != null && !Objects.equals(r.getDepartmentId(), dp)) continue;
            if (best == null || specificity(r) > specificity(best)) best = r;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        if (best == null) { m.put("rule", false); return m; }
        int months = best.getRetainMonths() != null && best.getRetainMonths() > 0
                ? best.getRetainMonths()
                : (best.getRetainYears() != null ? best.getRetainYears() * 12 : 12);
        m.put("rule", true);
        m.put("years", best.getRetainYears());
        m.put("months", months);
        m.put("description", best.getDescription());
        if (base == null) { m.put("started", false); return m; }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime eligible = base.plusMonths(months);
        long total = Math.max(1, java.time.Duration.between(base, eligible).toDays());
        long used = java.time.Duration.between(base, now).toDays();
        m.put("started", true);
        m.put("baseDate", fmt(base));
        m.put("eligibleOn", fmt(eligible));
        m.put("daysLeft", java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), eligible.toLocalDate()));
        m.put("percent", (int) Math.max(0, Math.min(100, used * 100 / total)));
        return m;
    }

    @Transactional(readOnly = true)
    public Timeline timeline(Integer documentId) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader h = headerRepo.findById(documentId)
                .orElseThrow(() -> new DisposalException(HttpStatus.NOT_FOUND, "Document not found."));

        Who w = whoIs(emp);
        boolean allowed = switch (w) {
            case SYSTEM -> true;
            case BRANCH -> h.getBranchMaster() != null && Objects.equals(h.getBranchMaster().getId(), branchOf(emp));
            case DEPT -> h.getDepartmentMaster() != null && Objects.equals(h.getDepartmentMaster().getId(), deptOf(emp));
            case USER -> h.getEmployee() != null && Objects.equals(h.getEmployee().getId(), emp.getId());
        };
        if (!allowed) throw new DisposalException(HttpStatus.FORBIDDEN, "You cannot see this document.");

        List<DocumentsAuditLog> logs = auditLogService.filterLogsByRole(auditLogService.findByDocumentId(documentId));
        List<TimelineEvent> events = new ArrayList<>();
        for (DocumentsAuditLog l : logs) {
            String act = l.getActivity();
            String stage = stageOf(act);
            if ("StatusChange".equalsIgnoreCase(act)) {
                stage = "Review";
                act = describeStatusChange(l);
            }
            events.add(new TimelineEvent(stage, act, l.getFormName(),
                    l.getEmployeeName(), fmt(l.getCreatedAt()), l.getStatus()));
        }

        for (Object[] r : holdQueries.findHistory(documentId)) {
            String caseRef = (String) r[1];
            events.add(new TimelineEvent("Disposal", "Legal hold placed - case " + caseRef, "Legal Hold",
                    nameOf((Integer) r[4]), fmt(toLocal(r[3])), "Success"));
            if (r[5] != null) {
                events.add(new TimelineEvent("Disposal", "Legal hold released - case " + caseRef, "Legal Hold",
                        nameOf((Integer) r[6]), fmt(toLocal(r[5])), "Success"));
            }
        }

        if (events.isEmpty() && h.getCreatedOn() != null) {
            events.add(new TimelineEvent("Capture", "Record created", "Document", h.getCreatedBy(),
                    fmt(h.getCreatedOn().toLocalDateTime()), "Success"));
        }
        events.sort((a, b) -> {
            if (a.at() == null && b.at() == null) return 0;
            if (a.at() == null) return 1;
            if (b.at() == null) return -1;
            return a.at().compareTo(b.at());
        });

        DisposalView dv = disposalRepo.findByDocumentHeaderId(documentId)
                .map(d -> toView(d, activeHolds())).orElse(null);
        return new Timeline(toLookup(h), dv, events);
    }

    private String nameOf(Integer employeeId) {
        if (employeeId == null) return null;
        try {
            return employeeRepo.findById(employeeId).map(Employee::getName).orElse("User #" + employeeId);
        } catch (Exception e) { return "User #" + employeeId; }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private String describeStatusChange(DocumentsAuditLog l) {
        try {
            Object raw = l.getDetailsJson();
            if (raw == null) return "Status changed";
            com.fasterxml.jackson.databind.JsonNode n;
            if (raw instanceof String str) n = JSON_MAPPER.readTree(str);
            else n = JSON_MAPPER.valueToTree(raw);
            String st = n.path("newStatus").asText("");
            String file = n.path("fileName").asText("");
            String ver = n.path("version").asText("");
            String reason = n.path("reason").asText("");
            String what = file.isBlank() ? "" : file + (ver.isBlank() ? "" : " (v" + ver + ")");
            String head = "APPROVED".equals(st) ? "Approved file"
                    : "REJECTED".equals(st) ? "Rejected file" : "Set file back to pending";
            return head + (what.isBlank() ? "" : ": " + what)
                    + ("REJECTED".equals(st) && !reason.isBlank() ? " - " + reason : "");
        } catch (Exception e) { return "Status changed"; }
    }

    private String stageOf(String activity) {
        String a = activity == null ? "" : activity.toLowerCase();
        if (a.contains("dispos") || a.contains("hold")) return "Disposal";
        if (a.contains("archive") || a.contains("retriev") || a.contains("lto")) return "Archive";
        if (a.contains("trash") || a.contains("restore")) return "Trash";
        if (a.contains("approve") || a.contains("reject")) return "Review";
        if (a.contains("upload") || a.contains("create") || a.contains("scan")
                || a.contains("import") || a.contains("ocr") || a.contains("add")) return "Capture";
        return "Use";
    }

    private DocLookup toLookup(DocumentHeader h) {
        DocumentDisposal dd = disposalRepo.findByDocumentHeaderId(h.getId()).orElse(null);
        return new DocLookup(h.getId(), h.getFileNo(), h.getTitle(), h.getSubject(),
                h.getCategoryMaster() != null ? h.getCategoryMaster().getName() : null,
                h.getBranchMaster() != null ? h.getBranchMaster().getName() : null,
                h.getDepartmentMaster() != null ? h.getDepartmentMaster().getName() : null,
                h.getApprovalStatus() != null ? h.getApprovalStatus().name() : null,
                h.getCreatedOn() != null ? fmt(h.getCreatedOn().toLocalDateTime()) : null,
                dd != null ? dd.getStatus() : null,
                isHeld(h.getId()));
    }

    private DisposalView toView(DocumentDisposal d, Map<Integer, Object[]> holds) {
        Object[] hold = holds.get(d.getDocumentHeaderId());
        return new DisposalView(d.getId(), d.getDocumentHeaderId(), d.getFileNo(), d.getTitle(),
                d.getCategoryName(), d.getBranchName(), d.getDepartmentName(),
                d.getRetainYears(), null,
                fmt(d.getBaseDate()), fmt(d.getEligibleOn()),
                d.getStatus(), hold != null,
                hold != null ? ((Number) hold[1]).longValue() : null,
                hold != null ? (String) hold[2] : null,
                hold != null ? (String) hold[3] : null,
                d.getDecisionBy(), fmt(d.getDecisionOn()), d.getDecisionReason(),
                d.getFilesTotal(), d.getFilesRemoved(), d.getFilesMissing(),
                d.getTapeFiles(), d.getTapeNote(),
                fmt(d.getPurgeOn()), fmt(d.getPurgedOn()));
    }

    private static String fmt(LocalDateTime t) {
        return t == null ? null : t.format(FMT);
    }
}