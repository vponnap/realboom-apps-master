package com.rider.rideservice.share.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One issued live-trip share token ({@code ride_share_links}, migration V13). Only the SHA-256 hash of the token is
 * stored; the token itself is shown once, in the link, and never kept. The organization is the ride's, and the public
 * read takes it from this row.
 */
@Entity
@Table(name = "ride_share_links")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideShareLinkEntity {

    @Id
    private String id;

    @Version
    private Long version;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "ride_id", nullable = false)
    private String rideId;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    /** Hex SHA-256 of the token. */
    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** After this the link answers 404: min(created + ride.share.maxHours, ride end + ride.share.endedGraceMinutes). */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Set when the rider stopped sharing. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /** When the ride stopped being trackable (completed, cancelled ...). */
    @Column(name = "ended_at")
    private Instant endedAt;

    /** Usable for a public read at {@code now}: not revoked and not expired. */
    public boolean usableAt(Instant now) {
        return revokedAt == null && expiresAt != null && now.isBefore(expiresAt);
    }

    /** Usable and the ride still trackable: the one a new "share" joins. */
    public boolean activeAt(Instant now) {
        return usableAt(now) && endedAt == null;
    }
}
