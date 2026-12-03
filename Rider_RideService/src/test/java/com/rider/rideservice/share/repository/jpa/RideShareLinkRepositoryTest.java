package com.rider.rideservice.share.repository.jpa;

import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.share.entity.RideShareLinkEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The JPA adapter of ride_share_links: token lookup, active links per organization, revoke, end with expiry cap. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(RideShareLinkRepositoryImpl.class)
class RideShareLinkRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");

    @Autowired RideShareLinkRepositoryImpl links;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private RideShareLinkEntity link(String id, String rideId, String tenant, Instant createdAt, Instant expiresAt) {
        return links.save(RideShareLinkEntity.builder().id(id).rideId(rideId).customerId("c1").tenantId(tenant)
                .tokenHash("hash-" + id).createdAt(createdAt).expiresAt(expiresAt).build());
    }

    private static void callerOf(String tenant) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("c1", "CUSTOMER", tenant), null, List.of()));
    }

    @Test
    void activeLinks_areThisOrganizationsNotRevokedNotEndedNotExpiredOnes_oldestFirst() {
        link("newer", "r1", "org-a", NOW.minusSeconds(10), NOW.plusSeconds(3600));
        link("older", "r1", "org-a", NOW.minusSeconds(60), NOW.plusSeconds(3600));
        link("expired", "r1", "org-a", NOW.minusSeconds(90), NOW);
        link("other-org", "r1", "org-b", NOW.minusSeconds(30), NOW.plusSeconds(3600));
        RideShareLinkEntity revoked = link("revoked", "r1", "org-a", NOW.minusSeconds(20), NOW.plusSeconds(3600));
        revoked.setRevokedAt(NOW.minusSeconds(5));
        links.save(revoked);
        callerOf("org-a");

        assertThat(links.findActiveForRide("r1", NOW)).extracting(RideShareLinkEntity::getId)
                .containsExactly("older", "newer");
        assertThat(links.findByTokenHash("hash-other-org")).isPresent();
    }

    @Test
    void revokeAll_revokesOnlyThatRidesOpenLinks_andCountsThem() {
        link("a", "r1", "org-a", NOW, NOW.plusSeconds(3600));
        link("b", "r1", "org-a", NOW, NOW.plusSeconds(3600));
        link("c", "r2", "org-a", NOW, NOW.plusSeconds(3600));

        assertThat(links.revokeAllForRide("r1", NOW)).isEqualTo(2);
        assertThat(links.revokeAllForRide("r1", NOW)).isZero();
        assertThat(links.findByTokenHash("hash-c").orElseThrow().getRevokedAt()).isNull();
    }

    @Test
    void markEnded_capsTheExpiry_butKeepsAnEarlierOne_andRunsOnce() {
        link("long", "r1", "org-a", NOW, NOW.plus(Duration.ofHours(6)));
        link("short", "r1", "org-a", NOW, NOW.plusSeconds(60));
        Instant cap = NOW.plus(Duration.ofMinutes(10));

        assertThat(links.existsNotEndedForRide("r1")).isTrue();
        assertThat(links.markEnded("r1", NOW, cap)).isEqualTo(2);

        assertThat(links.findByTokenHash("hash-long").orElseThrow().getExpiresAt()).isEqualTo(cap);
        assertThat(links.findByTokenHash("hash-short").orElseThrow().getExpiresAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(links.findByTokenHash("hash-long").orElseThrow().getEndedAt()).isEqualTo(NOW);
        assertThat(links.existsNotEndedForRide("r1")).isFalse();
        assertThat(links.markEnded("r1", NOW.plusSeconds(5), cap.plusSeconds(5))).isZero();
    }
}
