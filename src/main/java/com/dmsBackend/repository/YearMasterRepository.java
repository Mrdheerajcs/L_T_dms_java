package com.dmsBackend.repository;

import com.dmsBackend.entity.CategoryMaster;
import com.dmsBackend.entity.YearMaster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface YearMasterRepository extends JpaRepository<YearMaster,Integer> {

    List<YearMaster> findByIsActive(int isActive);
}
