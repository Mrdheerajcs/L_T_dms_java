package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "help_pages")
@Getter
@Setter
public class HelpPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String pageKey;

    private String pageTitle;

    private String description;

    private Boolean isActive = true;

    @OneToMany(mappedBy = "page",
            fetch = FetchType.LAZY)
    private List<HelpTopic> topics = new ArrayList<>();

    @OneToMany(mappedBy = "page",
            fetch = FetchType.LAZY)
    private List<HelpTourStep> tourSteps = new ArrayList<>();
}