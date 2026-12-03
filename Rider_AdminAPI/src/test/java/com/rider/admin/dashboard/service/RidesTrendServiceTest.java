package com.rider.admin.dashboard.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.dashboard.controller.DashboardController;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.integration.ride.RideTrendPoint;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The trend is asked of RideService (the owner) with a sane span, an empty answer becomes zero rows, and an outage is never shown as zeros. */
class RidesTrendServiceTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    private final RideServiceClient client = mock(RideServiceClient.class);
    /** 2026-11-06 20:00 UTC is already 2026-11-07 01:30 in Kolkata. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-06T20:00:00Z"), KOLKATA);
    private final RidesTrendService service = new RidesTrendService(client, clock);

    @Test
    void passesTheRequestedSpanThroughAndKeepsTheRowsRideServiceSent() {
        List<RideTrendPoint> points = List.of(new RideTrendPoint("2026-11-05", 3, 2, 1, Money.of(new BigDecimal("150.00"), "INR")));
        when(client.trend(7)).thenReturn(points);

        assertThat(service.trend(7)).isSameAs(points);
    }

    @Test
    void defaultsToThirtyDaysAndClampsToTheStoredWindow() {
        when(client.trend(30)).thenReturn(List.of(new RideTrendPoint("2026-11-07", 1, 0, 0, Money.of(BigDecimal.ZERO, "INR"))));
        when(client.trend(1)).thenReturn(List.of(new RideTrendPoint("2026-11-07", 1, 0, 0, Money.of(BigDecimal.ZERO, "INR"))));
        when(client.trend(90)).thenReturn(List.of(new RideTrendPoint("2026-11-07", 1, 0, 0, Money.of(BigDecimal.ZERO, "INR"))));

        service.trend(null);
        service.trend(0);
        service.trend(5000);

        verify(client).trend(30);
        verify(client).trend(1);
        verify(client).trend(90);
    }

    @Test
    void anEmptyAnswerBecomesOneZeroRowPerDayEndingTodayInTheBusinessZone() {
        when(client.trend(3)).thenReturn(List.of());

        List<RideTrendPoint> rows = service.trend(3);

        // at 01:30 on 7 November in Kolkata it is still 6 November in UTC: the trend must end on the 7th
        assertThat(rows).extracting(RideTrendPoint::day).containsExactly("2026-11-05", "2026-11-06", "2026-11-07");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.requested()).isZero();
            assertThat(row.completed()).isZero();
            assertThat(row.cancelled()).isZero();
            assertThat(row.revenue().value()).isEqualByComparingTo("0");
        });
    }

    @Test
    void aSingleDayAskedForWithNoRidesIsOneZeroRowForToday() {
        when(client.trend(1)).thenReturn(List.of());

        assertThat(service.trend(1)).extracting(RideTrendPoint::day).containsExactly("2026-11-07");
    }

    @Test
    void ridesOnOneDayStayAsRideServiceCountedThem() {
        RideTrendPoint busy = new RideTrendPoint("2026-11-07", 4, 3, 1, Money.of(new BigDecimal("480.00"), "INR"));
        when(client.trend(2)).thenReturn(List.of(new RideTrendPoint("2026-11-06", 0, 0, 0, Money.of(BigDecimal.ZERO, "INR")), busy));

        assertThat(service.trend(2)).containsExactly(new RideTrendPoint("2026-11-06", 0, 0, 0, Money.of(BigDecimal.ZERO, "INR")), busy);
    }

    @Test
    void anOutageOfRideServiceIsNotShownAsAnEmptyTrend() {
        when(client.trend(30)).thenThrow(new riderException("RideService is temporarily unavailable", HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> service.trend(null))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void theControllerReturnsTheTrendInTheSuccessEnvelope() {
        List<RideTrendPoint> points = List.of(new RideTrendPoint("2026-11-05", 0, 0, 0, Money.of(BigDecimal.ZERO, "INR")));
        when(client.trend(30)).thenReturn(points);
        DashboardController controller = new DashboardController(null, service);

        ResponseEntity<ResponseObject> response = controller.ridesTrend(null);

        assertThat(response.getBody().isStatus()).isTrue();
        assertThat(response.getBody().getData()).isSameAs(points);
    }
}
