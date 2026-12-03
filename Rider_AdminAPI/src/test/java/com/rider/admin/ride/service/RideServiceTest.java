package com.rider.admin.ride.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.ride.source.RideAdminSource;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Admin ride operations: every write is attributed to the caller and audited; CSV export pages and caps. */
class RideServiceTest {

    private static final AuthContext ADMIN = new AuthContext("admin-1", "OPS");

    private RideAdminSource source;
    private AuditService audit;
    private RideService service;

    @BeforeEach
    void setUp() {
        source = mock(RideAdminSource.class);
        audit = mock(AuditService.class);
        service = new RideService(source, audit);
    }

    private static BookingRideView ride(String id) {
        BookingRideView v = BookingRideView.builder().build();
        v.setRideId(id);
        return v;
    }

    private static PageResponse<BookingRideView> page(int size, boolean last) {
        PageResponse<BookingRideView> p = new PageResponse<>();
        List<BookingRideView> rows = new ArrayList<>();
        for (int i = 0; i < size; i++) rows.add(ride("r" + i));
        p.setContent(rows);
        p.setLast(last);
        return p;
    }

    @Test
    void findAllAndFindByIdDelegateToTheSource() {
        PageResponse<BookingRideView> result = page(1, true);
        when(source.findAll("d", "u", "s", "v", null, null, 0, 20)).thenReturn(result);
        when(source.findById("r1")).thenReturn(ride("r1"));

        assertThat(service.findAll("d", "u", "s", "v", null, null, 0, 20)).isSameAs(result);
        assertThat(service.findById("r1").getRideId()).isEqualTo("r1");
    }

    @Test
    void everyWriteForwardsTheCallerIdAndIsAudited() {
        when(source.overrideFare("r1", Money.of(new BigDecimal("99.0"), "INR"), "why", "admin-1")).thenReturn(ride("r1"));
        when(source.overrideCancellationFee("r1", Money.of(new BigDecimal("10.0"), "INR"), "why", "admin-1")).thenReturn(ride("r1"));
        when(source.forceComplete("r1", "why", Money.of(new BigDecimal("55.0"), "INR"), "admin-1")).thenReturn(ride("r1"));
        when(source.reassign("r1", "d2", "why", "admin-1")).thenReturn(ride("r1"));
        when(source.cancel("r1", "why", "admin-1")).thenReturn(ride("r1"));

        assertThat(service.overrideFare("r1", Money.of(new BigDecimal("99.0"), "INR"), "why", ADMIN)).isNotNull();
        assertThat(service.overrideCancellationFee("r1", Money.of(new BigDecimal("10.0"), "INR"), "why", ADMIN)).isNotNull();
        assertThat(service.forceComplete("r1", "why", Money.of(new BigDecimal("55.0"), "INR"), ADMIN)).isNotNull();
        assertThat(service.reassign("r1", "d2", "why", ADMIN)).isNotNull();
        assertThat(service.cancel("r1", "why", ADMIN)).isNotNull();

        verify(audit).log(eq("admin-1"), eq("OPS"), eq("booking_ride.override_fare"), eq("Ride"), eq("r1"), isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
        verify(audit).log(eq("admin-1"), eq("OPS"), eq("booking_ride.override_cancellation_fee"), eq("Ride"), eq("r1"), isNull(), eq(Map.of("fee", new BigDecimal("10.0"))), eq(true), isNull(), isNull(), isNull());
        verify(audit).log(eq("admin-1"), eq("OPS"), eq("booking_ride.force_complete"), eq("Ride"), eq("r1"), isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
        verify(audit).log(eq("admin-1"), eq("OPS"), eq("booking_ride.reassign"), eq("Ride"), eq("r1"), isNull(), eq(Map.of("driverId", "d2")), eq(true), isNull(), isNull(), isNull());
        verify(audit).log(eq("admin-1"), eq("OPS"), eq("booking_ride.cancel"), eq("Ride"), eq("r1"), isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void aFailingWriteIsNotAudited() {
        when(source.cancel(any(), any(), any())).thenThrow(riderException.notFound("Ride"));
        assertThatThrownBy(() -> service.cancel("r1", "why", ADMIN)).isInstanceOf(riderException.class);
        org.mockito.Mockito.verifyNoInteractions(audit);
    }

    @Test
    void exportCsvPagesUntilTheLastPageAndWritesAHeaderAndRows() {
        when(source.findAll(any(), any(), any(), any(), any(), any(), eq(0), anyInt())).thenReturn(page(2, false));
        when(source.findAll(any(), any(), any(), any(), any(), any(), eq(1), anyInt())).thenReturn(page(1, true));

        String csv = service.exportCsv(null, null, null, null, null, null);

        assertThat(csv.split("\r\n")).hasSize(1 + 3);
        verify(source, times(2)).findAll(any(), any(), any(), any(), any(), any(), anyInt(), eq(RideExportConstants.CHUNK_SIZE));
    }

    @Test
    void exportCsvStopsOnAnEmptyPageAndCapsAtTheMaximum() {
        when(source.findAll(any(), any(), any(), any(), any(), any(), eq(0), anyInt())).thenReturn(page(0, false));
        assertThat(service.exportCsv(null, null, null, null, null, null).split("\r\n")).hasSize(1);

        PageResponse<BookingRideView> never = page(RideExportConstants.CHUNK_SIZE, false);
        when(source.findAll(any(), any(), any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(never);
        String csv = service.exportCsv(null, null, null, null, null, null);
        assertThat(csv.split("\r\n")).hasSize(1 + RideExportConstants.MAX_ROWS);
    }

    @Test
    void exportCsvToleratesANullContentAndRejectsABadRange() {
        PageResponse<BookingRideView> nullContent = new PageResponse<>();
        nullContent.setLast(true);
        when(source.findAll(any(), any(), any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(nullContent);
        assertThat(service.exportCsv(null, null, null, null, null, null)).isNotBlank();

        Instant early = Instant.parse("2026-01-01T00:00:00Z");
        assertThatThrownBy(() -> service.exportCsv(null, null, null, null, early.plusSeconds(10), early))
                .isInstanceOf(riderException.class);
    }
}
