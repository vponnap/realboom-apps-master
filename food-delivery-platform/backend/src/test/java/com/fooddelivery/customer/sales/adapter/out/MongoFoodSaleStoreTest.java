package com.fooddelivery.customer.sales.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fooddelivery.customer.sales.domain.FoodSale;
import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import com.mongodb.client.result.UpdateResult;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.bson.BsonString;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.util.ReflectionTestUtils;

class MongoFoodSaleStoreTest {

  private static final Instant NOW = Instant.parse("2026-11-09T20:00:00Z");

  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final MongoFoodSaleStore store = new MongoFoodSaleStore(mongo);

  @Test
  void recordsOnlyOnInsert() {
    when(mongo.upsert(any(Query.class), any(Update.class), eq(FoodSaleDocument.class)))
        .thenReturn(UpdateResult.acknowledged(0, 0L, new BsonString("e1")))
        .thenReturn(UpdateResult.acknowledged(1, 0L, null));

    assertThat(store.recordIfAbsent("e1", "o1", NOW)).isTrue();
    assertThat(store.recordIfAbsent("e1", "o1", NOW)).isFalse();

    ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
    ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
    verify(mongo, org.mockito.Mockito.times(2))
        .upsert(query.capture(), update.capture(), eq(FoodSaleDocument.class));
    assertThat(query.getValue().getQueryObject()).containsEntry("_id", "e1");
    Document setOnInsert = (Document) update.getValue().getUpdateObject().get("$setOnInsert");
    assertThat(setOnInsert)
        .containsEntry("orderId", "o1")
        .containsEntry("status", FoodSaleStatus.PENDING)
        .containsEntry("attempts", 0)
        .containsEntry("nextAttemptAt", NOW);
    assertThat(update.getValue().getUpdateObject()).doesNotContainKey("$set");
  }

  @Test
  void claimsTheOldestDuePendingSaleAndLeasesIt() {
    FoodSaleDocument doc = new FoodSaleDocument();
    ReflectionTestUtils.setField(doc, "eventId", "e1");
    ReflectionTestUtils.setField(doc, "orderId", "o1");
    ReflectionTestUtils.setField(doc, "status", FoodSaleStatus.PENDING);
    ReflectionTestUtils.setField(doc, "attempts", 3);
    ReflectionTestUtils.setField(doc, "nextAttemptAt", NOW);
    ReflectionTestUtils.setField(doc, "lastOutcome", "WAITING_PAYMENT");
    when(mongo.findAndModify(
            any(Query.class),
            any(Update.class),
            any(FindAndModifyOptions.class),
            eq(FoodSaleDocument.class)))
        .thenReturn(doc);

    Optional<FoodSale> claimed = store.claimNextDue(NOW, Duration.ofMinutes(2));

    assertThat(claimed)
        .contains(new FoodSale("e1", "o1", FoodSaleStatus.PENDING, 3, NOW, "WAITING_PAYMENT"));
    ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
    ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
    verify(mongo)
        .findAndModify(
            query.capture(),
            update.capture(),
            any(FindAndModifyOptions.class),
            eq(FoodSaleDocument.class));
    assertThat(query.getValue().getQueryObject()).containsEntry("status", FoodSaleStatus.PENDING);
    assertThat(query.getValue().getQueryObject().get("nextAttemptAt"))
        .isEqualTo(new Document("$lte", NOW));
    assertThat(query.getValue().getSortObject()).containsEntry("nextAttemptAt", 1);
    assertThat((Document) update.getValue().getUpdateObject().get("$set"))
        .containsEntry("nextAttemptAt", NOW.plus(Duration.ofMinutes(2)));
  }

  @Test
  void nothingDueIsEmpty() {
    assertThat(store.claimNextDue(NOW, Duration.ofMinutes(2))).isEmpty();
  }

  @Test
  void marksBooked() {
    store.markBooked("e1", NOW, "SALE_BOOKED");
    ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
    verify(mongo).updateFirst(any(Query.class), update.capture(), eq(FoodSaleDocument.class));
    assertThat((Document) update.getValue().getUpdateObject().get("$set"))
        .containsEntry("status", FoodSaleStatus.BOOKED)
        .containsEntry("bookedAt", NOW)
        .containsEntry("lastOutcome", "SALE_BOOKED");
  }

  @Test
  void defersAndClosesOnlyPendingSales() {
    store.defer("e1", 2, NOW, "WAITING_PAYMENT");
    store.close("e1", FoodSaleStatus.PARKED, 50, "HTTP_404");
    ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
    ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
    verify(mongo, org.mockito.Mockito.times(2))
        .updateFirst(query.capture(), update.capture(), eq(FoodSaleDocument.class));
    for (Query q : query.getAllValues()) {
      assertThat(q.getQueryObject())
          .containsEntry("_id", "e1")
          .containsEntry("status", FoodSaleStatus.PENDING);
    }
    assertThat((Document) update.getAllValues().get(0).getUpdateObject().get("$set"))
        .containsEntry("attempts", 2)
        .containsEntry("nextAttemptAt", NOW)
        .containsEntry("lastOutcome", "WAITING_PAYMENT");
    assertThat((Document) update.getAllValues().get(1).getUpdateObject().get("$set"))
        .containsEntry("status", FoodSaleStatus.PARKED)
        .containsEntry("attempts", 50);
  }
}
