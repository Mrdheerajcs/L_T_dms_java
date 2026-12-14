package com.dmsBackend.service;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.PasteRequest;
import com.dmsBackend.response.PasteResult;
import com.dmsBackend.response.QRCodeGenerator;
import com.dmsBackend.service.*;
import com.dmsBackend.utils.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.util.*;

/**
 * Copy / Move of records (and of a whole "folder" = one category).
 *
 * Rules (nothing in the existing upload / approval flow is touched):
 *  - A COPY keeps the SAME approval status as the original. A copy of an approved record is approved,
 *    so there is no second approval round and no "two ways" of working.
 *  - Files are copied byte-for-byte (they are already encrypted), so no key / decrypt step is needed.
 *  - A MOVE keeps the record (same id, same QR code, same status) and only changes
 *    category / branch / department and the file location.
 *  - Each record is handled on its own: one failure never blocks the others, and a half-done
 *    record is rolled back (database AND disk).
 */
@Slf4j
@Service
public class DocumentPasteService {

    private static final int MAX_RECORDS = 500;

    @Autowired private DocumentHeaderRepository documentHeaderRepository;
    @Autowired private DocumentDetailsRepository documentDetailsRepository;
    @Autowired private CategoryMasterRepository categoryMasterRepository;
    @Autowired private BranchMasterRepository branchMasterRepository;
    @Autowired private DepartmentMasterRepository departmentMasterRepository;
    @Autowired private QRCodeGenerator qrCodeGenerator;
    @Autowired private CurrentUser currentUser;
    @Autowired private AuditLogUtil auditLogUtil;
    @Autowired private DocumentActivityReportService documentActivityReportService;
    @Autowired private PlatformTransactionManager transactionManager;

    @Value("${document.storage.path}")
    private String documentStoragePath;

    // 🆕 same fallback the download / compare code uses: main storage first, then the archive folder
    @Value("${document.archive.path}")
    private String documentArchivePath;

    @Value("${dms.roles.system-admin}")
    private String adminRole;
    @Value("${dms.roles.branch-admin}")
    private String branchAdminRole;
    @Value("${dms.roles.department-admin}")
    private String departmentAdminRole;

    @PersistenceContext
    private EntityManager em;

    // ------------------------------------------------------------------ entry point

    public PasteResult paste(PasteRequest req, HttpServletRequest http) {
        if (req == null) throw new IllegalArgumentException("Nothing to paste.");

        final boolean copy = "COPY".equalsIgnoreCase(req.getMode());
        final boolean move = "MOVE".equalsIgnoreCase(req.getMode());
        if (!copy && !move) throw new IllegalArgumentException("Mode must be COPY or MOVE.");
        if (req.getCategoryId() == null) throw new IllegalArgumentException("Please choose a destination category.");

        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        boolean admin = isRole(emp, adminRole);
        boolean branchAdmin = isRole(emp, branchAdminRole);

        if (move && !admin && !branchAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin or branch admin can move records.");
        }

        Destination dest = resolveDestination(req, emp, admin, branchAdmin);
        List<DocumentHeader> sources = loadSources(req);

        PasteResult result = new PasteResult();
        result.setMode(copy ? "COPY" : "MOVE");

        for (DocumentHeader h : sources) {
            try {
                String blocked = checkSource(h, emp, admin, branchAdmin);
                if (blocked != null) {
                    add(result, h, "SKIPPED", blocked, null);
                    continue;
                }
                PasteResult.Item item = copy ? copyOne(h.getId(), dest, emp, http)
                        : moveOne(h.getId(), dest, emp, http);
                result.getItems().add(item);
                count(result, item.getStatus());
            } catch (Exception e) {
                log.error("Paste failed | mode={} headerId={}", req.getMode(), h.getId(), e);
                String reason = (e instanceof IllegalStateException && e.getMessage() != null)
                        ? e.getMessage()
                        : "Could not " + (copy ? "copy" : "move") + " this record.";
                add(result, h, "FAILED", reason + " Nothing was changed.", null);
            }
        }

        result.setSummary(buildSummary(result, copy));
        return result;
    }

