package com.fooddelivery.customer.restaurant.model;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("restaurants")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "city_rating", def = "{'city':1,'rating':-1}")
public class Restaurant {
  @Id private String restaurantId;
  private String name;
  private String description;
  private String logo;
  private String coverImage;
  private String address;

  @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
  private GeoJsonPoint location;

  @Indexed private String city;

  /**
   * The city code the franchise ledger scopes plans by (optional; derived from {@link #city} when
   * blank).
   */
  private String cityCode;

  private List<String> cuisineTypes;
  private double rating;
  private long totalRatings;
  private int deliveryTime;
  private BigDecimal minimumOrderAmount;
  private BigDecimal deliveryFee;
  private BigDecimal packingCharge;
  private LocalTime openTime;
  private LocalTime closeTime;
  @Builder.Default private boolean currentlyOpen = true;
  private boolean pureVeg;
  @Builder.Default private boolean active = true;
  @Builder.Default private String status = "ACTIVE";
  private String ownerName;
  private String ownerMobile;
  private String ownerEmail;

  /**
   * The owner's RealBoom platform (UAM) user id, so the franchise ledger can book the restaurant's
   * PROVIDER share to them (optional; a cash-on-delivery sale waits until it is set).
   */
  private String ownerUserId;

  private boolean featured;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
