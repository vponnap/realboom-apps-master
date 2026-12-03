package com.railcab.franchise.domain.demand;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/** The recipient list: separators, case, repeats, malformed entries and the cap. */
class DemandAlertRecipientsTest {

    @Test
    void readsCommaAndSemicolonSeparatedAddressesOnceEach() {
        assertThat(DemandAlertRecipients.parse(" A@x.co; b@x.co ,a@x.co,, not-an-email, c@d")).containsExactly("a@x.co", "b@x.co");
        assertThat(DemandAlertRecipients.parse(null)).isEmpty();
        assertThat(DemandAlertRecipients.parse("  ")).isEmpty();
    }

    @Test
    void keepsAtMostTheCap() {
        String many = IntStream.range(0, 15).mapToObj(i -> "p" + i + "@x.co").collect(Collectors.joining(","));

        assertThat(DemandAlertRecipients.parse(many)).hasSize(DemandConstants.ALERT_MAX_RECIPIENTS).startsWith("p0@x.co");
    }
}
