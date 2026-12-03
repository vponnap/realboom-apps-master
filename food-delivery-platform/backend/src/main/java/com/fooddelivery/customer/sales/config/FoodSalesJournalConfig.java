package com.fooddelivery.customer.sales.config;

import com.fooddelivery.customer.sales.adapter.out.FranchiseLedgerHttpClient;
import com.fooddelivery.customer.sales.application.FoodSalesJournalProperties;
import com.fooddelivery.customer.sales.domain.SalesLedger;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

/** Wiring of the food sales journal: the franchise ledger client, the clock and scheduling. */
@Configuration
@EnableScheduling
public class FoodSalesJournalConfig {

  @Bean
  @ConditionalOnMissingBean
  Clock clock() {
    return Clock.systemUTC();
  }

  /** The franchise ledger client, with explicit connect and read timeouts. */
  @Bean
  SalesLedger franchiseSalesLedger(FoodSalesJournalProperties properties) {
    HttpClient http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
    requests.setReadTimeout(properties.timeout());
    RestClient.Builder builder = RestClient.builder().requestFactory(requests);
    if (!properties.franchiseBaseUrl().isBlank()) {
      builder.baseUrl(properties.franchiseBaseUrl());
    }
    return new FranchiseLedgerHttpClient(builder.build(), properties.serviceToken());
  }
}
