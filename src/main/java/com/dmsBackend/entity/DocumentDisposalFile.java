package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Remembers where each file was, where it is in the bin, and the old flags, so Undo is exact. */
@Entity
@Table(name = "document_disposal_file")
@Getter
@Setter
public class DocumentDisposalFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "disposal_id", nullable = false)
    private Integer disposalId;

    @Column(name = "detail_id", nullable = false)
    private Integer detailId;

    /** MAIN = file in document storage, ARCHIVE = copy in the archive folder */
    @Column(name = "kind", nullable = false, length = 10)
    private String kind;

    @Column(name = "original_path", length = 1000)
    private String originalPath;

    @Column(name = "bin_path", length = 1000)
    private String binPath;

    @Column(name = "prev_archive")
    private Boolean prevArchive;

    @Column(name = "prev_archival_status")
    private String prevArchivalStatus;

    @Column(name = "prev_lto_status")
    private String prevLtoStatus;
}
