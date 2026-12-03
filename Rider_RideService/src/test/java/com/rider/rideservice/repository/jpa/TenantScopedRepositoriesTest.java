package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Another organization's rides, history and SOS alerts are invisible; unowned (legacy) rows stay visible. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({RideRequestRepositoryImpl.class, TripHistoryRepositoryImpl.class, SosAlertRepositoryImpl.class,
        RideInboxRepositoryImpl.class})
class TenantScopedRepositoriesTest {

    /**
     * A fixed whole-second instant for the settlement queries. LocalDateTime.now() carries sub-microsecond digits on
     * this platform and the database keeps microseconds, so a stored time could round past the same value used as a
     * bound, which made the backoff test fail now and then.
     */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 31, 10, 0);

    @Autowired RideRequestRepositoryImpl rides;
    @Autowired TripHistoryRepositoryImpl history;
    @Autowired SosAlertRepositoryImpl sos;
    @Autowired RideInboxRepositoryImpl inbox;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @BeforeEach
    void seed() {
        SecurityContextHolder.clearContext();
        rides.save(ride("a1", "org-a"));
        rides.save(ride("b1", "org-b"));
        rides.save(ride("legacy", null));
        history.save(TripHistoryEntity.builder().id("ha").rideId("a1").tenantId("org-a").build());
        history.save(TripHistoryEntity.builder().id("hb").rideId("b1").tenantId("org-b").build());
        sos.save(alert("sa", "org-a"));
        sos.save(alert("sb", "org-b"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static RideRequestEntity ride(String id, String tenant) {
        return RideRequestEntity.builder().id(id).customerId("c1").driverId("d1").tenantId(tenant)
                .createdAt(LocalDateTime.now()).build();
    }

    private RideRequestEntity paymentPending(String id, String method, LocalDateTime createdAt) {
        return rides.save(RideRequestEntity.builder().id(id).customerId("c1").driverId("d1").tenantId("org-a")
                .status(RideStatus.PAYMENT_PENDING).paymentMethod(method).createdAt(createdAt).build());
    }

    @Test
    void settlementFindsWaitingWalletRidesOldestFirstInAnyCaseAndNothingElse() {
        LocalDateTime now = NOW;
        paymentPending("newer", "Wallet", now.minusMinutes(1));
        paymentPending("older", "wallet", now.minusMinutes(5));
        paymentPending("beyond-limit", "WALLET", now);
        paymentPending("cash", "Cash", now);
        paymentPending("before-window", "Wallet", now.minusDays(3));

        assertThat(rides.findWalletRidesDueForSettlement(now.minusDays(2), Instant.parse("2026-01-01T00:00:00Z"), now, 2))
                .extracting(RideRequestEntity::getId).containsExactly("older", "newer");
    }

    @Test
    void aRideBackingOffLeavesTheQueueUntilItIsDueAndTheNewerOnesMoveUp() {
        LocalDateTime now = NOW;
        paymentPending("failing", "Wallet", now.minusMinutes(5));
        paymentPending("newer", "Wallet", now.minusMinutes(1));

        assertThat(rides.deferSettlement("failing", now.plusSeconds(30))).isEqualTo(1);
        assertThat(rides.deferSettlement("failing", now.plusSeconds(30))).isEqualTo(1);

        assertThat(rides.findWalletRidesDueForSettlement(now.minusDays(2), Instant.parse("2026-01-01T00:00:00Z"), now, 1))
                .extracting(RideRequestEntity::getId).containsExactly("newer");
        assertThat(rides.findWalletRidesDueForSettlement(now.minusDays(2), Instant.parse("2026-01-01T00:00:00Z"), now.plusSeconds(30), 1))
                .extracting(RideRequestEntity::getId).containsExactly("failing");
        assertThat(rides.findById("failing").orElseThrow().getSettlementAttempts()).isEqualTo(2);
    }

    @Test
    void settlementDoesNotPickUpARideOfAnotherStatus() {
        LocalDateTime now = NOW;
        rides.save(RideRequestEntity.builder().id("finished").customerId("c1").driverId("d1").tenantId("org-a")
                .status(RideStatus.CLOSED).paymentMethod("Wallet").createdAt(now).build());

        assertThat(rides.findWalletRidesDueForSettlement(now.minusDays(2), Instant.parse("2026-01-01T00:00:00Z"), now, 10)).isEmpty();
    }

    private static SosAlertEntity alert(String id, String tenant) {
        return SosAlertEntity.builder().id(id).rideId("r").userId("u").userType("CUSTOMER")
                .tenantId(tenant).createdAt(LocalDateTime.now()).build();
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void anOrganizationSeesItsOwnRidesAndLegacyOnes() {
        as(new AuthPrincipal("u", "CUSTOMER", "org-a"));

        assertThat(rides.findById("a1")).isPresent();
        assertThat(rides.findById("legacy")).isPresent();
        assertThat(rides.findById("b1")).isEmpty();
        var page = rides.findByCustomerId("c1", PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(RideRequestEntity::getId).containsExactlyInAnyOrder("a1", "legacy");
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(rides.findByDriverId("d1", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(rides.findByCustomerIdAndDriverId("c1", "d1", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
    }

    @Test
    void aUserWithoutAnOrganizationSeesOnlyLegacyRows() {
        as(new AuthPrincipal("u", "CUSTOMER"));

        assertThat(rides.findById("a1")).isEmpty();
        assertThat(rides.findById("legacy")).isPresent();
        assertThat(rides.findByCustomerId("c1", PageRequest.of(0, 10)).getContent())
                .extracting(RideRequestEntity::getId).containsExactly("legacy");
    }

    @Test
    void aBackendServiceWithoutOrganizationAndBackgroundWorkSeeEverything() {
        as(new AuthPrincipal("internal-service", "SERVICE"));
        assertThat(rides.findByCustomerId("c1", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(3);

        SecurityContextHolder.clearContext();
        assertThat(rides.findById("b1")).isPresent();
        assertThat(sos.findAllByOrderByCreatedAtDesc()).hasSize(2);
    }

    @Test
    void earlyDropsDue_areTheWaitingOnesPastTheirAnswerTime_oldestFirst_upToTheLimit() {
        java.time.Instant now = java.time.Instant.parse("2026-11-04T10:00:00Z");
        rides.save(RideRequestEntity.builder().id("due-late").customerId("c2").driverId("d2").tenantId("org-a")
                .status(RideStatus.EARLY_DROP_REQUESTED).earlyDropExpiresAt(now.minusSeconds(5)).createdAt(NOW).build());
        rides.save(RideRequestEntity.builder().id("due-early").customerId("c3").driverId("d3").tenantId("org-b")
                .status(RideStatus.EARLY_DROP_REQUESTED).earlyDropExpiresAt(now.minusSeconds(50)).createdAt(NOW).build());
        rides.save(RideRequestEntity.builder().id("not-yet").customerId("c4").driverId("d4").tenantId("org-a")
                .status(RideStatus.EARLY_DROP_REQUESTED).earlyDropExpiresAt(now.plusSeconds(30)).createdAt(NOW).build());
        rides.save(RideRequestEntity.builder().id("decided").customerId("c5").driverId("d5").tenantId("org-a")
                .status(RideStatus.RIDE_STARTED).earlyDropExpiresAt(now.minusSeconds(90)).createdAt(NOW).build());

        // the sweep has no caller: every organization's due rides
        assertThat(rides.findEarlyDropsDue(now, 10)).extracting(RideRequestEntity::getId)
                .containsExactly("due-early", "due-late");
        assertThat(rides.findEarlyDropsDue(now, 1)).extracting(RideRequestEntity::getId).containsExactly("due-early");
    }

    @Test
    void settlementSkipsARideWithAnOpenDisputeAndTakesItAgainOnceResolved() {
        RideRequestEntity disputed = paymentPending("disputed", "Wallet", NOW.minusMinutes(3));
        disputed.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.OPEN);
        rides.save(disputed);
        paymentPending("plain", "Wallet", NOW.minusMinutes(2));

        assertThat(rides.findWalletRidesDueForSettlement(NOW.minusDays(1), Instant.parse("2026-01-01T00:00:00Z"), NOW, 10))
                .extracting(RideRequestEntity::getId).containsExactly("plain");

        RideRequestEntity resolved = rides.findById("disputed").orElseThrow();
        resolved.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.RESOLVED_ADJUSTED);
        rides.save(resolved);
        assertThat(rides.findWalletRidesDueForSettlement(NOW.minusDays(1), Instant.parse("2026-01-01T00:00:00Z"), NOW, 10))
                .extracting(RideRequestEntity::getId).containsExactly("disputed", "plain");
    }

    @Test
    void aDisputeResolvedAfterTheSettlementWindowIsStillSettled() {
        RideRequestEntity old = paymentPending("old-dispute", "Wallet", NOW.minusDays(3));
        old.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.RESOLVED_ACCEPTED);
        old.setDisputeResolvedAt(Instant.parse("2026-10-31T09:00:00Z"));
        rides.save(old);
        paymentPending("old-plain", "Wallet", NOW.minusDays(3));

        assertThat(rides.findWalletRidesDueForSettlement(NOW.minusDays(2), Instant.parse("2026-10-29T10:00:00Z"), NOW, 10))
                .extracting(RideRequestEntity::getId).containsExactly("old-dispute");
    }

    @Test
    void theOncePerRideClaimsSucceedOnlyOnceAndOnlyInTheirStatus() {
        java.time.Instant now = java.time.Instant.parse("2026-11-08T10:00:00Z");
        rides.save(RideRequestEntity.builder().id("way").customerId("c7").driverId("d7").tenantId("org-a")
                .status(RideStatus.DRIVER_ARRIVING).createdAt(NOW).build());
        rides.save(RideRequestEntity.builder().id("wait").customerId("c8").driverId("d8").tenantId("org-a")
                .status(RideStatus.DRIVER_AT_PICKUP).arrivedAtPickupAt(now).createdAt(NOW).build());
        rides.save(RideRequestEntity.builder().id("drop").customerId("c9").driverId("d9").tenantId("org-a")
                .status(RideStatus.EARLY_DROP_REQUESTED).earlyDropRequestedAt(now).createdAt(NOW).build());

        assertThat(rides.claimDriverNearbyNotice("way", now)).isEqualTo(1);
        assertThat(rides.claimDriverNearbyNotice("way", now)).isZero();
        assertThat(rides.claimDriverNearbyNotice("wait", now)).as("driver already arrived").isZero();

        assertThat(rides.findWaitingForChargeNotice(10)).extracting(RideRequestEntity::getId).containsExactly("wait");
        assertThat(rides.claimWaitingChargeNotice("wait", now)).isEqualTo(1);
        assertThat(rides.claimWaitingChargeNotice("wait", now)).isZero();
        assertThat(rides.findWaitingForChargeNotice(10)).isEmpty();

        assertThat(rides.findEarlyDropsAwaitingCall(10)).extracting(RideRequestEntity::getId).containsExactly("drop");
        assertThat(rides.claimEarlyDropVoiceCall("drop", now)).isEqualTo(1);
        assertThat(rides.claimEarlyDropVoiceCall("drop", now)).isZero();
        assertThat(rides.claimEarlyDropVoiceCall("way", now)).isZero();
        assertThat(rides.findEarlyDropsAwaitingCall(10)).isEmpty();
        assertThat(rides.findById("way").orElseThrow().getDriverNearbyNotifiedAt()).isNotNull();
    }

    @Test
    void anInboxEventIsRecordedOnce() {
        java.time.Instant at = java.time.Instant.parse("2026-11-08T10:00:00Z");

        assertThat(inbox.contains("CA1_DIGITS-1")).isFalse();
        assertThat(inbox.record("CA1_DIGITS-1", "nms-voice-responses", "r1", at)).isTrue();
        assertThat(inbox.contains("CA1_DIGITS-1")).isTrue();
        assertThat(inbox.record("CA1_DIGITS-1", "nms-voice-responses", "r1", at)).as("a replay").isFalse();
    }

    @Test
    void disputesAreListedPerOrganizationNewestFirst() {
        java.time.Instant t = java.time.Instant.parse("2026-11-08T10:00:00Z");
        rides.save(disputed("da-old", "org-a", com.rider.rideservice.model.DisputeStatus.OPEN, t.minusSeconds(60)));
        rides.save(disputed("da-new", "org-a", com.rider.rideservice.model.DisputeStatus.OPEN, t));
        rides.save(disputed("da-done", "org-a", com.rider.rideservice.model.DisputeStatus.RESOLVED_ACCEPTED, t));
        rides.save(disputed("db", "org-b", com.rider.rideservice.model.DisputeStatus.OPEN, t));

        as(new AuthPrincipal("internal-service", "SERVICE", "org-a"));
        assertThat(rides.findDisputes(com.rider.rideservice.model.DisputeStatus.OPEN, PageRequest.of(0, 10)).getContent())
                .extracting(RideRequestEntity::getId).containsExactly("da-new", "da-old");
        assertThat(rides.findDisputes(null, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(3);

        as(new AuthPrincipal("internal-service", "SERVICE", "org-b"));
        assertThat(rides.findDisputes(com.rider.rideservice.model.DisputeStatus.OPEN, PageRequest.of(0, 10)).getContent())
                .extracting(RideRequestEntity::getId).containsExactly("db");
    }

    private static RideRequestEntity disputed(String id, String tenant, com.rider.rideservice.model.DisputeStatus status,
                                              java.time.Instant openedAt) {
        return RideRequestEntity.builder().id(id).customerId("c-" + id).driverId("d-" + id).tenantId(tenant)
                .status(RideStatus.CLOSED).disputeStatus(status)
                .disputeReason(com.rider.rideservice.model.DisputeReason.EARLY_DROP_TIMEOUT).disputeOpenedAt(openedAt)
                .createdAt(NOW).build();
    }

    @Test
    void aServiceActingForAnOrganizationIsLimitedToIt() {
        as(new AuthPrincipal("internal-service", "SERVICE", "org-b"));

        assertThat(rides.findById("a1")).isEmpty();
        assertThat(rides.findById("b1")).isPresent();
        assertThat(sos.search(null, null, PageRequest.of(0, 10)).getContent())
                .extracting(SosAlertEntity::getId).containsExactly("sb");
        assertThat(history.findByRideId("a1")).isEmpty();
        assertThat(history.findByRideId("b1")).isPresent();
    }

    private RideRequestEntity finished(String id, RideStatus status, String fare, LocalDateTime createdAt) {
        return rides.save(RideRequestEntity.builder().id(id).customerId("c1").driverId("d1").tenantId("org-a")
                .status(status).finalFare(fare == null ? null : new BigDecimal(fare)).createdAt(createdAt).build());
    }

    @Test
    void aSplitIsFixedOnceAndASecondWriteKeepsTheFirst() {
        finished("r-split", RideStatus.PAYMENT_PENDING, "100.00", NOW);

        assertThat(rides.fixSplit("r-split", new BigDecimal("10.00"), new BigDecimal("90.00"), "plan-1", 3, NOW))
                .isEqualTo(1);
        assertThat(rides.fixSplit("r-split", new BigDecimal("20.00"), new BigDecimal("80.00"), "plan-2", 1, NOW))
                .isZero();

        RideRequestEntity stored = rides.findByIdIgnoringTenant("r-split").orElseThrow();
        assertThat(stored.getDriverShare()).isEqualByComparingTo("90.00");
        assertThat(stored.getPlatformFee()).isEqualByComparingTo("10.00");
        assertThat(stored.getFeePlanId()).isEqualTo("plan-1");
        assertThat(stored.getFeePlanVersion()).isEqualTo(3);
        assertThat(stored.getFeeFixedAt()).isEqualTo(NOW);
        // The split is recorded in the currency of the fare it splits; the fare got the default one when it was saved.
        assertThat(stored.getFinalFareCurrency()).isEqualTo("INR");
        assertThat(stored.getPlatformFeeCurrency()).isEqualTo("INR");
        assertThat(stored.getDriverShareCurrency()).isEqualTo("INR");
    }

    @Test
    void aSaveRecordsEachAmountInTheRidesCurrencyAndAnUpdateKeepsIt() {
        rides.save(RideRequestEntity.builder().id("r-cur").customerId("c1").tenantId("org-a").status(RideStatus.SEARCHING)
                .estimatedFare(new BigDecimal("80.00")).estimatedFareCurrency("USD").createdAt(NOW).build());

        RideRequestEntity loaded = rides.findByIdIgnoringTenant("r-cur").orElseThrow();
        assertThat(loaded.getEstimatedFareCurrency()).isEqualTo("USD");
        assertThat(loaded.getFinalFareCurrency()).isNull();
        loaded.setFinalFare(new BigDecimal("95.00"));
        loaded.setCancellationFee(new BigDecimal("50.00"));
        rides.save(loaded);
        entityManager.flush();
        entityManager.clear();

        RideRequestEntity updated = rides.findByIdIgnoringTenant("r-cur").orElseThrow();
        assertThat(updated.getFinalFareCurrency()).isEqualTo("USD");
        assertThat(updated.getCancellationFeeCurrency()).isEqualTo("USD");
        assertThat(updated.getDiscountAmountCurrency()).isNull();
    }

    @Test
    void theBackgroundFillFindsFinishedRidesWithAFareAndNoSplitOldestFirst() {
        finished("closed-old", RideStatus.CLOSED, "50.00", NOW.minusHours(2));
        finished("paid", RideStatus.PAYMENT_COMPLETED, "60.00", NOW.minusHours(1));
        finished("pending", RideStatus.PAYMENT_PENDING, "70.00", NOW);
        finished("still-driving", RideStatus.RIDE_STARTED, "80.00", NOW);
        finished("no-fare", RideStatus.CLOSED, null, NOW);
        finished("too-old", RideStatus.CLOSED, "90.00", NOW.minusDays(10));
        finished("has-split", RideStatus.CLOSED, "40.00", NOW);
        rides.fixSplit("has-split", new BigDecimal("4.00"), new BigDecimal("36.00"), null, null, NOW);

        assertThat(rides.findCompletedWithoutSplit(NOW.minusDays(7), 10))
                .extracting(RideRequestEntity::getId).containsExactly("closed-old", "paid", "pending");
        assertThat(rides.findCompletedWithoutSplit(NOW.minusDays(7), 1))
                .extracting(RideRequestEntity::getId).containsExactly("closed-old");
    }

    private RideRequestEntity split(String id, String operatorType, LocalDateTime createdAt) {
        return rides.save(RideRequestEntity.builder().id(id).customerId("c1").driverId("d1").tenantId("org-a")
                .status(RideStatus.CLOSED).finalFare(new BigDecimal("100.00")).platformFee(new BigDecimal("10.00"))
                .driverShare(new BigDecimal("90.00")).operatorType(operatorType).operatorId("org-a").createdAt(createdAt).build());
    }

    @Test
    void theLedgerQueueHoldsSplitRidesWithAnOperatorUntilBookedAndSkipsOnesBackingOff() {
        split("older", "ORGANIZATION", NOW.minusHours(2));
        split("newer", "FRANCHISE", NOW.minusHours(1));
        split("no-operator", null, NOW);
        split("too-old", "ORGANIZATION", NOW.minusDays(10));
        rides.save(RideRequestEntity.builder().id("no-split").customerId("c1").driverId("d1").tenantId("org-a")
                .status(RideStatus.CLOSED).finalFare(new BigDecimal("50.00")).operatorType("ORGANIZATION").createdAt(NOW).build());

        assertThat(rides.findSalesDueForLedger(NOW.minusDays(7), NOW, 10))
                .extracting(RideRequestEntity::getId).containsExactly("older", "newer");

        assertThat(rides.markSalePosted("older", NOW)).isEqualTo(1);
        assertThat(rides.markSalePosted("older", NOW)).isZero();
        rides.deferSalePost("newer", NOW.plusMinutes(5));
        assertThat(rides.findSalesDueForLedger(NOW.minusDays(7), NOW, 10)).isEmpty();
        assertThat(rides.findSalesDueForLedger(NOW.minusDays(7), NOW.plusMinutes(5), 10))
                .extracting(RideRequestEntity::getId).containsExactly("newer");
        assertThat(rides.findByIdIgnoringTenant("newer").orElseThrow().getSalePostAttempts()).isEqualTo(1);
    }
}
