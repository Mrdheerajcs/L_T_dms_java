package com.dmsBackend.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SavedSearchRequest {
    private String name;          // needed only when saving with a name
    private String searchType;    // SIMPLE | ADVANCED
    private JsonNode criteria;    // the search itself (any JSON object)
}
