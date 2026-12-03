package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.AvailabilityCalendarResponse;
import com.railcab.train.search.dto.AvailabilityEntry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class TrainAvailabilityCalendarServiceTest {

    private static String window(String arp, String... dates) {
        StringBuilder days = new StringBuilder();
        for (String d : dates) {
            if (days.length() > 0) {
                days.append(',');
            }
            days.append("{\"availablityDate\":\"").append(d).append("\",\"availablityStatus\":\"AVAILABLE-0020\"}");
        }
        return "{\"totalCollectibleAmount\":1000,\"baseFare\":900,\"tatkalFare\":50,"
                + "\"bkgCfg\":{\"maxARPDays\":" + arp + "},\"avlDayList\":[" + days + "]}";
    }

    @Test
    void windowsAreFetchedAndMergedSortedByDate() {
        IrctcClient client = SearchTestSupport.client();
        // maxARPDays 13 -> windows start at +0 (first call), +6 and +12
        when(client.postResult(anyString(), any(), any(Duration.class))).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            if (url.contains("/20260915/")) {
                return SearchTestSupport.ok(window("13", "15-9-2026", "16-9-2026"));
            }
            if (url.contains("/20260921/")) {
                return SearchTestSupport.ok(window("13", "21-9-2026", "22-9-2026"));
            }
            if (url.contains("/20260927/")) {
                return SearchTestSupport.ok(window("13", "27-9-2026", "5-10-2026"));
            }
            return SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT);
        });
        TrainAvailabilityCalendarService service = new TrainAvailabilityCalendarService(new AvailabilityFetcher(client));

        AvailabilityCalendarResponse r = service.fetch("12301", "NDLS", "HWH", "20260915", "3A", "GN");

        assertThat(r.maxARPDays()).isEqualTo(13);
        assertThat(r.trainClass()).isEqualTo("3A");
        assertThat(r.fare().value()).isEqualByComparingTo("1000.0");
        assertThat(r.availability()).extracting(AvailabilityEntry::availablityDate)
                .containsExactly("15-9-2026", "16-9-2026", "21-9-2026", "22-9-2026", "27-9-2026", "5-10-2026");
    }

    @Test
    void failedLaterWindowIsSkippedButFirstFailureIsAnError() {
        IrctcClient client = SearchTestSupport.client();
        when(client.postResult(anyString(), any(), any(Duration.class))).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            return url.contains("/20260915/")
                    ? SearchTestSupport.ok(window("13", "15-9-2026"))
                    : SearchTestSupport.fail(IrctcResult.Kind.HTTP_ERROR);
        });
        TrainAvailabilityCalendarService service = new TrainAvailabilityCalendarService(new AvailabilityFetcher(client));
        assertThat(service.fetch("12301", "NDLS", "HWH", "20260915", "3A", "GN").availability()).hasSize(1);

        IrctcClient down = SearchTestSupport.client();
        when(down.postResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.CIRCUIT_OPEN));
        TrainAvailabilityCalendarService unavailable = new TrainAvailabilityCalendarService(new AvailabilityFetcher(down));
        assertThatThrownBy(() -> unavailable.fetch("12301", "NDLS", "HWH", "20260915", "3A", "GN"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void absurdAdvanceReservationPeriodIsCapped() {
        IrctcClient client = SearchTestSupport.client();
        when(client.postResult(anyString(), any(), any(Duration.class)))
                .thenAnswer(inv -> SearchTestSupport.ok(window("100000", "15-9-2026")));
        TrainAvailabilityCalendarService service = new TrainAvailabilityCalendarService(new AvailabilityFetcher(client));

        assertThat(service.fetch("12301", "NDLS", "HWH", "20260915", "3A", "GN").maxARPDays())
                .isEqualTo(SearchConstants.CALENDAR_MAX_ARP_DAYS);
    }
}
