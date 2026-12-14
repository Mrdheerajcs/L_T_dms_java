package com.dmsBackend.repository;

import com.dmsBackend.entity.HelpPage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface HelpPageRepository
        extends JpaRepository<HelpPage, Long> {

    Optional<HelpPage> findByPageKeyAndIsActiveTrue(
            String pageKey
    );
}