package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

/** The startup log states whether paid sales are booked, and the journal is on unless switched off. */
class SaleJournalModeReporterTest {

    @Test
    void theJournalIsOnByDefault() {
        SaleJournalProperties bound = new Binder(new MapConfigurationPropertySource(Map.of()))
                .bindOrCreate("franchise.sales-journal", Bindable.of(SaleJournalProperties.class));
        assertThat(bound.enabled()).isTrue();
    }

    @Test
    void theJournalCanBeSwitchedOff() {
        SaleJournalProperties bound = new Binder(new MapConfigurationPropertySource(Map.of("franchise.sales-journal.enabled", "false")))
                .bindOrCreate("franchise.sales-journal", Bindable.of(SaleJournalProperties.class));
        assertThat(bound.enabled()).isFalse();
    }

    @Test
    void reportsTheMode() {
        assertThat(new SaleJournalModeReporter(new SaleJournalProperties(true)).report()).startsWith("Sales journal ON");
        assertThat(new SaleJournalModeReporter(new SaleJournalProperties(false)).report()).startsWith("Sales journal OFF")
                .contains("SALES_JOURNAL_DISABLED");
    }
}
