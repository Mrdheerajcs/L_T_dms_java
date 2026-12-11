package com.dmsBackend.service;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.FavoriteDtos.*;
import com.dmsBackend.utils.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Favorites (the star) and Classifications (the user's own labels).
 *
 *  - Everything is PRIVATE to the logged-in user.
 *  - A label is only a label: it never changes who can see a record.
 *  - A user can only star / label a record they are already allowed to see.
 *  - Nothing in the existing document tables is changed.
 *  - 🆕 Nothing is ever hard-deleted here: "delete" only sets is_active = false.
 */
@Slf4j
@Service
public class FavoriteClassificationService {

    private static final int MAX_CLASSIFICATIONS = 50;
    private static final int MAX_FAVORITES = 500;
    private static final int MAX_LABELS_PER_RECORD = 10;
    private static final String DEFAULT_COLOR = "#4f46e5";
    private static final Pattern COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");

    @Autowired private DocFavoriteRepository favoriteRepository;
    @Autowired private DocClassificationRepository classificationRepository;
    @Autowired private DocClassificationLinkRepository linkRepository;
    @Autowired private DocumentHeaderRepository documentHeaderRepository;
    @Autowired private CurrentUser currentUser;

    @Value("${dms.roles.system-admin}")
    private String adminRole;
    @Value("${dms.roles.branch-admin}")
    private String branchAdminRole;

    // ------------------------------------------------------------------ favorites

    /** header ids the user starred (used to colour the stars on the list pages) */
    public List<Integer> favoriteIds() {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        return favoriteRepository.findByEmployeeIdAndActiveTrueOrderByCreatedOnDesc(me.getId())
                .stream().map(DocFavorite::getHeaderId).collect(Collectors.toList());
    }

    @Transactional
    public void addFavorite(Integer headerId) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader h = visibleHeader(me, headerId);
        Optional<DocFavorite> old = favoriteRepository.findByEmployeeIdAndHeaderId(me.getId(), h.getId());
        if (old.isPresent() && Boolean.TRUE.equals(old.get().getActive())) return;   // already there
        if (favoriteRepository.countByEmployeeIdAndActiveTrue(me.getId()) >= MAX_FAVORITES) {
            throw new IllegalArgumentException("You can keep at most " + MAX_FAVORITES + " favorites. Remove some first.");
        }
        // 🆕 if it was un-starred before, switch the same row back on (status change, no new row)
        DocFavorite f = old.orElseGet(DocFavorite::new);
        f.setEmployeeId(me.getId());
        f.setHeaderId(h.getId());
        f.setCreatedOn(LocalDateTime.now());
        f.setActive(true);
        f.setDeletedOn(null);
        favoriteRepository.save(f);
    }

    @Transactional
    public void removeFavorite(Integer headerId) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        // 🆕 soft delete: only the status changes, the row stays in the database
        favoriteRepository.findByEmployeeIdAndHeaderId(me.getId(), headerId).ifPresent(f -> {
            if (Boolean.TRUE.equals(f.getActive())) {
                f.setActive(false);
                f.setDeletedOn(LocalDateTime.now());
                favoriteRepository.save(f);
            }
        });
    }

    /** The dashboard list. classificationId = only favorites that carry this label (optional). */
    public List<FavoriteItem> listFavorites(Long classificationId) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();

        List<DocFavorite> favs = favoriteRepository.findByEmployeeIdAndActiveTrueOrderByCreatedOnDesc(me.getId());
        if (favs.isEmpty()) return List.of();

        Map<Long, DocClassification> myLabels = classificationRepository.findByEmployeeIdAndActiveTrueOrderByNameAsc(me.getId())
                .stream().collect(Collectors.toMap(DocClassification::getId, c -> c));
        Map<Integer, List<LabelDto>> labelsByHeader = new HashMap<>();
        for (DocClassificationLink l : linkRepository.findByEmployeeIdAndActiveTrue(me.getId())) {
            DocClassification c = myLabels.get(l.getClassificationId());
            if (c == null) continue;
            labelsByHeader.computeIfAbsent(l.getHeaderId(), k -> new ArrayList<>())
                    .add(new LabelDto(c.getId(), c.getName(), c.getColor()));
        }

        Map<Integer, DocumentHeader> headers = documentHeaderRepository
                .findAllById(favs.stream().map(DocFavorite::getHeaderId).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(DocumentHeader::getId, h -> h));

        List<FavoriteItem> out = new ArrayList<>();
        for (DocFavorite f : favs) {
            DocumentHeader h = headers.get(f.getHeaderId());
            if (h == null) continue;                              // record was deleted
            if (!canSee(me, h)) continue;                         // lost access: never show it
            if (allFilesDeleted(h)) continue;                     // everything is in the trash
            List<LabelDto> labels = labelsByHeader.getOrDefault(h.getId(), List.of());
            if (classificationId != null && labels.stream().noneMatch(l -> l.id().equals(classificationId))) continue;

            out.add(new FavoriteItem(
                    h.getId(), h.getTitle(), h.getFileNo(), h.getSubject(),
                    h.getCategoryMaster() != null ? h.getCategoryMaster().getName() : null,
                    branchName(h), departmentName(h),
                    h.getApprovalStatus() != null ? h.getApprovalStatus().toString() : null,
                    f.getCreatedOn(), labels));
        }
        return out;
    }

    // ------------------------------------------------------------------ classifications

    public List<ClassificationDto> myClassifications() {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        Map<Long, Long> counts = linkRepository.findByEmployeeIdAndActiveTrue(me.getId()).stream()
                .collect(Collectors.groupingBy(DocClassificationLink::getClassificationId, Collectors.counting()));
        return classificationRepository.findByEmployeeIdAndActiveTrueOrderByNameAsc(me.getId()).stream()
                .map(c -> new ClassificationDto(c.getId(), c.getName(), c.getColor(), counts.getOrDefault(c.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Transactional
    public ClassificationDto create(ClassificationRequest req) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        String name = cleanName(req == null ? null : req.name());
        if (classificationRepository.countByEmployeeIdAndActiveTrue(me.getId()) >= MAX_CLASSIFICATIONS) {
            throw new IllegalArgumentException("You can have at most " + MAX_CLASSIFICATIONS + " classifications.");
        }
        if (classificationRepository.existsByEmployeeIdAndNameIgnoreCaseAndActiveTrue(me.getId(), name)) {
            throw new IllegalArgumentException("You already have a classification named \"" + name + "\".");
        }
        DocClassification c = new DocClassification();
        c.setEmployeeId(me.getId());
        c.setName(name);
        c.setColor(cleanColor(req.color()));
        c.setCreatedOn(LocalDateTime.now());
        c = classificationRepository.save(c);
        return new ClassificationDto(c.getId(), c.getName(), c.getColor(), 0);
    }

    @Transactional
    public ClassificationDto update(Long id, ClassificationRequest req) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        DocClassification c = classificationRepository.findByIdAndEmployeeIdAndActiveTrue(id, me.getId())
                .orElseThrow(() -> new IllegalArgumentException("Classification not found."));
        String name = cleanName(req == null ? null : req.name());
        if (!name.equalsIgnoreCase(c.getName())
                && classificationRepository.existsByEmployeeIdAndNameIgnoreCaseAndActiveTrue(me.getId(), name)) {
            throw new IllegalArgumentException("You already have a classification named \"" + name + "\".");
        }
        c.setName(name);
        c.setColor(cleanColor(req.color()));
        c = classificationRepository.save(c);
        long count = linkRepository.findByEmployeeIdAndClassificationIdAndActiveTrue(me.getId(), c.getId()).size();
        return new ClassificationDto(c.getId(), c.getName(), c.getColor(), count);
    }

    /**
     * 🆕 SOFT delete: the label is only switched off (is_active = false). Nothing is removed
     * from the database. The records themselves are never touched.
     */
    @Transactional
    public void delete(Long id) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        DocClassification c = classificationRepository.findByIdAndEmployeeIdAndActiveTrue(id, me.getId())
                .orElseThrow(() -> new IllegalArgumentException("Classification not found."));
        LocalDateTime now = LocalDateTime.now();
        for (DocClassificationLink l : linkRepository.findByClassificationId(c.getId())) {
            if (Boolean.TRUE.equals(l.getActive())) {
                l.setActive(false);
                l.setDeletedOn(now);
                linkRepository.save(l);
            }
        }
        c.setActive(false);
        c.setDeletedOn(now);
        classificationRepository.save(c);
    }

    /** headerId -> label ids, for the logged-in user (to show the labels on the list pages) */
    public Map<Integer, List<Long>> recordLinks() {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        Map<Integer, List<Long>> map = new HashMap<>();
        for (DocClassificationLink l : linkRepository.findByEmployeeIdAndActiveTrue(me.getId())) {
            map.computeIfAbsent(l.getHeaderId(), k -> new ArrayList<>()).add(l.getClassificationId());
        }
        return map;
    }

    /** Sets the COMPLETE list of labels this user wants on this record. */
    @Transactional
    public void setRecordLabels(Integer headerId, List<Long> classificationIds) {
        Employee me = currentUser.getCurrentEmployeeOrThrow();
        DocumentHeader h = visibleHeader(me, headerId);

        Set<Long> wanted = new LinkedHashSet<>(classificationIds == null ? List.of() : classificationIds);
        if (wanted.size() > MAX_LABELS_PER_RECORD) {
            throw new IllegalArgumentException("A record can have at most " + MAX_LABELS_PER_RECORD + " classifications.");
        }
        Set<Long> mine = classificationRepository.findByEmployeeIdAndActiveTrueOrderByNameAsc(me.getId())
                .stream().map(DocClassification::getId).collect(Collectors.toSet());
        if (!mine.containsAll(wanted)) {
            throw new IllegalArgumentException("One of the classifications does not exist.");
        }

        // 🆕 no rows are deleted: a label that is no longer wanted is switched off,
        //    a label that is wanted again is switched back on (same row).
        LocalDateTime now = LocalDateTime.now();
        Map<Long, DocClassificationLink> existing = new HashMap<>();
        for (DocClassificationLink l : linkRepository.findByEmployeeIdAndHeaderId(me.getId(), h.getId())) {
            existing.put(l.getClassificationId(), l);
        }
        for (DocClassificationLink l : existing.values()) {
            if (!wanted.contains(l.getClassificationId()) && Boolean.TRUE.equals(l.getActive())) {
                l.setActive(false);
                l.setDeletedOn(now);
                linkRepository.save(l);
            }
        }
        for (Long cid : wanted) {
            DocClassificationLink l = existing.get(cid);
            if (l == null) {
                l = new DocClassificationLink();
                l.setClassificationId(cid);
                l.setHeaderId(h.getId());
                l.setEmployeeId(me.getId());
                l.setCreatedOn(now);
            } else if (Boolean.TRUE.equals(l.getActive())) {
                continue;                                   // already on
            }
            l.setActive(true);
            l.setDeletedOn(null);
            linkRepository.save(l);
        }
    }

    // ------------------------------------------------------------------ helpers

    private DocumentHeader visibleHeader(Employee me, Integer headerId) {
        DocumentHeader h = documentHeaderRepository.findById(headerId)
                .orElseThrow(() -> new IllegalArgumentException("Record not found."));
        if (!canSee(me, h)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this record.");
        }
        return h;
    }

    /** Same idea as the rest of the app: admin = all, branch admin = own branch, others = own branch + department. */
    private boolean canSee(Employee me, DocumentHeader h) {
        if (isRole(me, adminRole)) return true;

        Employee owner = h.getEmployee();
        if (owner != null && Objects.equals(owner.getId(), me.getId())) return true;

        Integer myB = me.getBranch() != null ? me.getBranch().getId() : null;
        Integer myD = me.getDepartment() != null ? me.getDepartment().getId() : null;
        if (myB == null) return false;

        boolean inBranch = (h.getBranchMaster() != null && myB.equals(h.getBranchMaster().getId()))
                || (owner != null && owner.getBranch() != null && myB.equals(owner.getBranch().getId()));
        if (isRole(me, branchAdminRole)) return inBranch;

        boolean inDept = myD != null
                && ((h.getDepartmentMaster() != null && myD.equals(h.getDepartmentMaster().getId()))
                || (owner != null && owner.getDepartment() != null && myD.equals(owner.getDepartment().getId())));
        return inBranch && inDept;
    }

    private boolean allFilesDeleted(DocumentHeader h) {
        List<DocumentDetails> d = h.getDocumentDetails();
        return d != null && !d.isEmpty() && d.stream().allMatch(x -> Boolean.TRUE.equals(x.getIsDeleted()));
    }

    private String branchName(DocumentHeader h) {
        if (h.getBranchMaster() != null) return h.getBranchMaster().getName();
        Employee o = h.getEmployee();
        return o != null && o.getBranch() != null ? o.getBranch().getName() : null;
    }

    private String departmentName(DocumentHeader h) {
        if (h.getDepartmentMaster() != null) return h.getDepartmentMaster().getName();
        Employee o = h.getEmployee();
        return o != null && o.getDepartment() != null ? o.getDepartment().getName() : null;
    }

    private boolean isRole(Employee e, String role) {
        return e.getRole() != null && e.getRole().getRole() != null && e.getRole().getRole().equalsIgnoreCase(role);
    }

    private static String cleanName(String raw) {
        String n = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new IllegalArgumentException("Please enter a name.");
        if (n.length() > 60) throw new IllegalArgumentException("The name is too long (maximum 60 characters).");
        return n;
    }

    private static String cleanColor(String raw) {
        if (raw == null || raw.isBlank()) return DEFAULT_COLOR;
        String c = raw.trim();
        if (!COLOR.matcher(c).matches()) throw new IllegalArgumentException("Colour must look like #4f46e5.");
        return c;
    }
}