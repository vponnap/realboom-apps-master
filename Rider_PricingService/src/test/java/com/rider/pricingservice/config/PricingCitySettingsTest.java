package com.rider.pricingservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.ConfigClientOptions;
import com.railcab.configclient.city.CityLocator;
import com.rider.pricingservice.domain.DropOutsideAreaPolicy;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.security.FareQuoteProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** City-aware pricing settings: catalogue defaults without live config, city/organization reads, bad values. */
class PricingCitySettingsTest {

    private final FareQuoteProperties properties = new FareQuoteProperties();

    @Test
    void withoutLiveConfigEveryCitySettingIsTheCatalogueDefault() {
        PricingSettings s = new PricingSettings(properties);

        assertThat(s.zonesEnabled("HYD", "org-a")).isFalse();
        assertThat(s.outsideAreaPerKmFee("HYD", "org-a")).isEqualByComparingTo("0");
        assertThat(s.dropOutsideArea("HYD", "org-a")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
        assertThat(s.longPickupFreeKm("HYD", "org-a")).isEqualByComparingTo("0");
        assertThat(s.longPickupPerKmFee("HYD", "org-a")).isEqualByComparingTo("0");
        assertThat(s.longPickupMaxFee("HYD", "org-a")).isEqualByComparingTo("0");
        assertThat(s.nightStart("HYD", "org-a")).isEqualTo(PricingConstants.NIGHT_START);
        assertThat(s.nightEnd("HYD", "org-a")).isEqualTo(PricingConstants.NIGHT_END);
    }

    @Test
    void liveValuesAreReadForTheCityAndOrganizationWithTheCatalogueFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getBoolean(PricingSettingKeys.ZONES_ENABLED, "HYD", "org-a", false)).thenReturn(true);
        when(client.getDecimal(PricingSettingKeys.OUTSIDE_AREA_PER_KM_FEE, "HYD", "org-a", BigDecimal.ZERO))
                .thenReturn(new BigDecimal("12.5"));
        when(client.getString(PricingSettingKeys.DROP_OUTSIDE_AREA, "HYD", "org-a", "ALLOW")).thenReturn("BLOCK");
        when(client.getString(PricingSettingKeys.NIGHT_START, "HYD", "org-a", "22:00")).thenReturn("21:30");
        when(client.getString(PricingSettingKeys.NIGHT_END, "HYD", "org-a", "06:00")).thenReturn(" 05:00 ");
        PricingSettings s = new PricingSettings(properties, client);

        assertThat(s.zonesEnabled("HYD", "org-a")).isTrue();
        assertThat(s.outsideAreaPerKmFee("HYD", "org-a")).isEqualByComparingTo("12.5");
        assertThat(s.dropOutsideArea("HYD", "org-a")).isEqualTo(DropOutsideAreaPolicy.BLOCK);
        assertThat(s.nightStart("HYD", "org-a")).isEqualTo(LocalTime.of(21, 30));
        assertThat(s.nightEnd("HYD", "org-a")).isEqualTo(LocalTime.of(5, 0));
    }

    @Test
    void negativeOrMalformedValuesFallBack() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDecimal(eq(PricingSettingKeys.LONG_PICKUP_MAX_FEE), anyString(), isNull(), eq(BigDecimal.ZERO)))
                .thenReturn(new BigDecimal("-1"));
        when(client.getDecimal(eq(PricingSettingKeys.LONG_PICKUP_FREE_KM), anyString(), isNull(), eq(BigDecimal.ZERO)))
                .thenReturn(null);
        when(client.getString(eq(PricingSettingKeys.NIGHT_START), anyString(), isNull(), anyString())).thenReturn("10pm");
        when(client.getString(eq(PricingSettingKeys.NIGHT_END), anyString(), isNull(), anyString())).thenReturn(" ");
        when(client.getString(eq(PricingSettingKeys.DROP_OUTSIDE_AREA), anyString(), isNull(), anyString())).thenReturn("SOMETIMES");
        PricingSettings s = new PricingSettings(properties, client);

        assertThat(s.longPickupMaxFee("HYD", null)).isEqualByComparingTo("0");
        assertThat(s.longPickupFreeKm("HYD", null)).isEqualByComparingTo("0");
        assertThat(s.nightStart("HYD", null)).isEqualTo(PricingConstants.NIGHT_START);
        assertThat(s.nightEnd("HYD", null)).isEqualTo(PricingConstants.NIGHT_END);
        assertThat(s.dropOutsideArea("HYD", null)).isEqualTo(DropOutsideAreaPolicy.ALLOW);
    }

    @Test
    void configBeansBuildTheClientAndTheCityLocatorWithTheSameOptions() {
        ConfigClientConfig config = new ConfigClientConfig();
        ConfigClientOptions options = config.configClientOptions("token", 15);

        assertThat(options.pollInterval()).isEqualTo(Duration.ofSeconds(15));
        ConfigClient client = config.configClient("http://localhost:1", options);
        CityLocator locator = config.cityLocator("http://localhost:1", options);
        assertThat(client).isNotNull();
        assertThat(locator).isNotNull();
        client.close();
    }
}
