package com.dmsBackend.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.Data;

import java.sql.Timestamp;

@Entity
@Table(
        name = "document_metadata",
        indexes = {
                @Index(name = "idx_meta_key", columnList = "meta_key"),
                @Index(name = "idx_meta_value", columnList = "meta_value")
        }
)
@Data
public class DocumentMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_header_id", nullable = false)
    @JsonBackReference
    private DocumentHeader documentHeader;


    @Column(name = "meta_key", nullable = false)
    private String metaKey;

    @Column(name = "meta_value")
    private String metaValue;

    // 🆕 STRING | INTEGER | FLOAT | DATE  (old rows are STRING)
    @Column(name = "data_type", nullable = false, length = 10)
    private String dataType = "STRING";

    // 🆕 empty = metadata of the DOCUMENT; filled = metadata of ONE FILE (id of that document_details row)
    @Column(name = "document_details_id")
    private Integer documentDetailsId;

    @Column(name = "created_on")
    private Timestamp createdOn;
}
