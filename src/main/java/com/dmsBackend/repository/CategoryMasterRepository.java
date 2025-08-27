package com.dmsBackend.repository;

import com.dmsBackend.entity.CategoryMaster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryMasterRepository extends JpaRepository<CategoryMaster,Integer> {
    List<CategoryMaster> findByActive(boolean active);
    List<CategoryMaster> findAllById(Integer id);
    @Query("SELECT c.name FROM CategoryMaster c WHERE c.id = :id")
    Optional<String> findNameById(@Param("id") Integer id);

    Optional<CategoryMaster> findByName(String categoryName);

    @Query(value = """
        SELECT *
        FROM dms.category_master c
        ORDER BY
            CASE
                WHEN CAST(c.is_active AS UNSIGNED) = 1 AND DATE(c.updated_on) = CURDATE() THEN 0
                WHEN CAST(c.is_active AS UNSIGNED) = 1 THEN 1
                ELSE 2
            END ASC,
            c.updated_on DESC
        """, nativeQuery = true)
    List<CategoryMaster> findAllCategoryMasterOrdered();


}
