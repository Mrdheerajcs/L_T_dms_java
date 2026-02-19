package com.dmsBackend.ArchiveWithLTO9;

import com.dmsBackend.entity.ActionTypeForReport;
import com.dmsBackend.entity.DocumentDetails;
import com.dmsBackend.entity.RetentionPolicy;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.RetentionPolicyRepository;
import com.dmsBackend.response.CartridgeInfo;
import com.dmsBackend.service.DocumentActivityReportService;
import com.dmsBackend.utils.CurrentUser;
import com.dmsBackend.utils.DetectCurrCartridge;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Map;

@Service
@Slf4j
public class LocalFileTransferService {

    @Value("${document.storage.path}")
    private String acStoragePath;

    @Value("${document.storage.base.path}")
    private String baseStoragePath;
    @Value("${current.ltfs.drive}")
    private String currentLtfsDrive;

    @Autowired
    private RetentionPolicyRepository retentionPolicyRepository;
    @Autowired
    private EmployeeRepository employeeRepository;


    @Autowired
    private DocumentActivityReportService documentActivityReportService;




    public void archive(DocumentDetails detail, Long job) {

        // current cartridge
        CartridgeInfo cartridgeInfo = DetectCurrCartridge.detect(currentLtfsDrive);

        log.info("current cartridge info: " + cartridgeInfo.getCartridge());

        try {
            String dbPath = detail.getPath();

            Path source = Paths.get(dbPath);
            if (!source.isAbsolute()) {
                source = Paths.get(acStoragePath).resolve(dbPath).normalize();
            }

            if (!Files.exists(source)) {
                throw new RuntimeException("Source file not found: " + source);
            }

            Path basePath = Paths.get(baseStoragePath).normalize();
            Path relativePath = basePath.relativize(source);
            String LTO_ROOT = currentLtfsDrive + "/FTP";

            Path target = Paths.get(LTO_ROOT).normalize()
                    .resolve(relativePath)
                    .normalize();

            Files.createDirectories(target.getParent());

            // ✅ COPY ONLY (NO DELETE)
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);

            // ✅ DB FLAGS
            detail.setArchivedPath(target.toString());
            detail.setLtoArchived(true);
            detail.setArchive(true);
            detail.setLtoArchivedOn(LocalDateTime.now());
            detail.setLtoStatus("ARCHIVED");
            detail.setLtoFailureReason(null);
            detail.setCartridgeId(cartridgeInfo.getCartridge());
            detail.setLtoJobId(String.valueOf(job));

            log.info("✅ Archived COPY → {}", target);

            // Delete the source file after successful transfer
            Files.delete(source);
            log.info("✅ Deleted source file: {}", source);

            RetentionPolicy policy = retentionPolicyRepository.findById(job).get();
            policy.setArchiveStatus(LtoRetentionJob.JobStatus.COMPLETED.name());

            documentActivityReportService.logAction(
                    detail.getDocumentHeader(),
                    detail,
                    ActionTypeForReport.ARCHIVE,
                    "REQUESTED",
                    employeeRepository.findById(policy.getCreatedBy()).get(),
                    null,
                    Map.of(
                            "location", target
                    )
            );
        } catch (Exception ex) {
            log.error("❌ Archive failed for Detail ID={}", detail.getId(), ex);
            detail.setLtoStatus("FAILED");
            detail.setLtoFailureReason(ex.getMessage());
            throw new RuntimeException(ex.getMessage());
        }
    }

}
