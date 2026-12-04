package com.dmsBackend.response;

import com.dmsBackend.entity.DocumentHeader;
import lombok.Data;

import java.util.List;

/** One page of advanced-search results. */
@Data
public class AdvancedSearchPage {
    private List<DocumentHeader> content;
    private long totalElements;
    private int totalPages;
    private int page;
    private int size;
}
