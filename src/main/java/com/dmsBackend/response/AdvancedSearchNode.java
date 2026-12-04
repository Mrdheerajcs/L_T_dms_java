package com.dmsBackend.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * One piece of an advanced search. It is either
 *   - a GROUP  (a bracket): has "logic" (AND / OR) and "children", or
 *   - a CONDITION: has "field", "op", "value" (and "metaKey" when field = metadata).
 *
 * Example:  Category is Resumes AND (Title contains manual OR Machine = M1)
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdvancedSearchNode {

    private String type;                       // GROUP | CONDITION
    private String logic;                      // AND | OR   (groups only)
    private List<AdvancedSearchNode> children; // groups only

    private String field;    // fileNo, title, subject, version, category, branch, department, metadata
    private String op;       // contains, notContains, equals, startsWith, is, isNot
    private String value;
    private String metaKey;  // only when field = metadata

    private String display;  // label shown on screen (e.g. category name). Not used for searching.
}
