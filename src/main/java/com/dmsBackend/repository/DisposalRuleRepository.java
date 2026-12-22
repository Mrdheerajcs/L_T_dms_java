package com.dmsBackend.repository;

import com.dmsBackend.entity.DisposalRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DisposalRuleRepository extends JpaRepository<DisposalRule, Integer> {

    List<DisposalRule> findAllByOrderByIdDesc();

    List<DisposalRule> findByActiveTrue();
}