    // ------------------------------------------------------------------ COPY

    private PasteResult.Item copyOne(Integer headerId, Destination dest, Employee emp, HttpServletRequest http) {
        final List<Path> createdFiles = new ArrayList<>();
        try {
            return inTx(() -> {
                DocumentHeader src = documentHeaderRepository.findById(headerId).orElseThrow();

                // 🆕 check EVERY file first, before anything is written
                List<DocumentDetails> toCopy = new ArrayList<>();
                Map<DocumentDetails, Path> sources = new LinkedHashMap<>();
                for (DocumentDetails d : safe(src.getDocumentDetails())) {
                    if (Boolean.TRUE.equals(d.getIsDeleted())) continue;                 // in trash: not copied
                    if (isArchived(d)) {
                        return new PasteResult.Item(src.getId(), src.getTitle(), "SKIPPED", archivedMessage(d), null);
                    }
                    Path from = Paths.get(documentStoragePath).toAbsolutePath().normalize()
                            .resolve(cleanStored(d.getPath())).normalize();
                    if (!Files.exists(from)) {
                        if (existsInArchiveFolder(d.getPath())) {
                            return new PasteResult.Item(src.getId(), src.getTitle(), "SKIPPED", archivedMessage(d), null);
                        }
                        log.warn("Paste: file missing | headerId={} stored path='{}' tried '{}'", src.getId(), d.getPath(), from);
                        throw new IllegalStateException("File \"" + d.getDocName()
                                + "\" was not found in the storage folder. It may have been archived, moved or deleted. "
                                + "Please ask your administrator to check this file.");
                    }
                    toCopy.add(d);
                    sources.put(d, from);
                }
                if (toCopy.isEmpty()) {
                    return new PasteResult.Item(src.getId(), src.getTitle(), "SKIPPED",
                            "No files to copy (all files are in the trash).", null);
                }

                Timestamp now = new Timestamp(System.currentTimeMillis());
                String actor = emp.getEmail();

                DocumentHeader h = new DocumentHeader();
                h.setTitle(src.getTitle());
                h.setSubject(src.getSubject());
                h.setFileNo(nextFileNo(src.getFileNo()));
                h.setIfApproved(src.getIfApproved());
                h.setIfRejected(src.getIfRejected());
                h.setIfPending(src.getIfPending());
                h.setExternalApiFlag(src.getExternalApiFlag());
                h.setApprovalStatus(src.getApprovalStatus());      // same status: no second approval
                h.setActive(src.isActive());
                h.setCategoryMaster(dest.category);
                h.setBranchMaster(dest.branch);
                h.setDepartmentMaster(dest.department);
                h.setEmployee(dest.owner);          // 🆕 belongs to the destination, so it shows there
                h.setCheckedOut(false);
                h.setCreatedOn(now);
                h.setUpdatedOn(now);
                h.setCreatedBy(actor);
                h.setUpdatedBy(actor);
                h = documentHeaderRepository.save(h);

                // files: copy bytes on disk + new detail rows
                Map<Integer, Integer> detailIdMap = new HashMap<>(); // 🆕 old file id -> new file id
                for (DocumentDetails d : toCopy) {
                    Path from = sources.get(d);
                    String yearName = d.getYearMaster() != null ? d.getYearMaster().getName() : "unknown";
                    String version = d.getVersion() != null ? d.getVersion() : "1.0";

                    String relDir = folderOf(dest, yearName, version);
                    Path dir = safeResolve(relDir);
                    Files.createDirectories(dir);

                    String fileName = freeFileName(dir, d.getDocName());
                    Path to = dir.resolve(fileName);
                    Files.copy(from, to);                       // never overwrite
                    createdFiles.add(to);

                    DocumentDetails n = new DocumentDetails();
                    n.setDocumentHeader(h);
                    n.setDocName(fileName);
                    n.setPath(relDir + "/" + fileName);
                    n.setVersion(d.getVersion());
                    n.setStatus(d.getStatus());                 // same status
                    n.setYearMaster(d.getYearMaster());
                    n.setMimeType(d.getMimeType());
                    n.setFileType(d.getFileType());
                    n.setFileSizeBytes(d.getFileSizeBytes());
                    n.setFileSizeHuman(d.getFileSizeHuman());
                    n.setPageCounts(d.getPageCounts());
                    n.setApprovedOn(d.getApprovedOn());
                    n.setApprovedBy(d.getApprovedBy());
                    n.setRejectionReason(d.getRejectionReason());
                    n.setIsDeleted(false);
                    n.setIsDuplicate(false);
                    n.setArchive(false);
                    n.setRestored(false);
                    n.setCreatedOn(now);
                    n.setUpdatedOn(now);
                    n.setCreatedBy(actor);
                    n.setUpdatedBy(actor);
                    documentDetailsRepository.save(n);
                    detailIdMap.put(d.getId(), n.getId()); // 🆕

                    Map<String, Object> info = new HashMap<>();
                    info.put("source", "COPY");
                    info.put("copiedFromHeaderId", src.getId());
                    info.put("version", n.getVersion());
                    documentActivityReportService.logAction(h, n, ActionTypeForReport.UPLOAD, "SUCCESS", emp, null, info);
                }

                // metadata
                for (DocumentMetadata m : safe(src.getMetadataList())) {
                    // 🆕 a file's metadata goes to the COPY of that file; if the file was not copied, skip it
                    Integer newDetailId = null;
                    if (m.getDocumentDetailsId() != null) {
                        newDetailId = detailIdMap.get(m.getDocumentDetailsId());
                        if (newDetailId == null) continue;
                    }
                    DocumentMetadata nm = new DocumentMetadata();
                    nm.setDocumentDetailsId(newDetailId); // 🆕
                    nm.setDocumentHeader(h);
                    nm.setMetaKey(m.getMetaKey());
                    nm.setMetaValue(m.getMetaValue());
                    nm.setDataType(m.getDataType()); // 🆕 keep the type when a record is copied
                    nm.setCreatedOn(now);
                    h.getMetadataList().add(nm);
                }

                // new QR code (it holds the record id)
                try {
                    h.setQrPath(qrCodeGenerator.generateQRCodeForDocument(h));
                } catch (Exception e) {
                    log.warn("QR code generation failed for copied header {}", h.getId(), e);
                    h.setQrPath(null);
                }

                // 🆕 the copy ALWAYS has exactly the same status as the original:
                // pending stays pending, approved stays approved, rejected stays rejected
                h.setApprovalStatus(src.getApprovalStatus());
                h.setIfApproved(src.getIfApproved());
                h.setIfRejected(src.getIfRejected());
                h.setIfPending(src.getIfPending());
                documentHeaderRepository.save(h);

                Map<String, Object> audit = new HashMap<>();
                audit.put("action", "Copy");
                audit.put("status", String.valueOf(src.getApprovalStatus()));
                audit.put("copiedFromHeaderId", src.getId());
                audit.put("copiedFromFileNo", src.getFileNo());
                audit.put("newFileNo", h.getFileNo());
                audit.put("destination", dest.describe());
                audit.put("ownedBy", dest.owner.getEmail());
                auditLogUtil.logDocumentAction(emp, "Document", "Copy", "Success", h.getId(), null, audit, http);

                Map<String, Object> auditSrc = new HashMap<>();
                auditSrc.put("action", "Copied");
                auditSrc.put("newHeaderId", h.getId());
                auditSrc.put("newFileNo", h.getFileNo());
                auditSrc.put("destination", dest.describe());
                auditLogUtil.logDocumentAction(emp, "Document", "Copy", "Success", src.getId(), null, auditSrc, http);

                String where = Objects.equals(dest.owner.getId(), emp.getId())
                        ? ""
                        : " It now belongs to " + dest.describe() + ", so you will see it in that branch / department, not in your own list.";
                return new PasteResult.Item(src.getId(), src.getTitle(), "OK",
                        "Copied as " + h.getFileNo() + " (status: " + src.getApprovalStatus() + ")." + where, h.getId());
            });
        } catch (RuntimeException e) {
            deleteQuietly(createdFiles);     // database already rolled back; remove the half-copied files
            throw e;
        }
    }

