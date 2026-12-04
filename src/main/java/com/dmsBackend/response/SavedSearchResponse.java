package com.dmsBackend.response;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.sql.Timestamp;

@Data
public class SavedSearchResponse {
    private Long id;
    private String kind;          // SAVED | HISTORY
    private String name;
    private String searchType;    // SIMPLE | ADVANCED
    private JsonNode criteria;
    private Timestamp createdOn;
}
