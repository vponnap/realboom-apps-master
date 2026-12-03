package com.fooddelivery.customer.maps;

import java.util.List;

public final class MapsDtos {
  private MapsDtos() {}

  public record PlaceSuggestion(
      String name,
      String label,
      String city,
      String state,
      String country,
      double latitude,
      double longitude) {}

  public record RoutePoint(double latitude, double longitude) {}

  public record RouteView(double distanceKm, double durationMinutes, List<RoutePoint> geometry) {}
}
