package com.rider.admin.ride.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.ride.source.RideAdminSource;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RideServiceDateRangeTest {

    private static final Instant EARLIER = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant LATER = Instant.parse("2026-01-31T23:59:59Z");

    private final RideAdminSource source = mock(RideAdminSource.class);
    private final RideService service = new RideService(source, mock(AuditService.class));

    @Test
    void listRejectsFromAfterToWithoutQueryingTheSource() {
        assertThatThrownBy(() -> service.findAll(null, null, null, null, LATER, EARLIER, 0, 20))
                .isInstanceOf(riderException.class);
        verify(source, never()).findAll(any(), any(), any(), any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void exportRejectsFromAfterTo() {
        assertThatThrownBy(() -> service.exportCsv(null, null, null, null, LATER, EARLIER))
                .isInstanceOf(riderException.class);
    }

    @Test
    void listAcceptsEqualBoundsAndOpenEndedRanges() {
        service.findAll(null, null, null, null, EARLIER, EARLIER, 0, 20);
        service.findAll(null, null, null, null, EARLIER, null, 0, 20);
        service.findAll(null, null, null, null, null, LATER, 0, 20);
        verify(source).findAll(any(), any(), any(), any(), eq(EARLIER), eq(EARLIER), eq(0), eq(20));
        verify(source).findAll(any(), any(), any(), any(), eq(EARLIER), eq(null), eq(0), eq(20));
        verify(source).findAll(any(), any(), any(), any(), eq(null), eq(LATER), eq(0), eq(20));
    }
}
