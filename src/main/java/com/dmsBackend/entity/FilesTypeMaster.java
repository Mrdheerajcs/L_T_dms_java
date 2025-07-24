package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.sql.Timestamp;


@Getter
@Setter
@Entity
@Table(name = "file_type_master")
public class FilesTypeMaster {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "file_type")
    private String filetype; //image, pdf, word etc

    @Column(name = "extension", unique = true)
    private String extension; //.png, .jpg, .pdf


    @Column(name="is_Active")
    private int isActive;


    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @ManyToOne
    @JoinColumn(name = "updated_by_id", referencedColumnName = "id", nullable = true)
    private Employee updetedBy;

    @ManyToOne
    @JoinColumn(name = "created_by_id", referencedColumnName = "id", nullable = true)
    private Employee createdBy;
}
