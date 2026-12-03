package com.fooddelivery.customer.profile.controller;

import com.fooddelivery.customer.admin.model.SupportTicket;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.security.CurrentCustomer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CustomerExperienceController {
  private final MongoTemplate mongo;
  private final CurrentCustomer current;

  public CustomerExperienceController(MongoTemplate mongo, CurrentCustomer current) {
    this.mongo = mongo;
    this.current = current;
  }

  @GetMapping("/support/tickets")
  public ApiResponse<List<SupportTicket>> tickets() {
    return ApiResponse.success(
        "Support tickets loaded",
        mongo.find(
            Query.query(Criteria.where("customerId").is(current.id()))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .limit(50),
            SupportTicket.class));
  }

  @PostMapping("/support/tickets")
  public ApiResponse<SupportTicket> createTicket(@Valid @RequestBody TicketRequest request) {
    SupportTicket ticket =
        SupportTicket.builder()
            .customerId(current.id())
            .subject(request.subject().trim())
            .description(request.description().trim())
            .replies(new ArrayList<>())
            .build();
    return ApiResponse.success("Support request submitted", mongo.insert(ticket));
  }

  @GetMapping("/profile/preferences")
  public ApiResponse<Map<String, Object>> preferences() {
    Document saved = mongo.findById(current.id(), Document.class, "customer_preferences");
    return ApiResponse.success(
        "Preferences loaded",
        saved == null
            ? Map.of("orderUpdates", true, "offers", false)
            : Map.of(
                "orderUpdates", saved.getBoolean("orderUpdates", true),
                "offers", saved.getBoolean("offers", false)));
  }

  @PutMapping("/profile/preferences")
  public ApiResponse<Preferences> savePreferences(@RequestBody Preferences request) {
    mongo.save(
        new Document("_id", current.id())
            .append("orderUpdates", request.orderUpdates())
            .append("offers", request.offers()),
        "customer_preferences");
    return ApiResponse.success("Preferences saved", request);
  }

  public record TicketRequest(
      @NotBlank @Size(max = 160) String subject, @NotBlank @Size(max = 4000) String description) {}

  public record Preferences(boolean orderUpdates, boolean offers) {}
}
