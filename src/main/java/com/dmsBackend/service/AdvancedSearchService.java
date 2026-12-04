package com.dmsBackend.service;

import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.DocumentHeader;
import com.dmsBackend.entity.DocumentMetadata;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.DocumentHeaderRepository;
import com.dmsBackend.response.AdvancedSearchNode;
import com.dmsBackend.response.AdvancedSearchPage;
import com.dmsBackend.response.AdvancedSearchRequest;
import com.dmsBackend.utils.CurrentUser;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Nested search: (A AND B) OR (C AND (D OR E)) ...
 *
 * - Never changes the old /search endpoint.
 * - Only fields in the lists below can be searched (nothing from the browser is put into the query as text).
 * - Branch / department limits are applied here on the server, based on the logged-in user's role.
 */
@Service
@Slf4j
public class AdvancedSearchService {

    public static final int MAX_DEPTH = 4;          // main group + 3 levels of brackets
    public static final int MAX_CONDITIONS = 20;
    public static final int MAX_VALUE_LENGTH = 200;
    public static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> TEXT_FIELDS = Set.of("fileNo", "title", "subject", "version");
    private static final Set<String> ID_FIELDS = Set.of("category", "branch", "department");
    private static final Set<String> TEXT_OPS = Set.of("contains", "notContains", "equals", "startsWith");
    private static final Set<String> ID_OPS = Set.of("is", "isNot");
    private static final Set<String> META_OPS = Set.of("contains", "equals");

    @Autowired
    private DocumentHeaderRepository documentHeaderRepository;

    @Autowired
    private CurrentUser currentUser;

    @Value("${dms.roles.system-admin}")
    private String adminRole;

    @Value("${dms.roles.branch-admin}")
    private String branchAdminRole;

    // ------------------------------------------------------------------
    // public
    // ------------------------------------------------------------------
    public AdvancedSearchPage search(AdvancedSearchRequest request) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        if (request == null) {
            throw bad("The search is empty.");
        }
        AdvancedSearchNode root = request.getRoot();
        validate(root);

        int size = Math.max(1, Math.min(request.getSize() <= 0 ? 10 : request.getSize(), MAX_PAGE_SIZE));
        int page = Math.max(0, request.getPage());

        Specification<DocumentHeader> spec = (r, q, cb) -> {
            Predicate tree = build(root, r, q, cb);
            Predicate scope = scope(emp, r, cb);
            return scope == null ? tree : cb.and(scope, tree);
        };

        // the database returns only the requested page (plus the total count)
        Page<DocumentHeader> result = documentHeaderRepository.findAll(
                spec,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdOn").and(Sort.by(Sort.Direction.DESC, "id"))));

        AdvancedSearchPage out = new AdvancedSearchPage();
        out.setContent(result.getContent());
        out.setTotalElements(result.getTotalElements());
        out.setTotalPages(result.getTotalPages());
        out.setPage(page);
        out.setSize(size);

        log.info("SUCCESS → Advanced search | page={} size={} total={} user={}",
                page, size, result.getTotalElements(), emp.getId());
        return out;
    }

    /** Throws IllegalArgumentException with a readable message when the search is not acceptable. */
    public void validate(AdvancedSearchNode root) {
        validateNode(root, 1, new int[]{0});
    }

    // ------------------------------------------------------------------
    // validation
    // ------------------------------------------------------------------
    private void validateNode(AdvancedSearchNode n, int depth, int[] conditionCount) {
        if (n == null) {
            throw bad("The search is empty.");
        }

        if (isGroup(n)) {
            if (depth > MAX_DEPTH) {
                throw bad("Too many brackets inside brackets (maximum " + (MAX_DEPTH - 1) + ").");
            }
            if (n.getChildren() == null || n.getChildren().isEmpty()) {
                throw bad("A bracket has no conditions inside it.");
            }
            String logic = n.getLogic();
            if (logic != null && !logic.equalsIgnoreCase("AND") && !logic.equalsIgnoreCase("OR")) {
                throw bad("Logic must be AND or OR.");
            }
            for (AdvancedSearchNode child : n.getChildren()) {
                validateNode(child, depth + 1, conditionCount);
            }
            return;
        }

        if (++conditionCount[0] > MAX_CONDITIONS) {
            throw bad("Too many conditions (maximum " + MAX_CONDITIONS + ").");
        }

        String field = n.getField();
        String op = n.getOp();
        String value = n.getValue() == null ? "" : n.getValue().trim();

        if (field == null) {
            throw bad("A condition has no field.");
        }
        if (TEXT_FIELDS.contains(field)) {
            if (!TEXT_OPS.contains(op)) throw bad("Wrong operator for " + field + ".");
        } else if (ID_FIELDS.contains(field)) {
            if (!ID_OPS.contains(op)) throw bad("Wrong operator for " + field + ".");
            try {
                Integer.valueOf(value);
            } catch (NumberFormatException e) {
                throw bad("Please choose a value for " + field + ".");
            }
        } else if ("metadata".equals(field)) {
            if (!META_OPS.contains(op)) throw bad("Wrong operator for metadata.");
            if (n.getMetaKey() == null || n.getMetaKey().trim().isEmpty()) {
                throw bad("A metadata condition needs a key.");
            }
            if (n.getMetaKey().trim().length() > MAX_VALUE_LENGTH) throw bad("Metadata key is too long.");
        } else {
            throw bad("Unknown search field: " + field);
        }

        if (value.isEmpty()) {
            throw bad("Every condition needs a value.");
        }
        if (value.length() > MAX_VALUE_LENGTH) {
            throw bad("A value is too long (maximum " + MAX_VALUE_LENGTH + " characters).");
        }
    }