    // ------------------------------------------------------------------ MOVE

    private PasteResult.Item moveOne(Integer headerId, Destination dest, Employee emp, HttpServletRequest http) {
        final List<Path[]> moved = new ArrayList<>();   // {from, to}
        try {
            return inTx(() -> {
                DocumentHeader h = documentHeaderRepository.findById(headerId).orElseThrow();

                boolean sameFolder = same(h.getCategoryMaster(), dest.category)
                        && same(h.getBranchMaster(), dest.branch)
                        && same(h.getDepartmentMaster(), dest.department);
                if (sameFolder) {
                    return new PasteResult.Item(h.getId(), h.getTitle(), "SKIPPED",
                            "Already in this folder.", null);
                }

                List<DocumentDetails> files = new ArrayList<>(safe(h.getDocumentDetails()));

                // pre-check every file first so we never end up half moved
                Map<DocumentDetails, Path[]> plan = new LinkedHashMap<>();
                String fromDesc = describe(h);
                for (DocumentDetails d : files) {
                    if (isArchived(d)) {
                        return new PasteResult.Item(h.getId(), h.getTitle(), "SKIPPED", archivedMessage(d), null);
                    }
                    Path from = Paths.get(documentStoragePath).toAbsolutePath().normalize()
                            .resolve(cleanStored(d.getPath())).normalize();
                    if (!Files.exists(from)) {
                        if (existsInArchiveFolder(d.getPath())) {
                            return new PasteResult.Item(h.getId(), h.getTitle(), "SKIPPED", archivedMessage(d), null);
                        }
                        throw new IllegalStateException("File \"" + d.getDocName()
                                + "\" was not found in the storage folder. It may have been archived, moved or deleted. "
                                + "Please ask your administrator to check this file.");
                    }
                    String yearName = d.getYearMaster() != null ? d.getYearMaster().getName() : "unknown";
                    String version = d.getVersion() != null ? d.getVersion() : "1.0";
                    String relDir = folderOf(dest, yearName, version);
                    Path to = safeResolve(relDir).resolve(d.getDocName());
                    if (Files.exists(to) && !Files.isSameFile(from, to)) {
                        return new PasteResult.Item(h.getId(), h.getTitle(), "SKIPPED",
                                "A file named \"" + d.getDocName() + "\" already exists in the destination.", null);
                    }
                    plan.put(d, new Path[]{from, to});
                }

                Timestamp now = new Timestamp(System.currentTimeMillis());
                for (Map.Entry<DocumentDetails, Path[]> e : plan.entrySet()) {
                    Path from = e.getValue()[0];
                    Path to = e.getValue()[1];
                    if (!from.equals(to)) {
                        Files.createDirectories(to.getParent());
                        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
                        moved.add(new Path[]{from, to});
                    }
                    DocumentDetails d = e.getKey();
                    String yearName = d.getYearMaster() != null ? d.getYearMaster().getName() : "unknown";
                    String version = d.getVersion() != null ? d.getVersion() : "1.0";
                    d.setPath(folderOf(dest, yearName, version) + "/" + d.getDocName());
                    d.setUpdatedOn(now);
                    d.setUpdatedBy(emp.getEmail());
                    documentDetailsRepository.save(d);
                }

                h.setCategoryMaster(dest.category);
                h.setBranchMaster(dest.branch);
                h.setDepartmentMaster(dest.department);
                // 🆕 lists are built from record.employee: keep the owner if already in the destination, else hand over
                String oldOwner = h.getEmployee() != null ? h.getEmployee().getEmail() : null;
                if (!sameBranchDept(h.getEmployee(), dest)) h.setEmployee(dest.owner);
                h.setUpdatedOn(now);
                h.setUpdatedBy(emp.getEmail());
                documentHeaderRepository.save(h);

                Map<String, Object> audit = new HashMap<>();
                audit.put("action", "Move");
                audit.put("from", fromDesc);
                audit.put("to", dest.describe());
                audit.put("previousOwner", oldOwner);
                auditLogUtil.logDocumentAction(emp, "Document", "Move", "Success", h.getId(), null, audit, http);

                return new PasteResult.Item(h.getId(), h.getTitle(), "OK", "Moved to " + dest.describe(), null);
            });
        } catch (RuntimeException e) {
            // put the files back where they were
            for (int i = moved.size() - 1; i >= 0; i--) {
                try {
                    Files.move(moved.get(i)[1], moved.get(i)[0], StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException io) {
                    log.error("Could not move file back: {}", moved.get(i)[1], io);
                }
            }
            throw e;
        }
    }

    @FunctionalInterface
    private interface Work<T> { T run() throws Exception; }

    /** One database transaction; checked exceptions (file errors) become runtime errors so it rolls back. */
    private <T> T inTx(Work<T> work) {
        return new TransactionTemplate(transactionManager).execute(tx -> {
            try {
                return work.run();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("A file could not be copied or moved (disk error).", e);
            }
        });
    }

    // ------------------------------------------------------------------ helpers

    private static class Destination {
        CategoryMaster category;
        BranchMaster branch;
        DepartmentMaster department;
        /** 🆕 The user the record belongs to. Your branch / department lists and the file download path
         *  are all based on record.employee, so this must be a user of the destination branch + department. */
        Employee owner;

        String describe() {
            return (branch != null ? branch.getName() : "-") + " / "
                    + (department != null ? department.getName() : "-") + " / "
                    + (category != null ? category.getName() : "-");
        }
    }

    /** Who may paste where. Non-admins are always forced into their own branch / department. */
    private Destination resolveDestination(PasteRequest req, Employee emp, boolean admin, boolean branchAdmin) {
        Destination d = new Destination();

        d.category = categoryMasterRepository.findById(req.getCategoryId())
                .orElseThrow(() -> new IllegalArgumentException("Destination category not found."));

        if (admin) {
            if (req.getBranchId() == null || req.getDepartmentId() == null) {
                throw new IllegalArgumentException("Please choose the destination branch and department.");
            }
            d.branch = branchMasterRepository.findById(req.getBranchId())
                    .orElseThrow(() -> new IllegalArgumentException("Destination branch not found."));
            d.department = departmentMasterRepository.findById(req.getDepartmentId())
                    .orElseThrow(() -> new IllegalArgumentException("Destination department not found."));
        } else if (branchAdmin) {
            d.branch = emp.getBranch();
            if (d.branch == null) throw new IllegalArgumentException("Your account has no branch.");
            if (req.getDepartmentId() == null) throw new IllegalArgumentException("Please choose the destination department.");
            d.department = departmentMasterRepository.findById(req.getDepartmentId())
                    .orElseThrow(() -> new IllegalArgumentException("Destination department not found."));
        } else {
            d.branch = emp.getBranch();
            d.department = emp.getDepartment();
            if (d.branch == null || d.department == null) {
                throw new IllegalArgumentException("Your account has no branch / department.");
            }
        }

        if (d.department.getBranch() != null && d.branch != null
                && !Objects.equals(d.department.getBranch().getId(), d.branch.getId())) {
            throw new IllegalArgumentException("That department does not belong to the chosen branch.");
        }

        // 🆕 who will own the pasted record
        d.owner = ownerFor(d, emp);
        if (d.owner == null) {
            throw new IllegalArgumentException("There is no user in " + d.branch.getName() + " / "
                    + d.department.getName() + ", so a record cannot be placed there. "
                    + "Add a user to that department first.");
        }
        return d;
    }

    private static boolean sameBranchDept(Employee e, Destination d) {
        return e != null && e.getBranch() != null && e.getDepartment() != null
                && Objects.equals(e.getBranch().getId(), d.branch.getId())
                && Objects.equals(e.getDepartment().getId(), d.department.getId());
    }

    /** The person pasting if it is their own branch + department, otherwise a user of the destination
     *  (a department admin first, then anyone in that department). null = nobody there. */
    private Employee ownerFor(Destination d, Employee me) {
        if (sameBranchDept(me, d)) return me;
        List<Employee> list = em.createQuery(
                        "select e from Employee e where e.branch.id = :b and e.department.id = :d order by e.id",
                        Employee.class)
                .setParameter("b", d.branch.getId())
                .setParameter("d", d.department.getId())
                .setMaxResults(100)
                .getResultList();
        if (list.isEmpty()) return null;
        for (Employee e : list) {                      // department admin first
            if (isRole(e, departmentAdminRole)) return e;
        }
        return list.get(0);                            // otherwise the first user of that department
    }

    private List<DocumentHeader> loadSources(PasteRequest req) {
        List<DocumentHeader> list;
        if (req.getHeaderIds() != null && !req.getHeaderIds().isEmpty()) {
            list = documentHeaderRepository.findAllById(new LinkedHashSet<>(req.getHeaderIds()));
        } else if (req.getSourceCategoryId() != null) {
            Integer cat = req.getSourceCategoryId();
            Integer br = req.getSourceBranchId();
            Integer dep = req.getSourceDepartmentId();
            Specification<DocumentHeader> spec = (root, q, cb) -> {
                List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
                p.add(cb.equal(root.get("categoryMaster").get("id"), cat));
                p.add(cb.equal(root.get("approvalStatus"), DocApprovalStatus.APPROVED));
                if (br != null) p.add(cb.equal(root.get("branchMaster").get("id"), br));
                if (dep != null) p.add(cb.equal(root.get("departmentMaster").get("id"), dep));
                return cb.and(p.toArray(new jakarta.persistence.criteria.Predicate[0]));
            };
            list = documentHeaderRepository.findAll(spec);
        } else {
            throw new IllegalArgumentException("Nothing selected to paste.");
        }
        if (list.isEmpty()) throw new IllegalArgumentException("Nothing found to paste.");
        if (list.size() > MAX_RECORDS) {
            throw new IllegalArgumentException("Too many records at once (maximum " + MAX_RECORDS + ").");
        }
        return list;
    }

    /** null = allowed, otherwise the reason it is skipped. */
    private String checkSource(DocumentHeader h, Employee emp, boolean admin, boolean branchAdmin) {
        if (!admin) {
            BranchMaster b = h.getBranchMaster();
            DepartmentMaster dp = h.getDepartmentMaster();
            Integer myBranch = emp.getBranch() != null ? emp.getBranch().getId() : null;
            Integer myDept = emp.getDepartment() != null ? emp.getDepartment().getId() : null;
            boolean inBranch = b != null && myBranch != null && Objects.equals(b.getId(), myBranch);
            boolean inDept = dp != null && myDept != null && Objects.equals(dp.getId(), myDept);
            if (branchAdmin ? !inBranch : !(inBranch && inDept)) {
                return "You do not have access to this record.";
            }
        }
        boolean locked = Boolean.TRUE.equals(h.getCheckedOut())
                && h.getLockExpiresOn() != null
                && h.getLockExpiresOn().after(new Timestamp(System.currentTimeMillis()));
        if (locked) {
            return "Being edited by " + h.getCheckedOutByName() + ".";
        }
        if (Boolean.TRUE.equals(h.getLtoArchived())) {
            return "This record is archived, so it cannot be copied or moved.";
        }
        return null;
    }

    private String nextFileNo(String base) {
        String root = (base == null || base.isBlank() ? "DOC" : base) + "-COPY";
        String candidate = root;
        int n = 2;
        while (documentHeaderRepository.existsByFileNo(candidate)) {
            candidate = root + n++;
        }
        return candidate;
    }

    /** Same clean-up the rest of the app does for stored paths. */
    private static String cleanStored(String p) {
        if (p == null) return "";
        String c = p.trim();
        if (c.startsWith("ARCHIVED:")) c = c.substring("ARCHIVED:".length());
        c = c.replace("\\", "/");
        while (c.startsWith("/")) c = c.substring(1);
        return c;
    }

    /** A file counts as archived if any archive flag is set or its path starts with ARCHIVED: */
    private boolean isArchived(DocumentDetails d) {
        if (d.getPath() != null && d.getPath().trim().startsWith("ARCHIVED:")) return true;
        boolean flagged = Boolean.TRUE.equals(d.getArchive())
                || Boolean.TRUE.equals(d.getLtoArchived())
                || "ARCHIVED".equalsIgnoreCase(d.getLtoStatus())
                || "ARCHIVED".equalsIgnoreCase(d.getArchivalStatus());
        // a file that was archived but has been restored back to storage is a normal file again
        return flagged && !Boolean.TRUE.equals(d.getRestored());
    }

    /** The file is not in main storage but is sitting in the archive folder. */
    private boolean existsInArchiveFolder(String storedPath) {
        try {
            Path p = Paths.get(documentArchivePath).toAbsolutePath().normalize()
                    .resolve(cleanStored(storedPath)).normalize();
            return Files.exists(p);
        } catch (Exception e) {
            return false;
        }
    }

    private String archivedMessage(DocumentDetails d) {
        return "Cannot copy or move: the file \"" + d.getDocName()
                + "\" is archived. Archived files cannot be copied or moved. Restore it first.";
    }

    private static String clean(String s) {
        return s == null ? "unknown" : s.trim().replace(" ", "_");
    }

    /** Branch/Department/Year/Category/Version - same layout the upload code uses. */
    private String folderOf(Destination d, String year, String version) {
        return String.format("%s/%s/%s/%s/%s",
                clean(d.branch.getName()),
                clean(d.department.getName()),
                clean(year),
                d.category.getName().trim().replaceAll("\\s+", "_"),
                clean(version));
    }

    /** Resolve inside the storage root only (blocks ../ tricks from odd names). */
    private Path safeResolve(String relative) {
        Path root = Paths.get(documentStoragePath).toAbsolutePath().normalize();
        Path p = root.resolve(relative).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Invalid destination path.");
        return p;
    }

    /** name.pdf -> name_copy.pdf -> name_copy2.pdf ... until free in that folder. */
    private String freeFileName(Path dir, String name) {
        if (!Files.exists(dir.resolve(name))) return name;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        String cand = stem + "_copy" + ext;
        int n = 2;
        while (Files.exists(dir.resolve(cand))) cand = stem + "_copy" + n++ + ext;
        return cand;
    }

    private void deleteQuietly(List<Path> files) {
        for (Path p : files) {
            try { Files.deleteIfExists(p); } catch (IOException e) { log.warn("Could not clean {}", p); }
        }
    }

    private static <T> List<T> safe(List<T> l) { return l == null ? List.of() : l; }

    private static boolean same(Object a, Object b) {
        if (a == null || b == null) return a == b;
        try {
            Object ia = a.getClass().getMethod("getId").invoke(a);
            Object ib = b.getClass().getMethod("getId").invoke(b);
            return Objects.equals(ia, ib);
        } catch (Exception e) {
            return false;
        }
    }

    private String describe(DocumentHeader h) {
        return (h.getBranchMaster() != null ? h.getBranchMaster().getName() : "-") + " / "
                + (h.getDepartmentMaster() != null ? h.getDepartmentMaster().getName() : "-") + " / "
                + (h.getCategoryMaster() != null ? h.getCategoryMaster().getName() : "-");
    }

    private boolean isRole(Employee emp, String roleName) {
        return emp.getRole() != null && emp.getRole().getRole() != null
                && emp.getRole().getRole().equalsIgnoreCase(roleName);
    }

    private void add(PasteResult r, DocumentHeader h, String status, String msg, Integer newId) {
        r.getItems().add(new PasteResult.Item(h.getId(), h.getTitle(), status, msg, newId));
        count(r, status);
    }

    private void count(PasteResult r, String status) {
        switch (status) {
            case "OK" -> r.setOkCount(r.getOkCount() + 1);
            case "SKIPPED" -> r.setSkippedCount(r.getSkippedCount() + 1);
            default -> r.setFailedCount(r.getFailedCount() + 1);
        }
    }

    private String buildSummary(PasteResult r, boolean copy) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.getOkCount()).append(copy ? " copied" : " moved");
        if (r.getSkippedCount() > 0) sb.append(", ").append(r.getSkippedCount()).append(" skipped");
        if (r.getFailedCount() > 0) sb.append(", ").append(r.getFailedCount()).append(" failed");
        return sb.toString();
    }
}
