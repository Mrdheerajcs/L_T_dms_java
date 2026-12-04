package com.dmsBackend.service;

import com.dmsBackend.response.OperatorManualResponse;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

public interface OperatorManualService {

    /** All manuals the owner has published, with only their APPROVED files. */
    List<OperatorManualResponse> listPublishedManuals();

    /** Owner publishes an (already approved) document to operators. */
    OperatorManualResponse publish(Integer headerId, HttpServletRequest request);

    /** Owner withdraws a manual from operators. */
    void unpublish(Integer headerId, HttpServletRequest request);
}
