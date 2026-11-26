package com.dmsBackend.license.repository;

import com.dmsBackend.license.entity.License;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LicenseRepository extends JpaRepository<License, Long> {

    /**
     * There should only ever be ONE active license on a server.
     */
    @Query("SELECT l FROM License l WHERE l.status IN ('ACTIVE','GRACE') ORDER BY l.activatedAt DESC")
    Optional<License> findActiveLicense();

    Optional<License> findByLicenseKey(String licenseKey);
}