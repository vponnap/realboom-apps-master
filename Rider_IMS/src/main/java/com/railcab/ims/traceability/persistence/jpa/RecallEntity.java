package com.railcab.ims.traceability.persistence.jpa;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.enums.ImsEnums.RecallStatus;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.traceability.Recall}. Unlike
 * {@code LotEntity}/{@code SerialUnitEntity}, this aggregate has no shared {@code AuditInfo} —
 * Recall carries its own plain {@code openedBy}/{@code openedAt}/{@code closedBy}/{@code closedAt}
 * fields instead (see Recall's class comment).
 * Mapped to/from the domain class by {@code RecallJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "recalls")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecallEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 500)
    private String reason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "recall_lots", joinColumns = @JoinColumn(name = "recall_id"))
    @Column(name = "lot_id")
    @Builder.Default
    private Set<String> lotIds = new HashSet<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecallStatus status;

    @Column(name = "opened_by", nullable = false, length = 100)
    private String openedBy;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "closed_by", length = 100)
    private String closedBy;

    @Column(name = "closed_at")
    private Instant closedAt;
}
