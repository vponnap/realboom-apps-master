package com.railcab.wallet.application.statement;

import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.StatementCategory;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class StatementCategoryAndCsvTest {

    @Test
    void everyJournalTypeHasACategoryAndEveryCategoryALabel() {
        for (JournalType t : JournalType.values()) {
            assertThat(StatementCategory.of(t)).as(t.name()).isNotNull();
        }
        for (StatementCategory c : StatementCategory.values()) {
            assertThat(StatementConstants.CATEGORY_LABELS).containsKey(c);
        }
        assertThat(StatementCategory.of(JournalType.FRANCHISE_COMMISSION)).isEqualTo(StatementCategory.FRANCHISE_COMMISSION);
        assertThat(StatementCategory.of(JournalType.RIDE_CASH_SALE)).isEqualTo(StatementCategory.RIDE);
        assertThat(StatementCategory.of(JournalType.DRIVER_PAYOUT_RETURN)).isEqualTo(StatementCategory.DRIVER_PAYOUT);
        assertThat(StatementCategory.ofName("FUTURE_TYPE")).isEqualTo(StatementCategory.OTHER);
    }

    @Test
    void monthBoundaryIsMidnightInKolkata() {
        StatementPeriod p = StatementPeriod.of("2026-10", java.time.ZoneId.of("Asia/Kolkata"),
                Clock.fixed(Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC));
        assertThat(p.from()).isEqualTo(Instant.parse("2026-09-30T18:30:00Z"));
        assertThat(p.to()).isEqualTo(Instant.parse("2026-10-31T18:30:00Z"));
    }
}
