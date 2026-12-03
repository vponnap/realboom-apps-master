package com.fooddelivery.customer.maps;

import static com.fooddelivery.customer.maps.MapsDtos.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fooddelivery.customer.exception.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class MapsService {
  private final MapsProperties properties;
  private final RestClient http;

  public MapsService(MapsProperties properties, RestClient.Builder builder) {
    this.properties = properties;
    http = builder.defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent()).build();
  }

  public List<PlaceSuggestion> search(String query, Double latitude, Double longitude) {
    if (query == null || query.trim().length() < 2) return List.of();
    UriComponentsBuilder url =
        UriComponentsBuilder.fromHttpUrl(properties.photonBaseUrl())
            .path("/api")
            .queryParam("q", query.trim())
            .queryParam("limit", 8);
    if (latitude != null && longitude != null) {
      validate(latitude, longitude);
      url.queryParam("lat", latitude).queryParam("lon", longitude);
    }
    return suggestions(get(url.toUriString()));
  }

  public PlaceSuggestion reverse(double latitude, double longitude) {
    validate(latitude, longitude);
    String url =
        UriComponentsBuilder.fromHttpUrl(properties.photonBaseUrl())
            .path("/reverse")
            .queryParam("lat", latitude)
            .queryParam("lon", longitude)
            .toUriString();
    List<PlaceSuggestion> results = suggestions(get(url));
    return results.isEmpty()
        ? new PlaceSuggestion(
            "Current location", "Current location", null, null, null, latitude, longitude)
        : results.get(0);
  }

  public RouteView route(double fromLat, double fromLng, double toLat, double toLng) {
    validate(fromLat, fromLng);
    validate(toLat, toLng);
    String url =
        UriComponentsBuilder.fromHttpUrl(properties.osrmBaseUrl())
            .path("/route/v1/driving/")
            .path(fromLng + "," + fromLat + ";" + toLng + "," + toLat)
            .queryParam("overview", "full")
            .queryParam("geometries", "geojson")
            .toUriString();
    JsonNode route = get(url).path("routes").path(0);
    if (route.isMissingNode())
      throw new BusinessException("ROUTE_NOT_FOUND", "No route was found", HttpStatus.NOT_FOUND);
    List<RoutePoint> geometry = new ArrayList<>();
    route
        .path("geometry")
        .path("coordinates")
        .forEach(
            coordinate ->
                geometry.add(
                    new RoutePoint(coordinate.path(1).asDouble(), coordinate.path(0).asDouble())));
    return new RouteView(
        round(route.path("distance").asDouble() / 1000),
        round(route.path("duration").asDouble() / 60),
        geometry);
  }

  private JsonNode get(String url) {
    try {
      JsonNode response = http.get().uri(url).retrieve().body(JsonNode.class);
      if (response == null) throw new RestClientException("Empty maps response");
      return response;
    } catch (RestClientException exception) {
      throw new BusinessException(
          "MAPS_UNAVAILABLE",
          "Location service is temporarily unavailable",
          HttpStatus.BAD_GATEWAY);
    }
  }

  private List<PlaceSuggestion> suggestions(JsonNode root) {
    List<PlaceSuggestion> results = new ArrayList<>();
    for (JsonNode feature : root.path("features")) {
      JsonNode data = feature.path("properties");
      JsonNode coordinates = feature.path("geometry").path("coordinates");
      if (coordinates.size() < 2) continue;
      String name = text(data, "name");
      String city = first(data, "city", "town", "village", "county");
      String state = text(data, "state");
      String country = text(data, "country");
      results.add(
          new PlaceSuggestion(
              name == null ? "Location" : name,
              label(name, city, state, country),
              city,
              state,
              country,
              coordinates.path(1).asDouble(),
              coordinates.path(0).asDouble()));
    }
    return results;
  }

  private void validate(double latitude, double longitude) {
    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180)
      throw new BusinessException(
          "INVALID_COORDINATES", "Coordinates are invalid", HttpStatus.BAD_REQUEST);
  }

  private String first(JsonNode node, String... fields) {
    for (String field : fields) {
      String value = text(node, field);
      if (value != null) return value;
    }
    return null;
  }

  private String text(JsonNode node, String field) {
    String value = node.path(field).asText("").trim();
    return value.isEmpty() ? null : value;
  }

  private String label(String... values) {
    StringJoiner result = new StringJoiner(", ");
    for (String value : values) if (value != null && !value.isBlank()) result.add(value);
    return result.toString();
  }

  private double round(double value) {
    return Math.round(value * 100.0) / 100.0;
  }
}
