package com.dmsBackend.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/** Body of POST /api/documents/search/advanced : the search tree + which page is wanted. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdvancedSearchRequest {
    private AdvancedSearchNode root;
    private int page;   // 0 = first page
    private int size;   // rows per page (server keeps it between 1 and 100)
}
