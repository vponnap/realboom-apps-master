package com.railcab.ims.security.rbac.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.security.rbac.ElectronicSignature}.
 * Mapped to/from the domain class by {@code ElectronicSignatureJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "electronic_signatures")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ElectronicSignatureEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Column(name = "printed_name", nullable = false, length = 200)
    private String printedName;

    @Column(name = "action_meaning", nullable = false, length = 200)
    private String actionMeaning;

    @Column(name = "subject_type", nullable = false, length = 60)
    private String subjectType;

    @Column(name = "subject_id", nullable = false, length = 36)
    private String subjectId;

    @Column(name = "signed_at", nullable = false)
    private Instant signedAt;

    @Column(name = "record_hash", nullable = false, length = 64)
    private String recordHash;
}
