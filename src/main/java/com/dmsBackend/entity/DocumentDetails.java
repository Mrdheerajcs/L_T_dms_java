package com.dmsBackend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;

@Entity
@Getter
@Setter
@Table(name = "document_details", indexes = {
        @Index(name = "idx_doc_name", columnList = "docName"),
        @Index(name = "idx_doc_path", columnList = "path"),
        @Index(name = "idx_doc_version", columnList = "version"),
        @Index(name = "idx_doc_archive", columnList = "archive"),
        @Index(name = "idx_doc_header_id", columnList = "document_header_id")
})
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DocumentDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String docName;

    @Column(nullable = false)
    private String path;

    @Column(name = "version")
    private String version;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "archive", nullable = false)
    private Boolean archive = false;

    @Column(name = "archive_requestId")
    private Long requestId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_header_id", nullable = false)
    @JsonIgnoreProperties({"documentDetails"})
    private DocumentHeader documentHeader;

}