    // ------------------------------------------------------------------
    // query building
    // ------------------------------------------------------------------
    private Predicate build(AdvancedSearchNode n, Root<DocumentHeader> r, CriteriaQuery<?> q, CriteriaBuilder cb) {
        if (isGroup(n)) {
            List<Predicate> parts = new ArrayList<>();
            for (AdvancedSearchNode child : n.getChildren()) {
                parts.add(build(child, r, q, cb));
            }
            Predicate[] arr = parts.toArray(new Predicate[0]);
            return "OR".equalsIgnoreCase(n.getLogic()) ? cb.or(arr) : cb.and(arr);
        }
        return condition(n, r, q, cb);
    }

    private Predicate condition(AdvancedSearchNode n, Root<DocumentHeader> r, CriteriaQuery<?> q, CriteriaBuilder cb) {
        String field = n.getField();
        String op = n.getOp();
        String v = n.getValue().trim().toLowerCase();
        boolean negative = "notContains".equals(op);
        String positiveOp = negative ? "contains" : op;

        // ---- file no / title / subject
        if ("fileNo".equals(field) || "title".equals(field) || "subject".equals(field)) {
            Path<String> col = r.get(field);
            Predicate pos = positiveText(cb.lower(col), positiveOp, v, cb);
            return negative ? cb.or(cb.isNull(col), cb.not(pos)) : pos;
        }

        // ---- version (lives on the attached files)
        if ("version".equals(field)) {
            Subquery<Integer> sq = q.subquery(Integer.class);
            Root<DocumentDetails> dd = sq.from(DocumentDetails.class);
            Predicate pos = positiveText(cb.lower(dd.<String>get("version")), positiveOp, v, cb);
            sq.select(cb.literal(1)).where(cb.equal(dd.get("documentHeader"), r), pos);
            Predicate exists = cb.exists(sq);
            return negative ? cb.not(exists) : exists;
        }

        // ---- category / branch / department
        if (ID_FIELDS.contains(field)) {
            String attr = "category".equals(field) ? "categoryMaster"
                    : "branch".equals(field) ? "branchMaster" : "departmentMaster";
            Join<DocumentHeader, Object> j = r.join(attr, JoinType.LEFT);
            Integer id = Integer.valueOf(n.getValue().trim());
            return "is".equals(op)
                    ? cb.equal(j.get("id"), id)
                    : cb.or(cb.isNull(j.get("id")), cb.notEqual(j.get("id"), id));
        }

        // ---- metadata key + value
        Subquery<Long> sq = q.subquery(Long.class);
        Root<DocumentMetadata> m = sq.from(DocumentMetadata.class);
        Predicate valuePredicate = positiveText(cb.lower(m.<String>get("metaValue")), op, v, cb);
        sq.select(m.<Long>get("id")).where(
                cb.equal(m.get("documentHeader"), r),
                cb.equal(cb.lower(m.<String>get("metaKey")), n.getMetaKey().trim().toLowerCase()),
                valuePredicate);
        return cb.exists(sq);
    }

    private Predicate positiveText(Expression<String> lowered, String op, String v, CriteriaBuilder cb) {
        switch (op) {
            case "equals":
                return cb.equal(lowered, v);
            case "startsWith":
                return cb.like(lowered, v + "%");
            default: // contains
                return cb.like(lowered, "%" + v + "%");
        }
    }

    /**
     * Same limits the Search screen applies in the browser, but enforced on the server:
     *   ADMIN              -> no limit
     *   BRANCH ADMIN       -> own branch only
     *   everyone else      -> own branch + own department
     */
    private Predicate scope(Employee emp, Root<DocumentHeader> r, CriteriaBuilder cb) {
        String role = (emp.getRole() != null) ? emp.getRole().getRole() : null;
        if (role != null && role.equalsIgnoreCase(adminRole)) {
            return null;
        }
        if (emp.getBranch() == null) {
            return cb.disjunction();   // no branch -> sees nothing (safe default)
        }

        List<Predicate> limits = new ArrayList<>();
        limits.add(cb.equal(r.join("branchMaster", JoinType.LEFT).get("id"), emp.getBranch().getId()));

        boolean branchAdmin = role != null && role.equalsIgnoreCase(branchAdminRole);
        if (!branchAdmin && emp.getDepartment() != null) {
            limits.add(cb.equal(r.join("departmentMaster", JoinType.LEFT).get("id"), emp.getDepartment().getId()));
        }
        return cb.and(limits.toArray(new Predicate[0]));
    }

    private boolean isGroup(AdvancedSearchNode n) {
        return "GROUP".equalsIgnoreCase(n.getType()) || (n.getType() == null && n.getChildren() != null);
    }

    private IllegalArgumentException bad(String message) {
        return new IllegalArgumentException(message);
    }
}
