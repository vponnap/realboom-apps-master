package com.fooddelivery.customer.sales.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class RetryBackoffAndPropertiesTest {

  private static final Duration BASE = Duration.ofMinutes(1);
  private static final Duration MAX = Duration.ofHours(6);

  @Test
  void doublesPerFailureUpToTheCap() {
    assertThat(RetryBackoff.delay(0, BASE, MAX)).isEqualTo(Duration.ofMinutes(1));
    assertThat(RetryBackoff.delay(1, BASE, MAX)).isEqualTo(Duration.ofMinutes(2));
    assertThat(RetryBackoff.delay(3, BASE, MAX)).isEqualTo(Duration.ofMinutes(8));
    assertThat(RetryBackoff.delay(20, BASE, MAX)).isEqualTo(MAX);
    assertThat(RetryBackoff.delay(10_000, BASE, MAX)).isEqualTo(MAX);
    assertThat(RetryBackoff.delay(-1, BASE, MAX)).isEqualTo(BASE);
    assertThat(RetryBackoff.delay(30, Duration.ofDays(36500), Duration.ofDays(36600)))
        .isEqualTo(Duration.ofDays(36600));
  }

  private static FoodSalesJournalProperties props(
      boolean enabled, String url, String token, String tenant, int batch) {
    return new FoodSalesJournalProperties(
        enabled,
        url,
        token,
        tenant,
        "FOOD_DELIVER_APP",
        "INR",
        ZoneId.of("Asia/Kolkata"),
        batch,
        30000,
        BASE,
        MAX,
        50,
        Duration.ofMinutes(2),
        Duration.ofSeconds(10));
  }

  @Test
  void offNeedsNothing() {
    assertThat(props(false, "", "", "", 0).enabled()).isFalse();
  }

  @Test
  void onRefusesToStartWithoutUrlTokenOrOrganization() {
    assertThatThrownBy(() -> props(true, "", "t", "default", 10))
        .hasMessageContaining("franchise-base-url");
    assertThatThrownBy(() -> props(true, "http://f", " ", "default", 10))
        .hasMessageContaining("RIDER_INTERNAL_SERVICE_TOKEN");
    assertThatThrownBy(() -> props(true, "http://f", "t", null, 10))
        .hasMessageContaining("tenant-id");
    assertThatThrownBy(() -> props(true, "http://f", "t", "default", 0))
        .hasMessageContaining("batch-size");
    assertThat(props(true, "http://f", "t", "default", 10).enabled()).isTrue();
  }

  private static FoodSalesJournalProperties bind(java.util.Map<String, String> values) {
    return new org.springframework.boot.context.properties.bind.Binder(
            new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(
                values))
        .bindOrCreate("food.sales-journal", FoodSalesJournalProperties.class);
  }

  @Test
  void bindsOffByDefaultWithTheFoodAppCode() {
    FoodSalesJournalProperties p = bind(java.util.Map.of());
    assertThat(p.enabled()).isFalse();
    assertThat(p.appCode()).isEqualTo("FOOD_DELIVER_APP");
    assertThat(p.zone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
    assertThat(p.retryMax()).isEqualTo(MAX);
  }

  @Test
  void bindsAnEnabledConfiguration() {
    FoodSalesJournalProperties p =
        bind(
            java.util.Map.of(
                "food.sales-journal.enabled", "true",
                "food.sales-journal.franchise-base-url", "http://franchise:8080",
                "food.sales-journal.service-token", "t",
                "food.sales-journal.tenant-id", "default",
                "food.sales-journal.zone", "UTC",
                "food.sales-journal.retry-base", "30s"));
    assertThat(p.enabled()).isTrue();
    assertThat(p.zone()).isEqualTo(ZoneId.of("UTC"));
    assertThat(p.retryBase()).isEqualTo(Duration.ofSeconds(30));
  }
}
