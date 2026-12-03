package com.railcab.ims.ledger.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §4.6 reason codes — always relational (see {@code ReasonCode}'s class comment); Flyway-seeded, not user-managed yet. */
@Entity
@Table(name = "reason_codes")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReasonCodeEntity {

    @Id
    @Column(length = 30)
    private String code;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false)
    private boolean active;
}
