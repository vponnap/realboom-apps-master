package com.railcab.train.search;

import com.railcab.train.search.AvailabilityAssembler.ClassQuota;
import com.railcab.train.search.dto.ClassData;
import com.railcab.train.search.dto.QuotaAvailability;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AvailabilityAssemblerTest {

    private static QuotaAvailability fetched(com.railcab.train.common.money.Money fare) {
        QuotaAvailability n = AvailabilityFetcher.nullQuota();
        return new QuotaAvailability(fare, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, n.availability(), null, null, null, null, null, null, null, true, 1L, null);
    }

    @Test
    void pairsAreClassMajor() {
        assertThat(AvailabilityAssembler.pairs(List.of("SL", "3A"), List.of("GN", "TQ")))
                .containsExactly(new ClassQuota("SL", "GN"), new ClassQuota("SL", "TQ"),
                        new ClassQuota("3A", "GN"), new ClassQuota("3A", "TQ"));
    }

    @Test
    void mergeKeepsPlaceholdersForMissingResults() {
        List<String> classes = List.of("SL", "3A");
        List<String> quotas = List.of("GN", "TQ");
        List<ClassQuota> pairs = AvailabilityAssembler.pairs(classes, quotas);
        QuotaAvailability slGn = fetched(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("500.0"), "INR"));
        QuotaAvailability aGn = fetched(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("1500.0"), "INR"));

        Map<String, Map<String, QuotaAvailability>> merged = AvailabilityAssembler.merge(
                classes, quotas, pairs, Arrays.asList(slGn, null, aGn, null));

        assertThat(merged.keySet()).containsExactly("SL", "3A");
        assertThat(merged.get("SL").get("GN")).isSameAs(slGn);
        assertThat(merged.get("3A").get("GN")).isSameAs(aGn);
        assertThat(merged.get("SL").get("TQ").dataFetched()).isFalse();
        assertThat(merged.get("3A").keySet()).containsExactly("GN", "TQ");
    }

    @Test
    void mergeToleratesPartialPairLists() {
        // the search deadline can cut the pair list short
        Map<String, Map<String, QuotaAvailability>> merged = AvailabilityAssembler.merge(
                List.of("SL", "3A"), List.of("GN"), List.of(new ClassQuota("SL", "GN")), Arrays.asList(fetched(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("1.0"), "INR"))));
        assertThat(merged.get("SL").get("GN").dataFetched()).isTrue();
        assertThat(merged.get("3A").get("GN").dataFetched()).isFalse();
    }

    @Test
    void hideUnavailableDropsConfirmedUnbookableButKeepsRetryable() {
        List<String> classes = List.of("SL", "3A", "1A");
        List<String> quotas = List.of("GN", "TQ");
        List<ClassQuota> pairs = AvailabilityAssembler.pairs(classes, quotas);
        // SL: GN bookable, TQ confirmed unbookable. 3A: GN confirmed unbookable, TQ not fetched. 1A: both unbookable
        List<QuotaAvailability> settled = Arrays.asList(
                fetched(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("500.0"), "INR")), fetched(null),
                fetched(null), null,
                fetched(null), fetched(null));

        List<ClassData> filtered = AvailabilityAssembler.hideUnavailable(AvailabilityAssembler.toClassData(
                classes, AvailabilityAssembler.merge(classes, quotas, pairs, settled)));

        assertThat(filtered).extracting(ClassData::trainClass).containsExactly("SL", "3A");
        assertThat(filtered.get(0).quotas().keySet()).containsExactly("GN");
        assertThat(filtered.get(1).quotas().keySet()).containsExactly("TQ");
    }
}
