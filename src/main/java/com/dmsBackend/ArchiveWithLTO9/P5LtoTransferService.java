package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.DocumentDetails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class P5LtoTransferService {

    private final P5ClientService p5;

    public P5LtoTransferService(P5ClientService p5) {
        this.p5 = p5;
    }

    public String archive(DocumentDetails detail) {

        String jobName = "DOC_" + detail.getId();
        String sourcePath = detail.getPath();

        String jobId = p5.createArchiveJob(jobName, sourcePath);
        p5.startJob(jobId);

        return jobId;
    }
}
