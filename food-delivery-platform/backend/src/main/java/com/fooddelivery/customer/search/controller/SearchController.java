package com.fooddelivery.customer.search.controller;

import com.fooddelivery.customer.catalog.dto.CatalogDtos.SearchView;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.search.service.SearchService;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
@Validated
public class SearchController {
  private final SearchService search;

  public SearchController(SearchService search) {
    this.search = search;
  }

  @GetMapping
  public ApiResponse<SearchView> search(
      @RequestParam @Size(min = 2, max = 80) String q,
      @RequestParam(defaultValue = "all") String city) {
    return ApiResponse.success("Search complete", search.search(q, city));
  }

  @GetMapping("/suggestions")
  public ApiResponse<List<String>> suggestions(
      @RequestParam @Size(min = 2, max = 80) String q,
      @RequestParam(defaultValue = "all") String city) {
    return ApiResponse.success("Suggestions loaded", search.suggestions(q, city));
  }

  @GetMapping("/popular")
  public ApiResponse<List<String>> popular(@RequestParam(defaultValue = "all") String city) {
    return ApiResponse.success("Popular searches loaded", search.popular(city));
  }
}
