package com.rider.admin.ridedispute.application;

import com.rider.admin.ridedispute.domain.DisputeResolution;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.ridedispute.domain.ResolveDisputeCommand;
import com.rider.admin.ridedispute.domain.RideDisputeConstants;
import com.rider.admin.ridedispute.domain.RideDisputeGateway;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Request checks and normalisation of the dispute use cases before they reach RideService. */
class RideDisputeServiceTest {

    private final RideDisputeGateway gateway = mock(RideDisputeGateway.class);
    private final RideDisputeService service = new RideDisputeService(gateway);

    @Test
    void listDefaultsToOpenAndKeepsPageAndSizeInRange() {
        DisputedRidePage empty = new DisputedRidePage(null, 0, 0, 0, 20);
        when(gateway.findDisputes(any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(empty);

        assertThat(service.list(null, -3, 0)).isSameAs(empty);
        verify(gateway).findDisputes(DisputeStatus.OPEN, 0, RideDisputeConstants.DEFAULT_PAGE_SIZE);

        service.list(DisputeStatus.RESOLVED_REFUNDED, 4, 1000);
        verify(gateway).findDisputes(DisputeStatus.RESOLVED_REFUNDED, 4, RideDisputeConstants.MAX_PAGE_SIZE);

        service.list(DisputeStatus.OPEN, 1, 35);
        verify(gateway).findDisputes(DisputeStatus.OPEN, 1, 35);
        assertThat(empty.content()).isEqualTo(List.of());
    }

    @Test
    void adjustSendsTheFareTrimmedNoteAndActor() {
        service.resolve(" r1 ", DisputeResolution.ADJUST, new BigDecimal("99.90"), "INR", "  agreed on phone ", "admin-1");

        ArgumentCaptor<ResolveDisputeCommand> sent = ArgumentCaptor.forClass(ResolveDisputeCommand.class);
        verify(gateway).resolve(sent.capture());
        assertThat(sent.getValue()).isEqualTo(new ResolveDisputeCommand("r1", DisputeResolution.ADJUST,
                new BigDecimal("99.90"), "INR", "agreed on phone", "admin-1"));
    }

    @Test
    void acceptAndRefundDropAnyFare() {
        service.resolve("r1", DisputeResolution.ACCEPT, new BigDecimal("10"), "INR", "fine", "admin-1");
        service.resolve("r2", DisputeResolution.REFUND, new BigDecimal("10"), "INR", "waive", "admin-1");

        ArgumentCaptor<ResolveDisputeCommand> sent = ArgumentCaptor.forClass(ResolveDisputeCommand.class);
        verify(gateway, org.mockito.Mockito.times(2)).resolve(sent.capture());
        assertThat(sent.getAllValues()).allSatisfy(c -> assertThat(c.finalFare()).isNull());
    }

    @Test
    void adjustWithZeroFareIsAllowed() {
        service.resolve("r1", DisputeResolution.ADJUST, BigDecimal.ZERO, "INR", "free", "admin-1");
        verify(gateway).resolve(any());
    }

    @Test
    void rejectsIncompleteOrInvalidRequestsWithoutCallingRideService() {
        assertBadRequest(() -> service.resolve(" ", DisputeResolution.ACCEPT, null, null, "n", "a"), RideDisputeConstants.RIDE_ID_REQUIRED);
        assertBadRequest(() -> service.resolve(null, DisputeResolution.ACCEPT, null, null, "n", "a"), RideDisputeConstants.RIDE_ID_REQUIRED);
        assertBadRequest(() -> service.resolve("r1", null, null, null, "n", "a"), RideDisputeConstants.RESOLUTION_REQUIRED);
        assertBadRequest(() -> service.resolve("r1", DisputeResolution.ACCEPT, null, null, "  ", "a"), RideDisputeConstants.NOTE_REQUIRED);
        assertBadRequest(() -> service.resolve("r1", DisputeResolution.ACCEPT, null, null, null, "a"), RideDisputeConstants.NOTE_REQUIRED);
        assertBadRequest(() -> service.resolve("r1", DisputeResolution.ACCEPT, null, null, "x".repeat(501), "a"), RideDisputeConstants.NOTE_TOO_LONG);
        assertBadRequest(() -> service.resolve("r1", DisputeResolution.ADJUST, null, null, "n", "a"), RideDisputeConstants.FINAL_FARE_REQUIRED);
        assertBadRequest(() -> service.resolve("r1", DisputeResolution.ADJUST, new BigDecimal("-0.01"), "INR", "n", "a"),
                RideDisputeConstants.FINAL_FARE_NEGATIVE);
        verify(gateway, never()).resolve(any());
    }

    @Test
    void downstreamErrorsPassThrough() {
        when(gateway.resolve(any())).thenThrow(new riderException("Ride has no open dispute", HttpStatus.CONFLICT));

        assertThatThrownBy(() -> service.resolve("r1", DisputeResolution.ACCEPT, null, null, "n", "a"))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    private static void assertBadRequest(Runnable call, String message) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class, e -> {
            assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getMessage()).isEqualTo(message);
        });
    }
}
