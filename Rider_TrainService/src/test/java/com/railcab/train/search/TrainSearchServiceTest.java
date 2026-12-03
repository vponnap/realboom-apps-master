package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.search.dto.QuotaAvailability;
import com.railcab.train.search.dto.TrainAvailabilityResponse;
import com.railcab.train.search.dto.TrainSearchItem;
import com.railcab.train.search.dto.TrainSearchPayload;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainSearchServiceTest {

    private TrainListFetcher list;
    private ScheduleFetcher schedule;
    private AvailabilityFetcher availability;
    private StationDirectory stations;
    private TrainSearchService service;

    @BeforeEach
    void setUp() {
        list = mock(TrainListFetcher.class);
        schedule = mock(ScheduleFetcher.class);
        availability = mock(AvailabilityFetcher.class);
        stations = mock(StationDirectory.class);
        when(stations.codeToNameMap()).thenReturn(Map.of("NDLS", "NEW DELHI", "HWH", "HOWRAH"));
        service = new TrainSearchService(list, schedule, availability, stations);
    }

    private static QuotaAvailability bookable(double fare) {
        return AvailabilityFetcher.parse(SearchTestSupport.json(
                "{\"totalCollectibleAmount\":" + fare + ",\"avlDayList\":[{\"availablityDate\":\"15-9-2026\",\"availablityStatus\":\"AVAILABLE-0005\"}]}"));
    }

    private static TrainListFetcher.TrainListItem train(String no, String dep, String... classes) {
        return new TrainListFetcher.TrainListItem(no, "Train " + no, "NDLS", "HWH", List.of(classes), dep, "10:00", "17:05", 1447.0);
    }

    @Test
    void searchSortsByDepartureAddsNamesAndSummarises() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenReturn(List.of(train("22222", "18:00", "3A"), train("11111", "06:00", "SL", "3A")));
        when(schedule.fetch(anyString(), anyString())).thenReturn(new ScheduleFetcher.ScheduleData(
                List.of(new ScheduleFetcher.StationEntry("NDLS", "NEW DELHI", "16:55", "SOURCE", 1, 1, null),
                        new ScheduleFetcher.StationEntry("HWH", "HOWRAH", "DESTINATION", "10:00", 2, 9, null)),
                List.of("Mon", "Tue")));
        when(availability.fetch(anyString(), anyString(), anyString(), anyString(), anyString(), anyString())).thenAnswer(inv -> {
            String cls = inv.getArgument(4);
            return "SL".equals(cls) ? null : bookable(900);
        });

        TrainSearchPayload payload = service.search(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN"), false));

        List<TrainSearchItem> items = payload.data();
        assertThat(items).extracting(TrainSearchItem::trainNo).containsExactly("11111", "22222");
        TrainSearchItem first = items.get(0);
        assertThat(first.fromStationName()).isEqualTo("NEW DELHI");
        assertThat(first.toStationName()).isEqualTo("HOWRAH");
        assertThat(first.runningDays()).containsExactly("Mon", "Tue");
        assertThat(first.startDate()).isEqualTo("2026-09-15");
        assertThat(first.endDate()).isEqualTo("2026-09-16");
        // 06:00 -> 10:00 one day later
        assertThat(first.travelDurationMinutes()).isEqualTo(28 * 60);
        assertThat(first.classes()).hasSize(2);
        // SL could not be fetched: placeholder stays, retryable
        assertThat(first.classes().get(0).quotas().get("GN").dataFetched()).isFalse();
        assertThat(first.classes().get(1).quotas().get("GN").fare().value()).isEqualByComparingTo("900.0");

        assertThat(payload.meta().totalTrains()).isEqualTo(2);
        assertThat(payload.meta().totalClasses()).isEqualTo(3);
        assertThat(payload.meta().classesWithData()).isEqualTo(2);
        assertThat(payload.meta().classesWithoutData()).isEqualTo(1);
        assertThat(payload.meta().trainsWithData()).isEqualTo(2);
        assertThat(payload.meta().dataCompleteness()).isEqualTo("66.7%");
        assertThat(payload.meta().quotas()).containsExactly("GN");
    }

    @Test
    void hideUnavailableDropsTrainsWithNoBookableClass() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenReturn(List.of(train("11111", "06:00", "SL")));
        when(schedule.fetch(anyString(), anyString())).thenReturn(null);
        when(availability.fetch(anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(AvailabilityFetcher.parse(SearchTestSupport.json(
                        "{\"avlDayList\":[{\"availablityDate\":\"15-9-2026\",\"availablityStatus\":\"REGRET\"}]}")));

        TrainSearchPayload hidden = service.search(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN"), true));
        assertThat(hidden.data()).isEmpty();
        assertThat(hidden.meta().totalTrains()).isEqualTo(1);

        TrainSearchPayload shown = service.search(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN"), false));
        assertThat(shown.data()).hasSize(1);
    }

    @Test
    void emptyTrainListGivesEmptyResultWithMeta() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenReturn(List.of());
        TrainSearchPayload payload = service.search(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN"), false));
        assertThat(payload.data()).isEmpty();
        assertThat(payload.meta().dataCompleteness()).isEqualTo("0.0%");
    }

    @Test
    void irctcFailureOnTheListPropagates() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenThrow(new TrainException("down", HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> service.search(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN"), false)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void availabilityMergesQuotasAndHonoursRefresh() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenReturn(List.of(train("12301", "16:55", "3A")));
        QuotaAvailability gn = bookable(1000);
        when(availability.fetch("12301", "20260915", "NDLS", "HWH", "3A", "GN")).thenReturn(gn);
        when(availability.fetch("12301", "20260915", "NDLS", "HWH", "3A", "TQ")).thenReturn(null);

        TrainAvailabilityResponse r = service.availability(new TrainSearchUseCase.AvailabilityInput(
                "12301", "NDLS", "HWH", "20260915", List.of("GN", "TQ"), true));

        assertThat(r.classes()).hasSize(1);
        assertThat(r.classes().get(0).quotas().get("GN")).isSameAs(gn);
        assertThat(r.classes().get(0).quotas().get("TQ").dataFetched()).isFalse();
        verify(availability).evict("12301", "20260915", "NDLS", "HWH", "3A", "GN");
        verify(availability).evict("12301", "20260915", "NDLS", "HWH", "3A", "TQ");
    }

    @Test
    void availabilityForUnknownTrainIs404() {
        when(list.fetch("NDLS", "HWH", "20260915")).thenReturn(List.of(train("11111", "06:00", "SL")));
        assertThatThrownBy(() -> service.availability(new TrainSearchUseCase.AvailabilityInput(
                "99999", "NDLS", "HWH", "20260915", List.of("GN"), false)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
