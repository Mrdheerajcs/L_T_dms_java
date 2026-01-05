package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.LanguageMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.LanguageMasterRepository;
import com.dmsBackend.response.LanguageMasterRequest;
import com.dmsBackend.service.LanguageMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LanguageMasterServiceImpl implements LanguageMasterService {

    @Autowired
    private LanguageMasterRepository languageMasterRepository;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private AuditLogUtil auditLogUtil;

    // ================= CREATE =================
    @Override
    public LanguageMaster saveLanguageMaster(LanguageMasterRequest request,
                                             HttpServletRequest httpRequest) {

        // Duplicate check
        Optional<LanguageMaster> existing =
                languageMasterRepository.findByCodeAndIsActiveTrue(request.getCode());

        if (existing.isPresent()) {
            throw new IllegalArgumentException("Language code already exists");
        }

        LanguageMaster languageMaster = new LanguageMaster();
        languageMaster.setCode(request.getCode());
        languageMaster.setName(request.getName());
        languageMaster.setIsActive(true);
        languageMaster.setCreatedOn(Helper.getCurrentTimeStamp());
        languageMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        try {
            LanguageMaster saved = languageMasterRepository.save(languageMaster);

            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "LanguageMaster",
                    "Create",
                    "Success",
                    saved.getId().intValue(),
                    saved.getName(),
                    saved.getId().intValue(),
                    Map.of(
                            "code", saved.getCode(),
                            "name", saved.getName()
                    ),
                    httpRequest
            );

            return saved;

        } catch (Exception ex) {

            auditLogUtil.logAction(
                    currentUser.getCurrentEmployeeOrThrow(),
                    "LanguageMaster",
                    "Create",
                    "Failure",
                    null,
                    request.getName(),
                    null,
                    Map.of("error", ex.getMessage()),
                    httpRequest
            );

            throw ex;
        }
    }

    // ================= UPDATE =================
    @Override
    public LanguageMaster updateLanguageMaster(LanguageMasterRequest request,
                                               Long id,
                                               HttpServletRequest httpRequest) {

        LanguageMaster existing = languageMasterRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("LanguageMaster", "id", id));

        // Duplicate check if code changed
        if (!existing.getCode().equals(request.getCode())) {
            Optional<LanguageMaster> duplicate =
                    languageMasterRepository.findByCodeAndIsActiveTrue(request.getCode());
            if (duplicate.isPresent()) {
                throw new IllegalArgumentException("Language code already exists");
            }
        }

        Map<String, Object> previousData = Map.of(
                "code", existing.getCode(),
                "name", existing.getName()
        );

        existing.setCode(request.getCode());
        existing.setName(request.getName());
        existing.setUpdatedOn(Helper.getCurrentTimeStamp());

        LanguageMaster updated = languageMasterRepository.save(existing);

        auditLogUtil.logAction(
                currentUser.getCurrentEmployeeOrThrow(),
                "LanguageMaster",
                "Update",
                "Success",
                updated.getId().intValue(),
                updated.getName(),
                updated.getId().intValue(),
                previousData,
                httpRequest
        );

        return updated;
    }

    // ================= GET ALL =================
    @Override
    public List<LanguageMaster> findAllLanguageMaster(int flag) {
        return flag == 1
                ? languageMasterRepository.findByIsActiveTrue()
                : languageMasterRepository.findAll();
    }

    // ================= GET BY ID =================
    @Override
    public LanguageMaster findLanguageMasterById(Long id) {
        return languageMasterRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("LanguageMaster", "id", id));
    }

    // ================= STATUS UPDATE =================
    @Override
    public LanguageMaster updateStatus(Long id,
                                       Boolean isActive,
                                       HttpServletRequest request) {

        LanguageMaster languageMaster = languageMasterRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("LanguageMaster", "id", id));

        Map<String, Object> previousData = Map.of(
                "isActive", languageMaster.getIsActive()
        );

        languageMaster.setIsActive(isActive);
        languageMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        LanguageMaster updated = languageMasterRepository.save(languageMaster);

        auditLogUtil.logAction(
                currentUser.getCurrentEmployeeOrThrow(),
                "LanguageMaster",
                "StatusUpdate",
                "Success",
                updated.getId().intValue(),
                updated.getName(),
                updated.getId().intValue(),
                previousData,
                request
        );

        return updated;
    }
}


