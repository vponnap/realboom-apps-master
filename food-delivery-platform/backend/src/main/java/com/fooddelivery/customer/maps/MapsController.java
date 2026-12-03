package com.fooddelivery.customer.maps;

import static com.fooddelivery.customer.maps.MapsDtos.*;

import com.fooddelivery.customer.common.ApiResponse;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/maps")
public class MapsController {
  private final MapsService service;

  public MapsController(MapsService service) {
    this.service = service;
  }

  @GetMapping("/search")
  ApiResponse<List<PlaceSuggestion>> search(
      @RequestParam String q,
      @RequestParam(required = false) Double lat,
      @RequestParam(required = false) Double lng) {
    return ApiResponse.success("Locations loaded", service.search(q, lat, lng));
  }

  @GetMapping("/reverse")
  ApiResponse<PlaceSuggestion> reverse(@RequestParam double lat, @RequestParam double lng) {
    return ApiResponse.success("Location loaded", service.reverse(lat, lng));
  }

  @GetMapping("/route")
  ApiResponse<RouteView> route(
      @RequestParam double fromLat,
      @RequestParam double fromLng,
      @RequestParam double toLat,
      @RequestParam double toLng) {
    return ApiResponse.success("Route loaded", service.route(fromLat, fromLng, toLat, toLng));
  }
}
