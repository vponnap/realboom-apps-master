package com.rider.admin.surge.repository;

import com.rider.admin.surge.model.SurgeHistory;

import java.util.List;

/**
 * Persistence port for the surge history kept by the admin API. Database-agnostic; see
 * {@code document.DocumentSurgeRepository}. The manual zone surges themselves live in Rider_PricingService
 * ({@link ZoneSurgeStore}).
 */
public interface SurgeRepository {

    List<SurgeHistory> findHistoryByZone(String zoneId);

    SurgeHistory saveHistory(SurgeHistory surgeHistory);
}
