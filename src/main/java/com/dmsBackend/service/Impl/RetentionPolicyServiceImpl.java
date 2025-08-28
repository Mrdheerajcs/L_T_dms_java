package com.dmsBackend.service.Impl;

import com.dmsBackend.ArchiveCodes.ArchiveJob;
import com.dmsBackend.ArchiveCodes.ArchiveJobRepository;
import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.NewRetentionPolicyRequest;
import com.dmsBackend.response.RetentionPolicyRequest;
import com.dmsBackend.service.RetentionPolicyService;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class RetentionPolicyServiceImpl implements RetentionPolicyService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final ArchiveJobRepository archiveJobRepository;

    @Autowired
    private BranchMasterRepository branchMasterRepository;

    @Autowired
    private DepartmentMasterRepository departmentMasterRepository;

    public RetentionPolicyServiceImpl(
            RetentionPolicyRepository retentionPolicyRepository,
            ArchiveJobRepository archiveJobRepository) {
        this.retentionPolicyRepository = retentionPolicyRepository;
        this.archiveJobRepository = archiveJobRepository;

        log.info("RetentionPolicyServiceImpl initialized - Automatic scheduling should be active");
    }


    @Override
    @Transactional
    public RetentionPolicy NewCreatePolicy(NewRetentionPolicyRequest newRequest) {
        validatePolicyPeriod(newRequest, null);

        RetentionPolicy policy = mapToNewEntity(new RetentionPolicy(), newRequest);
        RetentionPolicy savedPolicy = retentionPolicyRepository.save(policy); // save first

        ArchiveJob job = ArchiveJob.builder()
                .retentionPolicy(savedPolicy)
                .policyType(savedPolicy.getPolicyType().name())
                .fromDate(savedPolicy.getFromdate())
                .toDate(savedPolicy.getTodate())
                .createdOn(LocalDateTime.now())
                .description(savedPolicy.getDescription())
                .branch(savedPolicy.getBranch())
                .department(savedPolicy.getDepartment())
                .archiveDateTime(savedPolicy.getRetentionDateTime())
                .archiveName(savedPolicy.getArchiveName())
                .status(ArchiveJob.Status.WAITING)
                .build();

        archiveJobRepository.save(job);

        return savedPolicy;
    }

    @Override
    public List<RetentionPolicy> findAll() {
        List<RetentionPolicy> policies = retentionPolicyRepository.findAll();

        LocalDateTime now = LocalDateTime.now();

        return policies.stream()
                .sorted(Comparator
                        .comparing((RetentionPolicy r) -> !r.getIsActive())
                        .thenComparing(r -> {
                            LocalDateTime dt = r.getRetentionDateTime();
                            return dt == null ? Long.MAX_VALUE : Math.abs(Duration.between(now, dt).toMillis());
                        })
                )
                .toList();
    }


    @Override
    @Transactional
    public RetentionPolicy updateNewPolicy(Long id, NewRetentionPolicyRequest req) {
        validatePolicyPeriod(req, id);

        RetentionPolicy existing = retentionPolicyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Policy not found with id: " + id));

        existing.setDescription(req.getDescription());

        if (req.getFromdate() != null) {
            existing.setFromdate(req.getFromdate().withHour(0).withMinute(0).withSecond(0).withNano(0));
        }
        if (req.getTodate() != null) {
            existing.setTodate(req.getTodate().withHour(23).withMinute(59).withSecond(59).withNano(0));
        }

        existing.setRetentionDate(req.getRetentionDate());
        existing.setRetentionTime(req.getRetentionTime());
        existing.setIsActive(req.getIsActive());
        existing.setPolicyType(req.getPolicyType());

        existing.setBranch(req.getBranchId() == null ? null :
                branchMasterRepository.findById(Math.toIntExact(req.getBranchId())).orElse(null));
        existing.setDepartment(req.getDepartmentId() == null ? null :
                departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId())).orElse(null));

        existing.setUpdatedOn(LocalDateTime.now());

        RetentionPolicy updatedPolicy = retentionPolicyRepository.save(existing);

        ArchiveJob job = archiveJobRepository.findByRetentionPolicyId(updatedPolicy.getId());
        if (job != null) {
            job.setPolicyType(updatedPolicy.getPolicyType().name());
            job.setFromDate(updatedPolicy.getFromdate());
            job.setToDate(updatedPolicy.getTodate());
            job.setDescription(updatedPolicy.getDescription());
            job.setBranch(updatedPolicy.getBranch());
            job.setDepartment(updatedPolicy.getDepartment());
            job.setArchiveDateTime(updatedPolicy.getRetentionDateTime());
            job.setStatus(ArchiveJob.Status.WAITING);
            archiveJobRepository.save(job);
        }

        return updatedPolicy;
    }


    private String generateRetentionName(NewRetentionPolicyRequest req) {
        String period = "";
        if (req.getFromdate() != null && req.getTodate() != null) {
            DateTimeFormatter startFmt = DateTimeFormatter.ofPattern("ddMMMyyyy");
            DateTimeFormatter endFmt   = DateTimeFormatter.ofPattern("ddMMMyyyy");

            period = req.getFromdate().format(startFmt) + "-" + req.getTodate().format(endFmt);
        } else if (req.getFromdate() != null) {
            period = req.getFromdate().format(DateTimeFormatter.ofPattern("ddMMMyyyy"));
        } else if (req.getTodate() != null) {
            period = req.getTodate().format(DateTimeFormatter.ofPattern("ddMMMyyyy"));
        }

        String branchName = "AllBr";
        if (req.getBranchId() != null) {
            BranchMaster branch = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                    .orElse(null);
            if (branch != null && branch.getName() != null) {
                branchName = branch.getName().replaceAll("\\s+", "") + "Br";
            }
        }

        String deptName = "AllDept";
        if (req.getDepartmentId() != null) {
            DepartmentMaster dept = departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId()))
                    .orElse(null);
            if (dept != null && dept.getName() != null) {
                deptName = dept.getName().replaceAll("\\s+", "");
            }
        }

        return "ARCH_" + period + "_" + branchName + "_" + deptName;
    }

    private RetentionPolicy mapToNewEntity(RetentionPolicy policy, NewRetentionPolicyRequest req) {
        policy.setDescription(req.getDescription());

        if (req.getFromdate() != null) {
            LocalDateTime from = req.getFromdate()
                    .withHour(0).withMinute(0).withSecond(0).withNano(0);
            policy.setFromdate(from);
        }

        if (req.getTodate() != null) {
            LocalDateTime to = req.getTodate()
                    .withHour(23).withMinute(59).withSecond(59).withNano(0);
            policy.setTodate(to);
        }

        policy.setRetentionDate(req.getRetentionDate());
        policy.setRetentionTime(req.getRetentionTime());
        policy.setIsActive(req.getIsActive());
        policy.setPolicyType(req.getPolicyType());

        if (req.getBranchId() != null) {
            BranchMaster branchObj = branchMasterRepository.findById(Math.toIntExact(req.getBranchId()))
                    .orElse(null);
            policy.setBranch(branchObj);
        } else {
            policy.setBranch(null);
        }

        if (req.getDepartmentId() != null) {
            DepartmentMaster department = departmentMasterRepository.findById(Math.toIntExact(req.getDepartmentId()))
                    .orElse(null);
            policy.setDepartment(department);
        } else {
            policy.setDepartment(null);
        }

        policy.setCategory(null);

        String generatedName = generateRetentionName(req);
        policy.setArchiveName(generatedName);
        return policy;
    }

    private static final DateTimeFormatter PERIOD_FMT =
            DateTimeFormatter.ofPattern("dd MMMM yyyy 'at' HH:mm");

    private void validatePolicyPeriod(NewRetentionPolicyRequest req, Long excludeId) {
        // Normalize to day start/end
        LocalDateTime from = req.getFromdate()
                .withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime to = req.getTodate()
                .withHour(23).withMinute(59).withSecond(59).withNano(0);

        List<RetentionPolicy> conflicts = retentionPolicyRepository.findOverlappingPolicies(
                req.getPolicyType(),
                from, to,
                req.getBranchId(),
                req.getDepartmentId(),
                excludeId
        );

        if (!conflicts.isEmpty()) {
            RetentionPolicy existing = conflicts.get(0); // show first conflict
            String newPeriod = from.format(PERIOD_FMT) + " TO " + to.format(PERIOD_FMT);
            String existingPeriod = existing.getFromdate().format(PERIOD_FMT)
                    + " TO " + existing.getTodate().format(PERIOD_FMT);

            String statusMsg = Boolean.TRUE.equals(existing.getIsActive())
                    ? "when already archive is on waiting stage"
                    : "when already archived completed";

            throw new IllegalArgumentException(
                    "Something went wrong: In \"" + newPeriod + "\" overlaps with existing \"" +
                            existingPeriod + "\" period " + statusMsg
            );
        }
    }


}
