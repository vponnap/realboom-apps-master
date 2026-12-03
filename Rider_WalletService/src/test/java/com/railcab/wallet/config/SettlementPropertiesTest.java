package com.railcab.wallet.config;

import com.railcab.wallet.application.SettlementSettings;
import com.railcab.wallet.application.WalletCommands.SaleSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** railcab.wallet.settlement.*: holding is switched off only by hold-enabled=false, never by an empty source list. */
class SettlementPropertiesTest {

    private static SettlementProperties bind(Map<String, String> values) {
        Map<String, String> source = new HashMap<>();
        values.forEach((k, v) -> source.put("railcab.wallet.settlement." + k, v));
        return new Binder(new MapConfigurationPropertySource(source))
                .bindOrCreate("railcab.wallet.settlement", Bindable.of(SettlementProperties.class));
    }

    @Test
    void anEmptyEnvironmentValueBindsAsAnEmptySet() {
        // WALLET_SETTLEMENT_PENDING_SOURCES= (empty) resolves the placeholder to "" and Spring binds an EMPTY set (not null):
        // before hold-enabled existed that silently meant "hold nothing"; it now means the default list
        Set<SaleSource> raw = bind(Map.of("pending-sources", "")).pendingSources();
        assertThat(raw).isNotNull().isEmpty();
    }

    @Test
    void anEmptySourceListKeepsTheDefaultHolding() {
        SettlementSettings settings = bind(Map.of("pending-sources", "")).toSettings();

        assertThat(settings.pendingSources()).containsExactlyInAnyOrder(SaleSource.GATEWAY, SaleSource.CASH);
        assertThat(settings.pending(SaleSource.GATEWAY)).isTrue();
    }

    @Test
    void nothingSetHoldsGatewayAndCash() {
        SettlementSettings settings = bind(Map.of()).toSettings();

        assertThat(settings.pendingSources()).containsExactlyInAnyOrder(SaleSource.GATEWAY, SaleSource.CASH);
        assertThat(settings.staleAfter()).isEqualTo(Duration.ofDays(3));
    }

    @Test
    void holdEnabledFalseSettlesEverySaleAtOnce() {
        SettlementSettings settings = bind(Map.of("hold-enabled", "false", "pending-sources", "GATEWAY,CASH")).toSettings();

        assertThat(settings.pendingSources()).isEmpty();
        assertThat(settings.pending(SaleSource.CASH)).isFalse();
    }

    @Test
    void anExplicitListIsHonouredAndWalletNeverWaits() {
        SettlementSettings settings = bind(Map.of("hold-enabled", "true", "pending-sources", "GATEWAY,WALLET",
                "stale-after", "P1D")).toSettings();

        assertThat(settings.pendingSources()).containsExactly(SaleSource.GATEWAY);
        assertThat(settings.staleAfter()).isEqualTo(Duration.ofDays(1));
    }
}
