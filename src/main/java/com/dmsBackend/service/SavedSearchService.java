package com.dmsBackend.service;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.SavedSearch;
import com.dmsBackend.repository.SavedSearchRepository;
import com.dmsBackend.response.AdvancedSearchNode;
import com.dmsBackend.response.SavedSearchRequest;
import com.dmsBackend.response.SavedSearchResponse;
import com.dmsBackend.utils.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;

/**
 * "My saved searches" and "Recent searches".
 * Every search belongs to one employee; nobody can read or delete another person's.
 */
@Service
@Slf4j
public class SavedSearchService {

    public static final String SAVED = "SAVED";
    public static final String HISTORY = "HISTORY";

    private static final int MAX_SAVED = 50;
    private static final int MAX_HISTORY = 10;
    private static final int MAX_JSON = 8000;

    @Autowired
    private SavedSearchRepository savedSearchRepository;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdvancedSearchService advancedSearchService;

    // ------------------------------------------------------------------
    public List<SavedSearchResponse> list(String kind) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        String k = HISTORY.equalsIgnoreCase(kind) ? HISTORY : SAVED;
        return savedSearchRepository
                .findByEmployeeIdAndKindOrderByCreatedOnDescIdDesc(emp.getId(), k)
                .stream().map(this::toResponse).toList();
    }

    // ------------------------------------------------------------------
    @Transactional
    public SavedSearchResponse save(SavedSearchRequest req) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();

        String name = req.getName() == null ? "" : req.getName().trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Please enter a name for this search.");
        if (name.length() > 100) throw new IllegalArgumentException("The name is too long (maximum 100 characters).");

        String type = normalizeType(req.getSearchType());
        String json = checkedJson(type, req.getCriteria());

        if (savedSearchRepository.countByEmployeeIdAndKind(emp.getId(), SAVED) >= MAX_SAVED) {
            throw new IllegalArgumentException("You can keep up to " + MAX_SAVED + " saved searches. Please delete one first.");
        }
        if (savedSearchRepository.existsByEmployeeIdAndKindAndNameIgnoreCase(emp.getId(), SAVED, name)) {
            throw new IllegalArgumentException("A saved search with this name already exists.");
        }

        SavedSearch row = new SavedSearch();
        row.setEmployeeId(emp.getId());
        row.setKind(SAVED);
        row.setName(name);
        row.setSearchType(type);
        row.setCriteriaJson(json);
        row.setCreatedOn(new Timestamp(System.currentTimeMillis()));
        return toResponse(savedSearchRepository.save(row));
    }

    // ------------------------------------------------------------------
    /** Called after every successful search. Keeps the last 10, moves repeats to the top. */
    @Transactional
    public void addHistory(SavedSearchRequest req) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        String type = normalizeType(req.getSearchType());
        String json = checkedJson(type, req.getCriteria());

        List<SavedSearch> existing = savedSearchRepository
                .findByEmployeeIdAndKindOrderByCreatedOnDescIdDesc(emp.getId(), HISTORY);

        // same search again -> remove the old copy (the new one goes on top)
        for (SavedSearch old : existing) {
            if (old.getSearchType().equals(type) && old.getCriteriaJson().equals(json)) {
                savedSearchRepository.delete(old);
            }
        }

        SavedSearch row = new SavedSearch();
        row.setEmployeeId(emp.getId());
        row.setKind(HISTORY);
        row.setSearchType(type);
        row.setCriteriaJson(json);
        row.setCreatedOn(new Timestamp(System.currentTimeMillis()));
        savedSearchRepository.save(row);

        // keep only the newest MAX_HISTORY
        List<SavedSearch> all = savedSearchRepository
                .findByEmployeeIdAndKindOrderByCreatedOnDescIdDesc(emp.getId(), HISTORY);
        for (int i = MAX_HISTORY; i < all.size(); i++) {
            savedSearchRepository.delete(all.get(i));
        }
    }

    // ------------------------------------------------------------------
    @Transactional
    public void delete(Long id) {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        SavedSearch row = savedSearchRepository.findByIdAndEmployeeId(id, emp.getId())
                .orElseThrow(() -> new IllegalArgumentException("Search not found."));
        savedSearchRepository.delete(row);
    }

    @Transactional
    public void clearHistory() {
        Employee emp = currentUser.getCurrentEmployeeOrThrow();
        savedSearchRepository.deleteAll(
                savedSearchRepository.findByEmployeeIdAndKindOrderByCreatedOnDescIdDesc(emp.getId(), HISTORY));
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------
    private String normalizeType(String type) {
        if ("ADVANCED".equalsIgnoreCase(type)) return "ADVANCED";
        if ("SIMPLE".equalsIgnoreCase(type)) return "SIMPLE";
        throw new IllegalArgumentException("Unknown search type.");
    }

    private String checkedJson(String type, JsonNode criteria) {
        if (criteria == null || !criteria.isObject()) {
            throw new IllegalArgumentException("There is no search to save.");
        }
        if ("ADVANCED".equals(type)) {
            try {
                AdvancedSearchNode node = objectMapper.treeToValue(criteria, AdvancedSearchNode.class);
                advancedSearchService.validate(node);      // same rules as running it
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("This advanced search is not valid.");
            }
        }
        try {
            String json = objectMapper.writeValueAsString(criteria);
            if (json.length() > MAX_JSON) {
                throw new IllegalArgumentException("This search is too large to save.");
            }
            return json;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("This search could not be saved.");
        }
    }

    private SavedSearchResponse toResponse(SavedSearch row) {
        SavedSearchResponse r = new SavedSearchResponse();
        r.setId(row.getId());
        r.setKind(row.getKind());
        r.setName(row.getName());
        r.setSearchType(row.getSearchType());
        r.setCreatedOn(row.getCreatedOn());
        try {
            r.setCriteria(objectMapper.readTree(row.getCriteriaJson()));
        } catch (JsonProcessingException e) {
            log.warn("Saved search {} has unreadable criteria", row.getId());
        }
        return r;
    }
}
