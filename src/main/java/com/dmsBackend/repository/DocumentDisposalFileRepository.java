package com.dmsBackend.repository;

import com.dmsBackend.entity.DocumentDisposalFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentDisposalFileRepository extends JpaRepository<DocumentDisposalFile, Integer> {

    List<DocumentDisposalFile> findByDisposalId(Integer disposalId);

    void deleteByDisposalId(Integer disposalId);
}
