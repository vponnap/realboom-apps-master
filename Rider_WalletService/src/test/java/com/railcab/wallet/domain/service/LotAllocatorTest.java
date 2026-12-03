package com.railcab.wallet.domain.service;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.LotSourceType;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LotAllocatorTest {

    private static final Instant T0 = Instant.parse("2026-10-01T00:00:00Z");
    private static final UUID WALLET = UUID.randomUUID();

    private final LotAllocator allocator = new LotAllocator();

    private static CreditLot lot(String app, String remaining, int minute) {
        return new CreditLot(UUID.randomUUID(), WALLET, UUID.randomUUID(), app, LotSourceType.AGENT_LOAD, "agent-1",
                Money.of("1000"), Money.of(remaining), null, T0.plusSeconds(60L * minute));
    }

    @Test
    void drawsOldestFirstAcrossLotsFromDifferentApps() {
        CreditLot matrimony = lot("MATRIMONY", "300", 0);
        CreditLot food = lot("FOOD", "200", 1);
        CreditLot bestride = lot("BESTRIDE", "1000", 2);

        List<LotAllocator.Draw> draws = allocator.drawFifo(List.of(matrimony, food, bestride), Money.of("450"));

        assertThat(draws).hasSize(2);
        assertThat(draws.get(0).lot().sourceAppCode()).isEqualTo("MATRIMONY");
        assertThat(draws.get(0).amount()).isEqualTo(Money.of("300"));
        assertThat(draws.get(1).lot().sourceAppCode()).isEqualTo("FOOD");
        assertThat(draws.get(1).amount()).isEqualTo(Money.of("150"));
        assertThat(draws.stream().map(LotAllocator.Draw::amount).reduce(Money.ZERO, Money::plus))
                .isEqualTo(Money.of("450"));
    }

    @Test
    void skipsEmptyLotsAndStopsWhenSatisfied() {
        CreditLot empty = lot("MATRIMONY", "0", 0);
        CreditLot full = lot("BESTRIDE", "100", 1);
        CreditLot untouched = lot("FOOD", "100", 2);

        List<LotAllocator.Draw> draws = allocator.drawFifo(List.of(empty, full, untouched), Money.of("100"));

        assertThat(draws).singleElement().satisfies(d -> {
            assertThat(d.lot().id()).isEqualTo(full.id());
            assertThat(d.amount()).isEqualTo(Money.of("100"));
        });
    }

    @Test
    void refusesWhenTheLotsHoldTooLittle() {
        assertThatThrownBy(() -> allocator.drawFifo(List.of(lot("MATRIMONY", "10", 0)), Money.of("10.01")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));
    }

    @Test
    void refusesNonPositiveAmounts() {
        assertThatThrownBy(() -> allocator.drawFifo(List.of(lot("MATRIMONY", "10", 0)), Money.ZERO))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));
    }
}
