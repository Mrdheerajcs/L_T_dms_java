package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "help_tour_steps")
@Getter
@Setter
public class HelpTourStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "page_id")
    private HelpPage page;

    @Column(name = "role_id", nullable = false)
    private Long roleId;

    private String targetSelector;

    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    private Integer stepOrder;
}