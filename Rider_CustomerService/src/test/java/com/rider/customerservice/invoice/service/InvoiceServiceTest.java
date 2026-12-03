package com.rider.customerservice.invoice.service;


import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.dto.RideDetailResponse;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.invoice.dto.InvoiceResponse;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvoiceServiceTest {

    private final RideServiceClient rideServiceClient = mock(RideServiceClient.class);
    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final InvoiceService invoiceService = new InvoiceService(rideServiceClient, customerRepository);

    private RideDetailResponse completedRide() {
        return new RideDetailResponse(
                "ride-abc123", "RIDE_COMPLETED", "cust-1", "driver-1",
                new RideDetailResponse.RideDriverSummary("Driver Dan", "KA01AB1234", "Swift"),
                "Airport", "Downtown", "CAB_ECONOMY", inr("200.00"), inr("220.00"),
                "2024-05-10T10:00:00", "Cash", "CASH_COLLECTED");
    }

    @Test
    void buildsInvoiceForCompletedRideOwnedByCaller() {
        when(rideServiceClient.getRide(eq("ride-abc123"), any())).thenReturn(completedRide());
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(
                CustomerEntity.builder().id("cust-1").name("Alice").phoneNumber("9876543210").build()));

        InvoiceResponse invoice = invoiceService.getInvoice("cust-1", "ride-abc123", "Bearer token");

        assertThat(invoice.rideId()).isEqualTo("ride-abc123");
        assertThat(invoice.invoiceNumber()).isEqualTo("RC-202405-ABC123");
        assertThat(invoice.customerName()).isEqualTo("Alice");
        assertThat(invoice.customerPhone()).isEqualTo("XXXXXX3210");
        assertThat(invoice.driverName()).isEqualTo("Driver Dan");
        assertThat(invoice.vehicleNumber()).isEqualTo("KA01AB1234");
        assertThat(invoice.totalAmount()).isEqualTo(inr("220.00"));
        assertThat(invoice.fareAmount()).isEqualTo(inr("200.00"));
        assertThat(invoice.distanceKm()).isEqualTo(0.0);
        assertThat(invoice.tipAmount()).isEqualTo(inr("0"));
    }

    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }

    private RideDetailResponse rideWithFares(Money estimated, Money fin) {
        return new RideDetailResponse(
                "ride-fare01", "RIDE_COMPLETED", "cust-1", "driver-1", null,
                "Airport", "Downtown", "CAB_ECONOMY", estimated, fin,
                "2024-05-10T10:00:00", "Cash", "CASH_COLLECTED");
    }

    @Test
    void totalFallsBackToEstimatedFareWhenFinalFareMissing() {
        when(rideServiceClient.getRide(eq("ride-fare01"), any()))
                .thenReturn(rideWithFares(inr("150.5"), null));

        InvoiceResponse invoice = invoiceService.getInvoice("cust-1", "ride-fare01", "Bearer token");

        assertThat(invoice.fareAmount()).isEqualTo(inr("150.50"));
        assertThat(invoice.totalAmount()).isEqualTo(inr("150.50"));
    }

    @Test
    void fareAndTotalAreZeroWhenBothFaresMissing() {
        when(rideServiceClient.getRide(eq("ride-fare01"), any())).thenReturn(rideWithFares(null, null));

        InvoiceResponse invoice = invoiceService.getInvoice("cust-1", "ride-fare01", "Bearer token");

        assertThat(invoice.fareAmount()).isEqualTo(inr("0.00"));
        assertThat(invoice.totalAmount()).isEqualTo(inr("0.00"));
    }

    @Test
    void amountsKeepTheRidesOwnCurrencyIncludingTheZeroTip() {
        when(rideServiceClient.getRide(eq("ride-fare01"), any()))
                .thenReturn(rideWithFares(Money.of(new BigDecimal("100"), "AED"), Money.of(new BigDecimal("120"), "AED")));

        InvoiceResponse invoice = invoiceService.getInvoice("cust-1", "ride-fare01", "Bearer token");

        assertThat(invoice.fareAmount()).isEqualTo(new Money("AED", new BigDecimal("100.00")));
        assertThat(invoice.totalAmount()).isEqualTo(new Money("AED", new BigDecimal("120.00")));
        assertThat(invoice.tipAmount()).isEqualTo(new Money("AED", new BigDecimal("0.00")));
    }

    @Test
    void rejectsRideNotBelongingToCaller() {
        when(rideServiceClient.getRide(eq("ride-abc123"), any())).thenReturn(completedRide());

        assertThatThrownBy(() -> invoiceService.getInvoice("someone-else", "ride-abc123", "Bearer token"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsRideThatHasNotCompleted() {
        RideDetailResponse inProgress = new RideDetailResponse(
                "ride-abc123", "RIDE_STARTED", "cust-1", "driver-1", null,
                "Airport", "Downtown", "CAB_ECONOMY", inr("200.00"), null,
                "2024-05-10T10:00:00", "Cash", null);
        when(rideServiceClient.getRide(eq("ride-abc123"), any())).thenReturn(inProgress);

        assertThatThrownBy(() -> invoiceService.getInvoice("cust-1", "ride-abc123", "Bearer token"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void rejectsBlankRideId() {
        assertThatThrownBy(() -> invoiceService.getInvoice("cust-1", "  ", "Bearer token"))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void fallsBackToDefaultsWhenCustomerRecordOrDriverSummaryIsMissing() {
        RideDetailResponse noDriver = new RideDetailResponse(
                "ride-xyz789", "CLOSED", "cust-2", null, null,
                "Airport", "Downtown", "AUTO", inr("100.00"), inr("100.00"),
                "2024-01-05T08:00:00", null, null);
        when(rideServiceClient.getRide(eq("ride-xyz789"), any())).thenReturn(noDriver);
        when(customerRepository.findById("cust-2")).thenReturn(Optional.empty());

        InvoiceResponse invoice = invoiceService.getInvoice("cust-2", "ride-xyz789", "Bearer token");

        assertThat(invoice.customerName()).isEqualTo("Valued Customer");
        assertThat(invoice.driverName()).isEqualTo("Your Driver");
        assertThat(invoice.paymentMethod()).isEqualTo("Cash");
        assertThat(invoice.paymentStatus()).isEqualTo("CASH_COLLECTED");
        assertThat(invoice.invoiceNumber()).isEqualTo("RC-202401-XYZ789");
    }
}
