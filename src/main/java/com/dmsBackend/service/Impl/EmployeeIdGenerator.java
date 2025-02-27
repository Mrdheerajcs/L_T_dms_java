package com.dmsBackend.service.Impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Component;
import java.time.Year;

@Component
public class EmployeeIdGenerator {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public String generateEmployeeId() {
        int currentYear = Year.now().getValue();

        Long sequenceValue = ((Number) entityManager.createNativeQuery("SELECT nextval('employee_id_seq')").getSingleResult()).longValue();

        String formattedSequence = String.format("%04d", sequenceValue);

        return currentYear + "AGT" + formattedSequence;
    }
}
