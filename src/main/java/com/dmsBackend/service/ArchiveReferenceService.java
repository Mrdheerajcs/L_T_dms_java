package com.dmsBackend.service;

import com.dmsBackend.entity.ArchiveReference;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

public interface ArchiveReferenceService {

    ArchiveReference archiveDocument(Integer documentDetailId);

    void retrieveArchivedDocument(Long archiveReferenceId, HttpServletResponse response) throws IOException;

    List<ArchiveReference> getArchiveReferencesByBranch(Integer branchId);

    List<ArchiveReference> getArchiveReferencesByDepartment(Integer departmentId);

    List<ArchiveReference> getArchiveReferencesByDepartmentAndDateRange(
            Integer departmentId, LocalDateTime fromDate, LocalDateTime toDate);

    List<ArchiveReference> getAllArchiveReferences();

    // New methods for two-tier archival
    void moveToSecondaryArchive(ArchiveReference archiveReference) throws IOException;

    List<ArchiveReference> getPrimaryArchiveReferences();

    List<ArchiveReference> getSecondaryArchiveReferences();

    void processRetentionPolicyForArchives();
}
