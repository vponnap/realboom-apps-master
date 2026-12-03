package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.AvailabilityEntry;
import com.railcab.train.search.dto.QuotaAvailability;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AvailabilityFetcherTest {

    private static final String FULL = """
            {"totalCollectibleAmount": 1250.5, "baseFare": 1000, "tatkalFare": 0, "totalFare": 1200,
             "bkgCfg": {"travelInsuranceEnabled": "TRUE", "foodChoiceEnabled": "false", "seniorCitizenApplicable": true,
                        "maxARPDays": 120, "applicableBerthTypes": ["LB","UB","XX"],
                        "foodOption": {"optionValue":"V","label":"Veg","desc":"d"}},
             "avlDayList": [
               {"availablityDate":"15-9-2026","availablityStatus":"AVAILABLE-0003"},
               {"availablityDate":"16-9-2026","availablityStatus":"AVAILABLE-0042"},
               {"availablityDate":"17-9-2026","availablityStatus":"RAC12"},
               {"availablityDate":"18-9-2026","availablityStatus":"GNWL5","wlType":"GNWL"},
               {"availablityDate":"19-9-2026","availablityStatus":"TQWL3"},
               {"availablityDate":"20-9-2026","availablityStatus":"REGRET"}]}
            """;

    @Test
    void labelsClassifyStatuses() {
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("AVAILABLE-0003")).isEqualTo("Few Seats");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("AVAILABLE-10")).isEqualTo("Few Seats");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("AVAILABLE-11")).isEqualTo("Available");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("available-0042")).isEqualTo("Available");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("RAC 4")).isEqualTo("RAC");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("GNWL12")).isEqualTo("Waitlist");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("TQWL3")).isEqualTo("Waitlist");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("PQWL2/WL1")).isEqualTo("Waitlist");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("REGRET")).isEqualTo("Not Available");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel("AVAILABLE-99999999999999999999")).isEqualTo("Available");
        assertThat(AvailabilityFetcher.parseAvailabilityLabel(null)).isEqualTo("Not Available");
    }

    @Test
    void parseBuildsFaresEntriesAndConfig() {
        QuotaAvailability q = AvailabilityFetcher.parse(SearchTestSupport.json(FULL));

        assertThat(q.dataFetched()).isTrue();
        assertThat(q.fare().value()).isEqualByComparingTo("1250.5");
        assertThat(q.fare().code()).isEqualTo("INR");
        assertThat(q.baseFare().value()).isEqualByComparingTo("1000.0");
        assertThat(q.tatkalFare().value()).isZero();
        assertThat(q.travelInsuranceEnabled()).isTrue();
        assertThat(q.foodChoiceEnabled()).isFalse();
        assertThat(q.seniorCitizenApplicable()).isTrue();
        assertThat(q.maxARPDays()).isEqualTo(120);
        assertThat(q.foodOption().label()).isEqualTo("Veg");
        assertThat(q.applicableBerthTypes()).containsExactly("LB", "UB", "XX");
        // unknown berth code XX has no label and is left out of the dropdown
        assertThat(q.applicableBerthTypesDropdown()).extracting("code").containsExactly("LB", "UB");
        assertThat(q.availability()).extracting(AvailabilityEntry::availabilityLabel)
                .containsExactly("Few Seats", "Available", "RAC", "Waitlist", "Waitlist", "Not Available");
        assertThat(q.availability().get(3).wlType()).isEqualTo("GNWL");
        assertThat(q.cachedAt()).isNotNull();
    }

    @Test
    void errorPayloadWithoutFareOrDaysIsNotData() {
        assertThat(AvailabilityFetcher.parse(SearchTestSupport.json("{\"errorMessage\":\"Booking window closed\"}"))).isNull();
        // an error message next to real data is still data
        assertThat(AvailabilityFetcher.parse(SearchTestSupport.json(
                "{\"errorMessage\":\"warn\",\"totalCollectibleAmount\":10}"))).isNotNull();
    }

    @Test
    void nullQuotaIsTheUnfetchedPlaceholder() {
        QuotaAvailability q = AvailabilityFetcher.nullQuota();
        assertThat(q.dataFetched()).isFalse();
        assertThat(q.fare()).isNull();
        assertThat(q.availability()).isEmpty();
    }

    @Test
    void fetchPostsCredentialsFromPropertiesAndCaches() {
        IrctcClient client = SearchTestSupport.client();
        when(client.postResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok(FULL));
        AvailabilityFetcher fetcher = new AvailabilityFetcher(client);

        QuotaAvailability a = fetcher.fetch("12301", "20260915", "NDLS", "HWH", "3A", "GN");
        QuotaAvailability b = fetcher.fetch("12301", "20260915", "NDLS", "HWH", "3A", "GN");

        assertThat(a).isSameAs(b);
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> body = ArgumentCaptor.forClass(Map.class);
        verify(client, times(1)).postResult(url.capture(), body.capture(), any(Duration.class));
        assertThat(url.getValue()).isEqualTo("http://irctc.test/enq/avlFareenquiry/12301/20260915/NDLS/HWH/3A/GN/N");
        assertThat(body.getValue()).containsEntry("masterId", "MASTER").containsEntry("wsUserLogin", "LOGIN")
                .containsEntry("wsUserTransactionPassword", "TXN");

        fetcher.evict("12301", "20260915", "NDLS", "HWH", "3A", "GN");
        fetcher.fetch("12301", "20260915", "NDLS", "HWH", "3A", "GN");
        verify(client, times(2)).postResult(anyString(), any(), any(Duration.class));
    }

    @Test
    void failuresAreNullForFetchAndMappedForFetchOrThrow() {
        IrctcClient client = mock(IrctcClient.class);
        when(client.properties()).thenReturn(SearchTestSupport.PROPS);
        AvailabilityFetcher fetcher = new AvailabilityFetcher(client);

        when(client.postResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.fail(IrctcResult.Kind.TIMEOUT));
        assertThat(fetcher.fetch("12301", "20260915", "NDLS", "HWH", "3A", "GN")).isNull();
        assertThatThrownBy(() -> fetcher.fetchOrThrow("12301", "20260915", "NDLS", "HWH", "3A", "GN"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));

        when(client.postResult(anyString(), any(), any(Duration.class))).thenReturn(SearchTestSupport.ok("{\"errorMessage\":\"x\"}"));
        assertThatThrownBy(() -> fetcher.fetchOrThrow("12301", "20260915", "NDLS", "HWH", "3A", "GN"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
