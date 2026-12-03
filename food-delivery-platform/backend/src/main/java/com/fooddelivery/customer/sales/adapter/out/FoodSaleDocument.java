package com.fooddelivery.customer.sales.adapter.out;

import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Persistence shape of one outbox row ({@code food_sales}). The id is the sale's event id, so a
 * sale is stored once; the (status, nextAttemptAt) index serves the poller's claim query.
 */
@Document("food_sales")
@CompoundIndex(name = "status_due", def = "{'status':1,'nextAttemptAt':1}")
public class FoodSaleDocument {

  @Id private String eventId;

  @Indexed(unique = true)
  private String orderId;

  private FoodSaleStatus status;
  private int attempts;
  private Instant nextAttemptAt;
  private String lastOutcome;
  private Instant createdAt;
  private Instant bookedAt;

  public String getEventId() {
    return eventId;
  }

  public String getOrderId() {
    return orderId;
  }

  public FoodSaleStatus getStatus() {
    return status;
  }

  public int getAttempts() {
    return attempts;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public String getLastOutcome() {
    return lastOutcome;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getBookedAt() {
    return bookedAt;
  }

  /** Field names used in queries and updates. */
  static final class Fields {
    static final String ID = "_id";
    static final String ORDER_ID = "orderId";
    static final String STATUS = "status";
    static final String ATTEMPTS = "attempts";
    static final String NEXT_ATTEMPT_AT = "nextAttemptAt";
    static final String LAST_OUTCOME = "lastOutcome";
    static final String CREATED_AT = "createdAt";
    static final String BOOKED_AT = "bookedAt";

    private Fields() {}
  }
}
