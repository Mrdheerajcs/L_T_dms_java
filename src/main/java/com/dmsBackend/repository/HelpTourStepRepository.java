package com.dmsBackend.repository;

import com.dmsBackend.entity.HelpTourStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HelpTourStepRepository extends JpaRepository<HelpTourStep, Long> {

    List<HelpTourStep> findByPage_IdAndRoleIdOrderByStepOrder(Long pageId, Long roleId);
}