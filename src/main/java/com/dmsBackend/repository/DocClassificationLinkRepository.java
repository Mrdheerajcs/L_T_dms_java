package com.dmsBackend.repository;

import com.dmsBackend.entity.DocClassificationLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocClassificationLinkRepository extends JpaRepository<DocClassificationLink, Long> {

    // 🆕 only ACTIVE links are shown
    List<DocClassificationLink> findByEmployeeIdAndActiveTrue(Integer employeeId);

    List<DocClassificationLink> findByEmployeeIdAndClassificationIdAndActiveTrue(Integer employeeId, Long classificationId);

    // 🆕 all links (active or not) of one record for this user, or of one label
    List<DocClassificationLink> findByEmployeeIdAndHeaderId(Integer employeeId, Integer headerId);

    List<DocClassificationLink> findByClassificationId(Long classificationId);
}