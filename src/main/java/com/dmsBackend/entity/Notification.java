package com.dmsBackend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    private String title;
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", length = 100)
    private NotificationType type;

    @Column(columnDefinition = "TEXT")
    private String detailedMessage;

    private boolean isRead;

    @CreationTimestamp
    private Timestamp createdOn;

    @Column(name = "reference_id")
    private Integer referenceId;

    @Column(name = "reference_type")
    private String referenceType;

    @Column(name = "read_on")
    private Timestamp readOn;
}