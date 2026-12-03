package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchInputValidatorTest {

    @Test
    void stationCodeIsNormalisedAndStrict() {
        assertThat(SearchInputValidator.stationCode(" ndls ", "from")).isEqualTo("NDLS");
        for (String bad : new String[]{"", "N", "NDLSXX", "ND1", "../x", "NDLS/../", "ND LS", null}) {
            assertThatThrownBy(() -> SearchInputValidator.stationCode(bad, "from"))
                    .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
    }

    @Test
    void trainNoMustBeDigits() {
        assertThat(SearchInputValidator.trainNo(" 12301 ")).isEqualTo("12301");
        for (String bad : new String[]{"", "abc", "12 301", "12301/../x", "123", "1234567", "12301?x=1"}) {
            assertThatThrownBy(() -> SearchInputValidator.trainNo(bad)).isInstanceOf(TrainException.class);
        }
    }

    @Test
    void pnrIsExactlyTenDigits() {
        assertThat(SearchInputValidator.pnr("1234567890")).isEqualTo("1234567890");
        for (String bad : new String[]{"123456789", "12345678901", "12345abcde", "", null}) {
            assertThatThrownBy(() -> SearchInputValidator.pnr(bad)).isInstanceOf(TrainException.class);
        }
    }

    @Test
    void pinCodeIsExactlySixDigits() {
        assertThat(SearchInputValidator.pinCode("560001")).isEqualTo("560001");
        assertThatThrownBy(() -> SearchInputValidator.pinCode("56001")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> SearchInputValidator.pinCode("56000a")).isInstanceOf(TrainException.class);
    }

    @Test
    void datesAreNormalisedOrRejected() {
        assertThat(SearchInputValidator.date("20260915")).isEqualTo("20260915");
        assertThat(SearchInputValidator.date("15-09-2026")).isEqualTo("20260915");
        assertThat(SearchInputValidator.date("2026-09-15")).isEqualTo("20260915");
        assertThatThrownBy(() -> SearchInputValidator.date("2026-13-45"))
                .isInstanceOf(TrainException.class).hasMessageContaining("Invalid date format");
        assertThatThrownBy(() -> SearchInputValidator.date("tomorrow")).isInstanceOf(TrainException.class);
        assertThat(SearchInputValidator.optionalDate("  ")).isNull();
        assertThatThrownBy(() -> SearchInputValidator.optionalDate("bad")).isInstanceOf(TrainException.class);
    }

    @Test
    void quotasDefaultDedupeAndLimit() {
        assertThat(SearchInputValidator.quotas(null)).containsExactly("GN");
        assertThat(SearchInputValidator.quotas(List.of(" "))).containsExactly("GN");
        assertThat(SearchInputValidator.quotas(Arrays.asList("gn", "TQ", "GN", null))).containsExactly("GN", "TQ");
        assertThatThrownBy(() -> SearchInputValidator.quotas(List.of("GN/x"))).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> SearchInputValidator.quotas(List.of("GN", "TQ", "PT", "LD", "HP", "SS")))
                .isInstanceOf(TrainException.class);
    }

    @Test
    void classAndQuotaCodes() {
        assertThat(SearchInputValidator.trainClass("3a")).isEqualTo("3A");
        assertThatThrownBy(() -> SearchInputValidator.trainClass("3A/../")).isInstanceOf(TrainException.class);
        assertThat(SearchInputValidator.quota("tq")).isEqualTo("TQ");
        assertThatThrownBy(() -> SearchInputValidator.quota("T")).isInstanceOf(TrainException.class);
    }

    @Test
    void stationQueryAndLimit() {
        assertThat(SearchInputValidator.stationQuery(" del ")).isEqualTo("del");
        assertThatThrownBy(() -> SearchInputValidator.stationQuery("d")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> SearchInputValidator.stationQuery("x".repeat(51))).isInstanceOf(TrainException.class);
        assertThat(SearchInputValidator.stationLimit("abc")).isEqualTo(10);
        assertThat(SearchInputValidator.stationLimit("0")).isEqualTo(1);
        assertThat(SearchInputValidator.stationLimit("500")).isEqualTo(20);
    }

    @Test
    void requireAllReportsMissing() {
        assertThatThrownBy(() -> SearchInputValidator.requireAll("from, to", "A", " "))
                .isInstanceOf(TrainException.class).hasMessage("Missing required parameters: from, to");
    }
}
