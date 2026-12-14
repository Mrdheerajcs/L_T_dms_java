package com.dmsBackend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "document_legal_holds")
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer","handler"})
public class DocumentLegalHold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Relationship to DocumentHeader (better than raw ID)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_header_id", nullable = false)
    private DocumentHeader documentHeader;

    // Optional relation to RetentionPolicy
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "retention_policy_id")
    private RetentionPolicy retentionPolicy;

    @Column(name = "case_reference", nullable = false, length = 255)
    private String caseReference;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LegalHoldStatus status;

    @Column(name = "placed_on", nullable = false)
    private LocalDateTime placedOn;

    @Column(name = "placed_by")
    private Integer placedBy;

    @Column(name = "released_on")
    private LocalDateTime releasedOn;

    @Column(name = "released_by")
    private Integer releasedBy;

    @PrePersist
    void onCreate() {
        if (placedOn == null) placedOn = LocalDateTime.now();
    }
}