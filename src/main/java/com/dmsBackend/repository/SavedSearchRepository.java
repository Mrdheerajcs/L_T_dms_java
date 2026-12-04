package com.dmsBackend.repository;

import com.dmsBackend.entity.SavedSearch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SavedSearchRepository extends JpaRepository<SavedSearch, Long> {

    List<SavedSearch> findByEmployeeIdAndKindOrderByCreatedOnDescIdDesc(Integer employeeId, String kind);

    Optional<SavedSearch> findByIdAndEmployeeId(Long id, Integer employeeId);

    boolean existsByEmployeeIdAndKindAndNameIgnoreCase(Integer employeeId, String kind, String name);

    long countByEmployeeIdAndKind(Integer employeeId, String kind);
}
