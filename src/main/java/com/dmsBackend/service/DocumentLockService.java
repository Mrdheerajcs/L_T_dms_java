package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.exception.DocumentLockedException;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.utils.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Check-out / check-in (group editing) lock handling.
 * Lock unit = DocumentHeader.
 */
@Slf4j
@Service
public class DocumentLockService {

    private final DocumentHeaderRepository headerRepository;
    private final CurrentUser currentUser;

    @Value("${dms.locking.enabled}")
    private boolean lockingEnabled;

    @Value("${dms.locking.hours}")
    private long lockHours;

    @Value("${dms.sharing.department-editing}")
    private boolean departmentEditing;

    @Value("${dms.locking.admin-role}")
    private String adminRole;

    public DocumentLockService(DocumentHeaderRepository headerRepository, CurrentUser currentUser) {
        this.headerRepository = headerRepository;
        this.currentUser = currentUser;
    }

    public boolean isDepartmentSharingEnabled() {
        return departmentEditing;
    }

    // ───────────── helpers ─────────────

    /** Lock is "active" only if flagged AND not expired. Null-safe for old rows. */
    public boolean isLockActive(DocumentHeader h) {
        return Boolean.TRUE.equals(h.getCheckedOut())
                && h.getLockExpiresOn() != null
                && h.getLockExpiresOn().after(new Timestamp(System.currentTimeMillis()));
    }

    /** True when locking is on, the doc is actively locked, and the lock belongs to someone else. */
    public boolean isLockedByAnother(DocumentHeader h, Employee emp) {
        return lockingEnabled
                && isLockActive(h)
                && !emp.getId().equals(h.getCheckedOutBy());
    }

    private boolean isAdmin(Employee emp) {
        return emp.getRole() != null && adminRole.equalsIgnoreCase(emp.getRole().getRole());
    }

    /** Who may CHECK OUT a document. (Update itself is only restricted by the lock.) */
    public boolean canEdit(Employee emp, DocumentHeader h) {
        if (h.getEmployee() != null && emp.getId().equals(h.getEmployee().getId())) return true;
        if (isAdmin(emp)) return true;
        if (!departmentEditing) return false;

        Integer docDept = h.getDepartmentMaster() != null ? h.getDepartmentMaster().getId() : null;
        Integer empDept = emp.getDepartment() != null ? emp.getDepartment().getId() : null;
        return docDept != null && docDept.equals(empDept);
    }

    /** Clears lock fields on an already-loaded entity (caller saves it). */
    public void releaseOnEntity(DocumentHeader h) {
        h.setCheckedOut(false);
        h.setCheckedOutBy(null);
        h.setCheckedOutByName(null);
        h.setCheckedOutOn(null);
        h.setLockExpiresOn(null);
    }

    public Map<String, Object> toLockInfo(DocumentHeader h) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", h.getId());
        m.put("checkedOut", Boolean.TRUE.equals(h.getCheckedOut()));
        m.put("checkedOutBy", h.getCheckedOutBy());
        m.put("checkedOutByName", h.getCheckedOutByName());
        m.put("checkedOutOn", h.getCheckedOutOn());
        m.put("lockExpiresOn", h.getLockExpiresOn());
        return m;
    }

    // ───────────── operations ─────────────

    @Transactional
    public DocumentHeader checkout(Integer headerId) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();

        DocumentHeader h = headerRepository.findByIdForUpdate(headerId)
                .orElseThrow(() -> new ResourceNotFoundException("DocumentHeader", "id", headerId));

        if (!canEdit(emp, h)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You do not have permission to edit this document.");
        }

        if (!lockingEnabled) {
            return h; // feature switched off: behave exactly like before
        }

        if (isLockedByAnother(h, emp)) {
            throw new DocumentLockedException(h.getCheckedOutByName(), h.getCheckedOutOn());
        }

        Timestamp now = new Timestamp(System.currentTimeMillis());
        h.setCheckedOut(true);
        h.setCheckedOutBy(emp.getId());
        h.setCheckedOutByName(emp.getName());
        h.setCheckedOutOn(now);
        h.setLockExpiresOn(Timestamp.from(Instant.now().plus(Duration.ofHours(lockHours))));

        log.info("LOCK → Document {} checked out by employee {}", headerId, emp.getId());
        return headerRepository.save(h);
    }

    @Transactional
    public void cancelCheckout(Integer headerId) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();

        DocumentHeader h = headerRepository.findByIdForUpdate(headerId)
                .orElseThrow(() -> new ResourceNotFoundException("DocumentHeader", "id", headerId));

        if (!Boolean.TRUE.equals(h.getCheckedOut())) return; // nothing to release

        boolean owner = emp.getId().equals(h.getCheckedOutBy());
        if (!owner && !isAdmin(emp) && isLockActive(h)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the lock owner or an admin can release this lock.");
        }

        releaseOnEntity(h);
        headerRepository.save(h);
        log.info("LOCK → Document {} released by employee {}", headerId, emp.getId());
    }

    /** Safety net: frees locks whose owner closed the browser / forgot. */
    @Scheduled(fixedRate = 300000) // every 5 minutes
    @Transactional
    public void releaseExpiredLocks() {
        int n = headerRepository.releaseExpiredLocks(new Timestamp(System.currentTimeMillis()));
        if (n > 0) log.info("LOCK → Released {} expired lock(s)", n);
    }
}