package com.railcab.ims.traceability.persistence.jpa;

import java.time.LocalDate;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.SerialUnitState;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.traceability.SerialUnit}.
 * Mapped to/from the domain class by {@code SerialUnitJpaRepositoryAdapter}. BR-006's "never
 * reused" constraint is enforced by the primary key on {@code serial_number} alone (see
 * SerialUnit's class comment) — no extra unique constraint needed.
 */
@Entity
@Table(name = "serial_units")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SerialUnitEntity {

    @Id
    @Column(name = "serial_number", length = 50)
    private String serialNumber;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "lot_id", length = 100)
    private String lotId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SerialUnitState state;

    @Column(name = "current_bucket_key", length = 300)
    private String currentBucketKey;

    @Column(name = "warranty_start")
    private LocalDate warrantyStart;

    @Column(name = "customer_ref")
    private String customerRef;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
