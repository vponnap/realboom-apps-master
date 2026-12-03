package com.railcab.train.cancellation;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.dto.CancellationChargesRequest;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Live and estimate modes of the cancellation-charge enquiry, owner scoping and input validation. */
class CancellationChargesServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-06T10:00:00Z");
    private CancellationStore store;
    private CancellationChargesService service;

    @BeforeEach
    void setUp() {
        store = mock(CancellationStore.class);
        service = new CancellationChargesService(store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static CancellationChargesRequest full(Long id, String txn, String token, BigDecimal totalFare,
                                                   BigDecimal wpc, BigDecimal wpt, BigDecimal agent, BigDecimal pf,
                                                   BigDecimal pfg, BigDecimal paid, String date, String time,
                                                   String cls, String quota) {
        return new CancellationChargesRequest(id, txn, token, inr(totalFare),
                null, null, null, null, null, null, null, null, null, null,
                inr(wpc), inr(wpt), null, null, inr(agent), inr(pf), inr(pfg), inr(paid), date, time, cls, quota);
    }

    private static com.railcab.train.common.money.Money inr(BigDecimal value) {
        return com.railcab.train.common.money.Money.ofNullable(value, "INR");
    }

    private static CancellationChargesRequest live(Long bookingId, String txn, String token) {
        return full(bookingId, txn, token, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static CancellationChargesRequest estimate(BigDecimal fare, String date, String time, String cls, String quota) {
        return full(null, null, null, fare, new BigDecimal("10"), new BigDecimal("2"), new BigDecimal("15"),
                new BigDecimal("5"), new BigDecimal("1"), new BigDecimal("1100"), date, time, cls, quota);
    }

    private static TrainBooking booking(String response) {
        TrainBooking b = new TrainBooking();
        b.setId(5L);
        b.setClientTxnId("TXN1");
        b.setPnr("PNR");
        b.setJClass("3a");
        b.setJQuota("tq");
        b.setJourneyDate(LocalDate.of(2026, 10, 20));
        b.setTicketFare(new BigDecimal("2000.00"));
        b.setIrctcServiceCharge(new BigDecimal("17.70"));
        b.setBookingResponse(response);
        return b;
    }

    private static final String RESPONSE = "{\"departureTime\":\"17:30\",\"totalFare\":\"2000\",\"psgnDtlList\":["
            + "{\"name\":[\"Asha\"],\"currentStatus\":\"CNF\"},{\"name\":\"Ravi\",\"bookingStatus\":\"WL3\"},"
            + "{\"name\":[]},{\"name\":null}]}";

    @Test
    @SuppressWarnings("unchecked")
    void liveOwnedByIdPricesSelectedPassengersAndTatkal() {
        when(store.loadOwned(5L, "u1")).thenReturn(booking(RESPONSE));

        LifecycleOutput out = service.charges("u1", live(5L, null, "YYYNNN"));

        Map<String, Object> d = out.data();
        assertThat(out.confirmed()).isTrue();
        assertThat(d).containsEntry("mode", "irctc").containsEntry("isTatkal", true).containsEntry("jClass", "3A");
        List<Map<String, Object>> pcs = (List<Map<String, Object>>) d.get("passengerCharges");
        assertThat(pcs).hasSize(3);
        assertThat(pcs.get(0)).containsEntry("name", "Asha").containsEntry("status", "CNF");
        assertThat(pcs.get(1)).containsEntry("name", "Ravi").containsEntry("status", "WL3");
        assertThat(pcs.get(2)).containsEntry("name", null);
        assertThat(((com.railcab.train.common.money.Money) d.get("nonRefundableCharges")).value()).isEqualByComparingTo("17.70");
        assertThat((List<?>) d.get("cancellationPriceBreakdown")).hasSize(4);
        Map<String, Object> breakdown = (Map<String, Object>) d.get("breakdown");
        assertThat(((com.railcab.train.common.money.Money) breakdown.get("totalFare")).value()).isEqualByComparingTo("2000");
    }

    @Test
    @SuppressWarnings("unchecked")
    void liveByClientTransactionIdAndBreakdownTotalFilledFromCharges() {
        when(store.loadOwnedByClientTxnId("TXN1", "u1"))
                .thenReturn(booking("{\"departureTime\":\"6:05\",\"passengerList\":[{\"name\":[\"A\"]}]}"));

        LifecycleOutput out = service.charges("u1", live(null, "TXN1", "YNNNNN"));

        verify(store).loadOwnedByClientTxnId("TXN1", "u1");
        Map<String, Object> breakdown = (Map<String, Object>) out.data().get("breakdown");
        assertThat(((com.railcab.train.common.money.Money) breakdown.get("totalFare")).value()).isEqualByComparingTo("2000");
        assertThat(((List<Map<String, Object>>) out.data().get("passengerCharges")).get(0)).containsEntry("status", "CNF");
    }

    @Test
    void liveValidationFailures() {
        assertThatThrownBy(() -> service.charges("u1", live(5L, null, "YY")))
                .isInstanceOf(TrainException.class).hasMessageContaining("exactly 6");

        when(store.loadOwned(5L, "u1")).thenReturn(booking(null));
        assertThatThrownBy(() -> service.charges("u1", live(5L, null, "YNNNNN")))
                .hasMessageContaining("no IRCTC confirmation");

        when(store.loadOwned(6L, "u1")).thenReturn(booking("{\"departureTime\":\"17:30\"}"));
        assertThatThrownBy(() -> service.charges("u1", live(6L, null, "YNNNNN"))).hasMessageContaining("No passenger details");

        when(store.loadOwned(7L, "u1")).thenReturn(booking("{\"passengerList\":[{}]}"));
        assertThatThrownBy(() -> service.charges("u1", live(7L, null, "YNNNNN"))).hasMessageContaining("departure time not found");

        when(store.loadOwned(8L, "u1")).thenReturn(booking("{\"departureTime\":\"17:30\",\"passengerList\":[{}]}"));
        assertThatThrownBy(() -> service.charges("u1", live(8L, null, "NNNNNN"))).hasMessageContaining("does not select");
    }

    @Test
    void liveIsNotUsedWhenOnlyBlankTransactionIdGiven() {
        assertThatThrownBy(() -> service.charges("u1", live(null, " ", "YNNNNN")))
                .isInstanceOf(TrainException.class).hasMessageContaining("Provide either");
        assertThatThrownBy(() -> service.charges("u1", live(null, null, null)))
                .isInstanceOf(TrainException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void estimatePricesFromFareFields() {
        LifecycleOutput out = service.charges("u1", estimate(new BigDecimal("1000"), "20261020", "17:30", "3A", "TQ"));

        Map<String, Object> d = out.data();
        assertThat(d).containsEntry("mode", "estimate");
        assertThat(((com.railcab.train.common.money.Money) d.get("irctcCancellationCharge")).value()).isPositive();
        List<Map<String, Object>> items = (List<Map<String, Object>>) d.get("cancellationPriceBreakdown");
        assertThat(items).extracting(m -> m.get("label")).contains(CancellationConstants.LABEL_AGENT_CHARGE,
                CancellationConstants.LABEL_PG_CHARGES, CancellationConstants.LABEL_ESTIMATED_REFUND);
        assertThat((Map<String, Object>) d.get("breakdown")).containsEntry("paidAmount", new BigDecimal("1100"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void estimateSkipsZeroAgentAndGatewayLines() {
        CancellationChargesRequest r = full(null, null, null, new BigDecimal("-5"), null, null, null, null, null, null,
                "20261020", "9:00", "SL", null);
        LifecycleOutput out = service.charges("u1", r);
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.data().get("cancellationPriceBreakdown");
        assertThat(items).hasSize(4);
        assertThat((Map<String, Object>) out.data().get("breakdown")).containsEntry("totalFare", new BigDecimal("0.00"));
    }

    @Test
    void estimateRequiresFareAndValidJourneyInputs() {
        assertThatThrownBy(() -> service.charges("u", estimate(null, "20261020", "17:30", "3A", "GN")))
                .hasMessageContaining("Provide either");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "2026", "17:30", "3A", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, null, "17:30", "3A", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20261020", null, "3A", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20261020", "17:30", " ", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20261020", "17:30", null, "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20269999", "17:30", "3A", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20261020", "late", "3A", "GN")))
                .hasMessageContaining("journeyDate");
        assertThatThrownBy(() -> service.charges("u", estimate(BigDecimal.TEN, "20261020", " ", "3A", "GN")))
                .hasMessageContaining("journeyDate");
    }

    @Test
    void departureParsesISTTimes() {
        assertThat(CancellationChargesService.departure(LocalDate.of(2026, 1, 1), "7:05").toString())
                .startsWith("2026-01-01T07:05+05:30");
        assertThat(CancellationChargesService.departure(null, "7:05")).isNull();
        assertThat(CancellationChargesService.departure(LocalDate.of(2026, 1, 1), null)).isNull();
        assertThat(CancellationChargesService.departure(LocalDate.of(2026, 1, 1), "xx")).isNull();
    }

    @Test
    void defaultConstructorUsesAClockFromTheProvider() {
        org.springframework.beans.factory.ObjectProvider<Clock> provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        CancellationChargesService s = new CancellationChargesService(store, provider);
        when(store.loadAny(5L)).thenReturn(booking(RESPONSE));
        assertThat(s.chargesForAdmin(5L, "YNNNNN").data()).containsEntry("mode", "irctc");
    }
}
