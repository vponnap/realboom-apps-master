package com.fooddelivery.customer.sales.application;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The food sales journal ({@code food.sales-journal.*}): each delivered, paid order is posted to
 * Rider_FranchiseService's ledger as a FOOD_ORDER_DELIVERED sale. Off by default (Royal Food is not
 * live); when it is switched on, the franchise URL, the service token and the organization are
 * required and the application refuses to start without them.
 *
 * @param enabled {@code FOOD_SALES_JOURNAL_ENABLED}; off = nothing is recorded or sent
 * @param franchiseBaseUrl {@code FOOD_SALES_JOURNAL_FRANCHISE_BASE_URL}, e.g. the gateway-internal
 *     address of Rider_FranchiseService
 * @param serviceToken {@code RIDER_INTERNAL_SERVICE_TOKEN}, the shared internal service token
 * @param tenantId {@code FOOD_SALES_JOURNAL_TENANT_ID}, the organization id the sales belong to
 *     (this product has no organizations of its own, so it is set per deployment, never defaulted)
 * @param appCode the application code in UAM's catalogue
 * @param currency the currency of order amounts
 * @param zone the time zone that decides a sale's day
 * @param batchSize how many sales one run posts at most
 * @param pollIntervalMs pause between runs
 * @param retryBase first wait after an attempt that did not book; doubles per attempt
 * @param retryMax the longest wait between attempts
 * @param maxAttempts after this many attempts a sale is PARKED for an operator
 * @param lease how long a claimed sale is hidden from other instances while it is being posted
 * @param timeout connect and read timeout of the franchise call
 */
@ConfigurationProperties(prefix = "food.sales-journal")
public record FoodSalesJournalProperties(
    @DefaultValue("false") boolean enabled,
    @DefaultValue("") String franchiseBaseUrl,
    @DefaultValue("") String serviceToken,
    @DefaultValue("") String tenantId,
    @DefaultValue("FOOD_DELIVER_APP") String appCode,
    @DefaultValue("INR") String currency,
    @DefaultValue("Asia/Kolkata") ZoneId zone,
    @DefaultValue("50") int batchSize,
    @DefaultValue("30000") long pollIntervalMs,
    @DefaultValue("PT1M") Duration retryBase,
    @DefaultValue("PT6H") Duration retryMax,
    @DefaultValue("50") int maxAttempts,
    @DefaultValue("PT2M") Duration lease,
    @DefaultValue("PT10S") Duration timeout) {

  public FoodSalesJournalProperties {
    if (enabled) {
      require(franchiseBaseUrl, "food.sales-journal.franchise-base-url");
      require(serviceToken, "food.sales-journal.service-token (RIDER_INTERNAL_SERVICE_TOKEN)");
      require(tenantId, "food.sales-journal.tenant-id");
      require(appCode, "food.sales-journal.app-code");
      if (batchSize < 1 || maxAttempts < 1) {
        throw new IllegalStateException(
            "food.sales-journal.batch-size and max-attempts must be at least 1");
      }
    }
  }

  private static void require(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(
          name + " must be set when food.sales-journal.enabled is true");
    }
  }
}
