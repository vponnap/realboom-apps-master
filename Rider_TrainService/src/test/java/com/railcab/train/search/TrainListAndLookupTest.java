package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.BoardingStationItem;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainListAndLookupTest {

    private static void assertStatus(Runnable call, HttpStatus status) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
    }

    // ---- train list ----

    @Test
    void trainListParsesAndDropsMalformedEntries() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok("""
                {"trainBtwnStnsList":[
                  {"trainNumber":"12301","trainName":"Rajdhani","fromStnCode":"ndls","toStnCode":"HWH",
                   "avlClasses":["1A","2a","3A","../x"],"departureTime":"16:55","arrivalTime":"10:00","duration":"17:05","distance":1447},
                  {"trainNumber":"12301/../x","trainName":"Evil"},
                  {"trainName":"No number"}]}
                """));
        TrainListFetcher fetcher = new TrainListFetcher(client);

        List<TrainListFetcher.TrainListItem> trains = fetcher.fetch("NDLS", "HWH", "20260915");
        fetcher.fetch("NDLS", "HWH", "20260915");

        assertThat(trains).hasSize(1);
        TrainListFetcher.TrainListItem t = trains.get(0);
        assertThat(t.fromStnCode()).isEqualTo("NDLS");
        assertThat(t.avlClasses()).containsExactly("1A", "2A", "3A");
        assertThat(t.distance()).isEqualTo(1447.0);
        verify(client, times(1)).getResult(eq("http://irctc.test/enq/tatwnstns/NDLS/HWH/20260915"), any(), any(Duration.class));
    }

    @Test
    void trainListMapsIrctcFailuresInsteadOfHidingThem() {
        IrctcClient client = SearchTestSupport.client();
        TrainListFetcher fetcher = new TrainListFetcher(client);

        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT));
        assertStatus(() -> fetcher.fetch("NDLS", "HWH", "20260915"), HttpStatus.GATEWAY_TIMEOUT);
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.CIRCUIT_OPEN));
        assertStatus(() -> fetcher.fetch("NDLS", "HWH", "20260915"), HttpStatus.SERVICE_UNAVAILABLE);
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.HTTP_ERROR));
        assertStatus(() -> fetcher.fetch("NDLS", "HWH", "20260915"), HttpStatus.BAD_GATEWAY);
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.TRANSPORT_ERROR));
        assertStatus(() -> fetcher.fetch("NDLS", "HWH", "20260915"), HttpStatus.BAD_GATEWAY);
    }

    @Test
    void emptyTrainListIsAnEmptyListNotAnError() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok("{}"));
        assertThat(new TrainListFetcher(client).fetch("NDLS", "HWH", "20260915")).isEmpty();
    }

    // ---- schedule ----

    @Test
    void scheduleFetcherReadsRunningDays() {
        ScheduleFetcher.ScheduleData s = ScheduleFetcher.parse(SearchTestSupport.json("""
                {"stationList":[{"stationCode":"NDLS","dayCount":1},{"stationCode":"HWH","dayCount":2}],
                 "trainRunsOnMon":"Y","trainRunsOnTue":"N","trainRunsOnSun":"Y"}"""));
        assertThat(s.runningDays()).containsExactly("Mon", "Sun");
        assertThat(s.stationList()).hasSize(2);
        assertThat(ScheduleFetcher.parse(SearchTestSupport.json("{}"))).isNull();
    }

    @Test
    void scheduleEnquiryAddsDisplayFields() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), anyMap(), any(Duration.class))).thenReturn(SearchTestSupport.ok("""
                {"trainName":"Rajdhani","stationList":[
                  {"stationCode":"NDLS","stationName":"NEW DELHI","arrivalTime":"SOURCE","departureTime":"16:55","dayCount":1},
                  {"stationCode":"HWH","stationName":"HOWRAH","arrivalTime":"10:00","departureTime":"DESTINATION","dayCount":2}]}
                """));
        TrainScheduleEnquiryService service = new TrainScheduleEnquiryService(client);

        JsonNode out = service.getSchedule("12301", "20260915");

        assertThat(out.get("journeyDateFormatted").asText()).isEqualTo("TUE, 15 SEP 2026");
        assertThat(out.get("fromStationCode").asText()).isEqualTo("NDLS");
        assertThat(out.get("toStationName").asText()).isEqualTo("HOWRAH");
        assertThat(out.get("stationList").get(0).get("arrivalDisplay").asText()).isEqualTo("N.A");
        assertThat(out.get("stationList").get(1).get("departureDisplay").asText()).isEqualTo("N.A");
        assertThat(out.get("stationList").get(1).get("dayDisplay").asText()).isEqualTo("Day-2");
        assertThat(out.get("stationList").get(0).get("stationDisplay").asText()).isEqualTo("NEW DELHI - NDLS");
        verify(client).getResult(eq("http://irctc.test/enq/trnscheduleEnq/12301"), eq(Map.of("journeyDate", "20260915")), any(Duration.class));
    }

    @Test
    void scheduleEnquiryNotFoundAndFailures() {
        IrctcClient client = SearchTestSupport.client();
        TrainScheduleEnquiryService service = new TrainScheduleEnquiryService(client);

        when(client.getResult(anyString(), anyMap(), any(Duration.class))).thenReturn(SearchTestSupport.ok("{\"trainName\":\"x\"}"));
        assertStatus(() -> service.getSchedule("12301", "20260915"), HttpStatus.NOT_FOUND);
        when(client.getResult(anyString(), anyMap(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT));
        assertStatus(() -> service.getSchedule("12301", "20260915"), HttpStatus.GATEWAY_TIMEOUT);
    }

    // ---- PNR ----

    @Test
    void pnrIsEnrichedWithStationNames() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok(
                "{\"sourceStation\":\"NDLS\",\"destinationStation\":\"ZZZ\",\"boardingPoint\":7}"));
        StationDirectory directory = mock(StationDirectory.class);
        when(directory.codeToNameMap()).thenReturn(Map.of("NDLS", "NEW DELHI"));
        TrainPnrService service = new TrainPnrService(client, directory);

        JsonNode out = service.lookup("1234567890");

        assertThat(out.get("sourceStationName").asText()).isEqualTo("NEW DELHI");
        assertThat(out.get("destinationStationName").asText()).isEqualTo("ZZZ");
        assertThat(out.get("boardingPointName").asInt()).isEqualTo(7);
        assertThat(out.has("reservationUptoName")).isFalse();
        verify(client).getResult(eq("http://irctc.test/enq/pnrenquiry/1234567890"), any(), any(Duration.class));
    }

    @Test
    void pnrValidatesAndMapsFailures() {
        IrctcClient client = SearchTestSupport.client();
        TrainPnrService service = new TrainPnrService(client, mock(StationDirectory.class));

        assertStatus(() -> service.lookup("12345"), HttpStatus.BAD_REQUEST);
        assertThat(service.fetchPnrStatus("abc")).isNull();
        verify(client, times(0)).getResult(anyString(), any(), any(Duration.class));

        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.HTTP_ERROR));
        assertStatus(() -> service.lookup("1234567890"), HttpStatus.BAD_GATEWAY);
        assertThat(service.fetchPnrStatus("1234567890")).isNull();
    }

    // ---- GST pin ----

    @Test
    void gstPinUsesConfiguredUserRegistrationUrlAndProjectsFields() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok(
                "{\"state\":\"KA\",\"cityList\":[\"BLR\"],\"secret\":\"drop\"}"));
        TrainGstPinService service = new TrainGstPinService(client);

        JsonNode out = service.fetch("560001");

        assertThat(out.get("state").asText()).isEqualTo("KA");
        assertThat(out.get("stateList").isArray()).isTrue();
        assertThat(out.has("secret")).isFalse();
        verify(client).getResult(eq("http://irctc.test/userreg/pin/560001"), any(), any(Duration.class));
        assertStatus(() -> service.fetch("56"), HttpStatus.BAD_REQUEST);
    }

    // ---- boarding stations ----

    @Test
    void boardingStationsJoinScheduleTimings() {
        List<BoardingStationItem> items = TrainBoardingStationsService.join(
                SearchTestSupport.json("""
                        {"boardingStationList":[{"stnNameCode":"NEW DELHI-NDLS"},{"stnNameCode":"KANPUR CENTRAL-CNB"},
                                                {"stnNameCode":"HOWRAH"},{"stnNameCode":"MYSTERY"}]}"""),
                SearchTestSupport.json("""
                        {"stationList":[{"stationCode":"NDLS","stationName":"NEW DELHI","arrivalTime":"SOURCE","departureTime":"16:55","haltTime":"--","dayCount":1},
                                        {"stationCode":"HWH","stationName":"HOWRAH","arrivalTime":"10:00","dayCount":2}]}"""));

        assertThat(items).hasSize(4);
        assertThat(items.get(0)).isEqualTo(new BoardingStationItem("NEW DELHI", "NDLS", "SOURCE", "16:55", "--", 1));
        assertThat(items.get(1).stationCode()).isEqualTo("CNB");
        assertThat(items.get(1).dayCount()).isEqualTo(1);
        // no dash: the code is looked up by station name in the schedule
        assertThat(items.get(2).stationCode()).isEqualTo("HWH");
        assertThat(items.get(2).dayCount()).isEqualTo(2);
        assertThat(items.get(3).stationCode()).isNull();
    }

    @Test
    void boardingStationsRequireBoardingListButNotSchedule() {
        IrctcClient client = SearchTestSupport.client();
        when(client.getResult(anyString(), any(), any(Duration.class))).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            return url.contains("boardingstationenq")
                    ? SearchTestSupport.ok("{\"boardingStationList\":[{\"stnNameCode\":\"NEW DELHI-NDLS\"}]}")
                    : SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT);
        });
        TrainBoardingStationsService service = new TrainBoardingStationsService(client);

        var payload = service.fetch("12301", "20260915", "NDLS", "HWH", "3A");
        assertThat(payload.boardingPoints()).hasSize(1);
        assertThat(payload.boardingPoints().get(0).arrivalTime()).isNull();

        IrctcClient down = SearchTestSupport.client();
        when(down.getResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT));
        assertStatus(() -> new TrainBoardingStationsService(down).fetch("12301", "20260915", "NDLS", "HWH", "3A"),
                HttpStatus.GATEWAY_TIMEOUT);
    }
}
