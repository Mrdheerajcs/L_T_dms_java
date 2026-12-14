package com.dmsBackend.repository;

import com.dmsBackend.entity.HelpTopic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HelpTopicRepository extends JpaRepository<HelpTopic, Long> {

    @Query("""
        SELECT t FROM HelpTopic t
        WHERE t.page.id = :pageId
        AND t.roleId = :roleId
        ORDER BY t.sortOrder ASC
    """)
    List<HelpTopic> findTopicsByPageAndRole(
            @Param("pageId") Long pageId,
            @Param("roleId") Long roleId);

}