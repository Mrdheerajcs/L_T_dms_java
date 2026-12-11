package com.dmsBackend.repository;

import com.dmsBackend.entity.DocFavorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocFavoriteRepository extends JpaRepository<DocFavorite, Long> {

    // 🆕 only ACTIVE rows are shown
    List<DocFavorite> findByEmployeeIdAndActiveTrueOrderByCreatedOnDesc(Integer employeeId);

    long countByEmployeeIdAndActiveTrue(Integer employeeId);

    // 🆕 the row for this user + record, active or not (so a star can be switched back on)
    Optional<DocFavorite> findByEmployeeIdAndHeaderId(Integer employeeId, Integer headerId);
}