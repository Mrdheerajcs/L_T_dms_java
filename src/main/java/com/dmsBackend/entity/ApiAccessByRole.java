package com.dmsBackend.entity;


import jakarta.persistence.*;
import lombok.Data;
import java.sql.Timestamp;

@Entity
@Data
@Table(name = "api_access_by_role")
public class ApiAccessByRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Timestamp createdOn;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

    @ManyToOne
    @JoinColumn(name = "role_id", nullable = false)
    private RoleMaster role;

    @ManyToOne
    @JoinColumn(name = "api_id", nullable = false)
    private ApiEndpoint api;

    @Column(name = "updated_on")
    private Timestamp updatedOn;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "status")
    private Boolean status;

}
