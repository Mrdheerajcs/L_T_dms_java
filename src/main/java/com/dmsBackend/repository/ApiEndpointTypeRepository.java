package com.dmsBackend.repository;

import com.dmsBackend.entity.ApiEndpointType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApiEndpointTypeRepository extends JpaRepository<ApiEndpointType, Integer> {
    // no extra methods needed for "get all"
}
