package com.dmsBackend.repository;

import com.dmsBackend.entity.CategoryMaster;
import com.dmsBackend.entity.YearMaster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface YearMasterRepository extends JpaRepository<YearMaster,Integer> {

    List<YearMaster> findByIsActive(int isActive);
    boolean existsByName(String name);


    Optional<YearMaster> findByName(String yearName);
}
