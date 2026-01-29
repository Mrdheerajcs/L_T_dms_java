package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.sql.Timestamp;

@Entity
@Data
@Table(name = "apis_endpoints")
public class ApiEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

    @Column(name = "method", nullable = false)
    private String method;

    @Column(name = "endpoint", nullable = false)
    private String endpoint;

    @Column(name = "controller", nullable = false)
    private String controller;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "working", length = 255)
    private String working;

    @ManyToOne
    @JoinColumn(name = "endpoint_type_id", nullable = false)
    private ApiEndpointType endpointType;
}
