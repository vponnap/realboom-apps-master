package com.fooddelivery.customer.sales.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import com.fooddelivery.customer.delivery.repository.DeliveryTrackingRepository;
import com.fooddelivery.customer.delivery.service.DeliveryTrackingService;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.service.OrderService;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.sales.adapter.in.FoodSalesJournalScheduler;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The DELIVERED transitions record the sale first, and the scheduler never fails its thread. */
class DeliveredHooksTest {

  private final DeliveryTrackingRepository tracking = mock(DeliveryTrackingRepository.class);
  private final OrderService orders = mock(OrderService.class);
  private final FoodSalesJournalService journal = mock(FoodSalesJournalService.class);
  private final DeliveryTrackingService service =
      new DeliveryTrackingService(tracking, orders, mock(OrderStatusPublisher.class), journal);

  private void trackedOrder() {
    DeliveryTracking value = DeliveryTracking.builder().orderId("o1").build();
    when(tracking.findByOrderId("o1")).thenReturn(Optional.of(value));
    when(tracking.save(any())).thenAnswer(i -> i.getArgument(0));
    Order order = Order.builder().orderId("o1").build();
    when(orders.findAny("o1")).thenReturn(order);
    when(orders.updateStatus(any(), any())).thenReturn(order);
  }

  @Test
  void trackingDeliveredRecordsTheSaleBeforeTheOrderIsSaved() {
    trackedOrder();
    service.updateLocation(
        "o1",
        new DeliveryTrackingService.LocationUpdate(
            17.4, 78.4, DeliveryTracking.DeliveryState.DELIVERED));
    var order = inOrder(journal, orders);
    order.verify(journal).recordDelivery("o1");
    order.verify(orders).updateStatus("o1", Order.OrderStatus.DELIVERED);
  }

  @Test
  void otherTrackingStatesRecordNothing() {
    trackedOrder();
    service.updateLocation(
        "o1",
        new DeliveryTrackingService.LocationUpdate(
            17.4, 78.4, DeliveryTracking.DeliveryState.PICKED_UP));
    verify(journal, never()).recordDelivery(any());
  }

  @Test
  void schedulerRunsTheJournalAndSurvivesFailures() {
    FoodSalesJournalScheduler scheduler = new FoodSalesJournalScheduler(journal);
    when(journal.postDue()).thenReturn(2).thenThrow(new IllegalStateException("boom"));
    scheduler.run();
    scheduler.run();
    verify(journal, org.mockito.Mockito.times(2)).postDue();
  }
}
