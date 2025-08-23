package com.dmsBackend.ArchiveCodes;

import jakarta.transaction.Transactional;

import java.io.File;
import java.io.IOException;
import java.util.List;

public interface ArchiveService {
    @Transactional
    void executeDueArchives();

    File generateArchiveZip(Long jobId) throws IOException;

    List<ArchiveJobDTO> getArchiveJobs(Integer branchId, Integer deptId, ArchiveJob.Status status);
}
