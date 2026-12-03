package com.fooddelivery.customer.sales.adapter.out;

import com.fooddelivery.customer.sales.adapter.out.FoodSaleDocument.Fields;
import com.fooddelivery.customer.sales.domain.FoodSale;
import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import com.fooddelivery.customer.sales.domain.FoodSaleStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/** The sales outbox in MongoDB ({@code food_sales}); every change is one atomic statement. */
@Component
public class MongoFoodSaleStore implements FoodSaleStore {

  private final MongoTemplate mongo;

  public MongoFoodSaleStore(MongoTemplate mongo) {
    this.mongo = mongo;
  }

  @Override
  public boolean recordIfAbsent(String eventId, String orderId, Instant now) {
    Update insertOnly =
        new Update()
            .setOnInsert(Fields.ORDER_ID, orderId)
            .setOnInsert(Fields.STATUS, FoodSaleStatus.PENDING)
            .setOnInsert(Fields.ATTEMPTS, 0)
            .setOnInsert(Fields.NEXT_ATTEMPT_AT, now)
            .setOnInsert(Fields.CREATED_AT, now);
    return mongo.upsert(byId(eventId), insertOnly, FoodSaleDocument.class).getUpsertedId() != null;
  }

  @Override
  public Optional<FoodSale> claimNextDue(Instant now, Duration lease) {
    Query due =
        Query.query(
                Criteria.where(Fields.STATUS)
                    .is(FoodSaleStatus.PENDING)
                    .and(Fields.NEXT_ATTEMPT_AT)
                    .lte(now))
            .with(Sort.by(Sort.Direction.ASC, Fields.NEXT_ATTEMPT_AT))
            .limit(1);
    Update hide = new Update().set(Fields.NEXT_ATTEMPT_AT, now.plus(lease));
    // The document as it was before the lease, so the caller sees its real attempt count.
    FoodSaleDocument claimed =
        mongo.findAndModify(
            due, hide, FindAndModifyOptions.options().returnNew(false), FoodSaleDocument.class);
    return Optional.ofNullable(claimed).map(MongoFoodSaleStore::toDomain);
  }

  @Override
  public void markBooked(String eventId, Instant now, String outcome) {
    mongo.updateFirst(
        byId(eventId),
        new Update()
            .set(Fields.STATUS, FoodSaleStatus.BOOKED)
            .set(Fields.BOOKED_AT, now)
            .set(Fields.LAST_OUTCOME, outcome),
        FoodSaleDocument.class);
  }

  @Override
  public void defer(String eventId, int attempts, Instant nextAttemptAt, String outcome) {
    mongo.updateFirst(
        Query.query(
            Criteria.where(Fields.ID).is(eventId).and(Fields.STATUS).is(FoodSaleStatus.PENDING)),
        new Update()
            .set(Fields.ATTEMPTS, attempts)
            .set(Fields.NEXT_ATTEMPT_AT, nextAttemptAt)
            .set(Fields.LAST_OUTCOME, outcome),
        FoodSaleDocument.class);
  }

  @Override
  public void close(String eventId, FoodSaleStatus status, int attempts, String outcome) {
    mongo.updateFirst(
        Query.query(
            Criteria.where(Fields.ID).is(eventId).and(Fields.STATUS).is(FoodSaleStatus.PENDING)),
        new Update()
            .set(Fields.STATUS, status)
            .set(Fields.ATTEMPTS, attempts)
            .set(Fields.LAST_OUTCOME, outcome),
        FoodSaleDocument.class);
  }

  private static Query byId(String eventId) {
    return Query.query(Criteria.where(Fields.ID).is(eventId));
  }

  private static FoodSale toDomain(FoodSaleDocument d) {
    return new FoodSale(
        d.getEventId(),
        d.getOrderId(),
        d.getStatus(),
        d.getAttempts(),
        d.getNextAttemptAt(),
        d.getLastOutcome());
  }
}
