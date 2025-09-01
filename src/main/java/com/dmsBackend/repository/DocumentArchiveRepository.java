package com.dmsBackend.repository;


import com.dmsBackend.entity.DocumentArchive;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentArchiveRepository extends JpaRepository<DocumentArchive, Integer> {
}
