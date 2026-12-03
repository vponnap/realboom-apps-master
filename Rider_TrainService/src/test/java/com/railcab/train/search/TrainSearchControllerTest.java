package com.railcab.train.search;

import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.TrainException;
import com.railcab.train.search.dto.TrainSearchPayload;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TrainSearchControllerTest {

    private TrainSearchUseCase searchUseCase;
    private TrainAvailabilityCalendarService calendar;
    private TrainBoardingStationsService boarding;
    private TrainPnrService pnr;
    private TrainGstPinService gst;
    private TrainScheduleEnquiryService schedule;
    private StationDirectory stations;
    private SearchRateLimiter limiter;
    private TrainSearchController controller;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        searchUseCase = mock(TrainSearchUseCase.class);
        calendar = mock(TrainAvailabilityCalendarService.class);
        boarding = mock(TrainBoardingStationsService.class);
        pnr = mock(TrainPnrService.class);
        gst = mock(TrainGstPinService.class);
        schedule = mock(TrainScheduleEnquiryService.class);
        stations = mock(StationDirectory.class);
        limiter = mock(SearchRateLimiter.class);
        when(limiter.allow(anyString())).thenReturn(true);
        controller = new TrainSearchController(searchUseCase, calendar, boarding, pnr, gst, schedule, stations, limiter);
        request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.9");
    }

    @Test
    void deniedRateLimitAnswers429AndTouchesNothing() {
        when(limiter.allow("10.0.0.9")).thenReturn(false);

        assertThatThrownBy(() -> controller.pnr(request, "1234567890"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> controller.search(request, "NDLS", "HWH", "20260915", null, "false"))
                .isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> controller.stations(request, "del", "5")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> controller.schedule(request, "12301", null)).isInstanceOf(TrainException.class);

        verifyNoInteractions(searchUseCase, calendar, boarding, pnr, gst, schedule, stations);
    }

    @Test
    void clientKeyIsFirstForwardedAddressElseRemoteAddress() {
        request.addHeader("X-Forwarded-For", " 203.0.113.7 , 10.1.1.1");
        controller.stations(request, "del", "5");
        verify(limiter).allow("203.0.113.7");

        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.setRemoteAddr("192.0.2.4");
        assertThat(TrainSearchController.clientKey(direct)).isEqualTo("192.0.2.4");

        MockHttpServletRequest blank = new MockHttpServletRequest();
        blank.addHeader("X-Forwarded-For", "  ");
        blank.setRemoteAddr("192.0.2.5");
        assertThat(TrainSearchController.clientKey(blank)).isEqualTo("192.0.2.5");
    }

    @Test
    void badInputIs400AndNeverReachesIrctcServices() {
        assertBadRequest(() -> controller.pnr(request, "12345"));
        assertBadRequest(() -> controller.gstPin(request, "12ab56"));
        assertBadRequest(() -> controller.search(request, null, "HWH", "20260915", null, "false"));
        assertBadRequest(() -> controller.search(request, "NDLS", "HWH", "20261340", null, "false"));
        assertBadRequest(() -> controller.search(request, "ND/LS", "HWH", "20260915", null, "false"));
        assertBadRequest(() -> controller.availability(request, "12x01", "NDLS", "HWH", "20260915", null, "false"));
        assertBadRequest(() -> controller.availabilityCalendar(request, "12301", "NDLS", "HWH", "20260915", null, "GN"));
        assertBadRequest(() -> controller.availabilityCalendar(request, "12301", "NDLS", "HWH", "20260915", "3A", "G1"));
        assertBadRequest(() -> controller.boardingStations(request, "12301", "20260915", "NDLS", "HWH", "3A/../x"));
        assertBadRequest(() -> controller.boardingStations(request, "12301", "yesterday", "NDLS", "HWH", "3A"));
        assertBadRequest(() -> controller.schedule(request, "../etc", null));
        assertBadRequest(() -> controller.schedule(request, "12301", "not-a-date"));
        assertBadRequest(() -> controller.stations(request, "d", "10"));

        verifyNoInteractions(searchUseCase, calendar, boarding, pnr, gst, schedule, stations);
    }

    @Test
    void searchPassesNormalisedInputAndWrapsInEnvelope() {
        TrainSearchPayload payload = new TrainSearchPayload(List.of(), null);
        when(searchUseCase.search(any())).thenReturn(payload);

        ResponseEntity<CommonResponseObject> res = controller.search(
                request, " ndls ", "hwh", "15-09-2026", List.of("gn", "TQ"), "true");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().getResponseObject()).isSameAs(payload);
        ArgumentCaptor<TrainSearchUseCase.SearchInput> in = ArgumentCaptor.forClass(TrainSearchUseCase.SearchInput.class);
        verify(searchUseCase).search(in.capture());
        assertThat(in.getValue()).isEqualTo(new TrainSearchUseCase.SearchInput(
                "NDLS", "HWH", "20260915", List.of("GN", "TQ"), true));
    }

    private static void assertBadRequest(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
