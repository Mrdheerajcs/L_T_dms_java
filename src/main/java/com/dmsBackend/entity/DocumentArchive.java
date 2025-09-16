package com.dmsBackend.entity;

import com.dmsBackend.ArchiveCodes.ArchiveJob;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import com.fasterxml.jackson.databind.JsonNode;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "document_archive",
        indexes = {
                @Index(name = "idx_docarchive_docid", columnList = "docid"),
                @Index(name = "idx_docarchive_archivejob", columnList = "archiveJobId"),
                @Index(name = "idx_docarchive_docname", columnList = "docname"),
                @Index(name = "idx_docarchive_version", columnList = "version"),
                @Index(name = "idx_docarchive_status", columnList = "status"),
                @Index(name = "idx_docarchive_requestid", columnList = "requestid")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentArchive {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "archiveid")
    private Long archiveId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "docid", nullable = false)
    private DocumentHeader documentHeader;   // FK relation

    @Column(name = "collectionname", length = 255)
    private String collectionName;

    @Column(name = "docname", length = 255)
    private String docName;

    @Column(name = "version", length = 10)
    private String version;

    @Column(name = "objectname", length = 255)
    private String objectName;

    @Column(name = "components", columnDefinition = "json")
    @JdbcTypeCode(SqlTypes.JSON)   // 👈 this tells Hibernate it's JSON
    private JsonNode components; // Store JSON as String, or use JsonNode with Hibernate Types

    @Column(name = "filepathroot", length = 500)
    private String filePathRoot;

    @Column(name = "media", length = 100)
    private String media;

    @Column(name = "sourceserver", length = 100)
    private String sourceServer;

    @Column(name = "priority")
    private Integer priority;

    @Column(name = "comments", columnDefinition = "text")
    private String comments;

    @Column(name = "requestid", length = 200)
    private String requestId;

    @Column(name = "status", length = 50)
    private String status;   // Archived / Restored / Failed

    @Column(name = "createdat", updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "archiveJobId", nullable = false)
    private ArchiveJob archiveJob;   // FK relation

    private String failedReason;

    @Column(name = "request_json", columnDefinition = "json")
    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode requestJson;
}

