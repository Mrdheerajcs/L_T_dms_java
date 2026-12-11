package com.dmsBackend.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Body of POST /api/documents/paste
 *
 * mode            COPY or MOVE
 * headerIds       the records picked on the screen (use this OR the folder fields)
 * sourceCategoryId (+ optional sourceBranchId / sourceDepartmentId)
 *                 "copy the whole folder": every approved record of that category
 * categoryId      destination category (required)
 * branchId        destination branch      (only admins may choose; others are forced to their own)
 * departmentId    destination department  (admin + branch admin may choose; others forced to their own)
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class PasteRequest {
    private String mode;
    private List<Integer> headerIds;

    private Integer sourceCategoryId;
    private Integer sourceBranchId;
    private Integer sourceDepartmentId;

    private Integer categoryId;
    private Integer branchId;
    private Integer departmentId;
}
