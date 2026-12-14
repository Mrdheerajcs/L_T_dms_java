package com.dmsBackend.repository;

import com.dmsBackend.entity.HelpFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HelpFeedbackRepository extends JpaRepository<HelpFeedback, Long> { }