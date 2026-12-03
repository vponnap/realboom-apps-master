package com.railcab.ims.ledger.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §9.1/FR-INT-003: the unique constraint on idempotency_key is what makes a repeated post a no-op re-read. */
@Entity
@Table(name = "movement_sets", uniqueConstraints = @UniqueConstraint(name = "uq_movement_sets_idempotency_key",
        columnNames = "idempotency_key"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementSetEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Column(name = "reversal_of_set_id", length = 36)
    private String reversalOfSetId;
}
