package com.dmsBackend.repository;

import com.dmsBackend.entity.ApiEndpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApiEndpointRepository
        extends JpaRepository<ApiEndpoint, Integer> {


    List<ApiEndpoint> findByEndpointType_Id(Integer endpointTypeId);

}
