package com.fooddelivery.customer.admin.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.kafka.DomainEventPublisher;
import com.fooddelivery.customer.notification.service.PushNotificationGateway;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.payment.service.RazorpayClient;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import com.fooddelivery.customer.security.CurrentCustomer;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminServiceTest {
  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final CurrentCustomer current = mock(CurrentCustomer.class);
  private final OrderRepository orders = mock(OrderRepository.class);
  private final OrderStatusPublisher websocket = mock(OrderStatusPublisher.class);
  private final DomainEventPublisher events = mock(DomainEventPublisher.class);
  private final AdminAnalyticsService analytics = mock(AdminAnalyticsService.class);
  private final HttpServletRequest request = mock(HttpServletRequest.class);
  private final FoodSalesJournalService salesJournal = mock(FoodSalesJournalService.class);
  private AdminService service;

  @BeforeEach
  void setup() {
    when(current.id()).thenReturn("admin-1");
    when(request.getRemoteAddr()).thenReturn("127.0.0.1");
    when(mongo.save(any())).thenAnswer(i -> i.getArgument(0));
    service =
        new AdminService(
            mongo,
            new ObjectMapper(),
            current,
            orders,
            websocket,
            mock(RazorpayClient.class),
            events,
            mock(PasswordEncoder.class),
            analytics,
            request,
            mock(PushNotificationGateway.class),
            mock(AdminUserRepository.class),
            salesJournal);
  }

  @Test
  void appliesValidOrderTransitionAndPublishesRealtimeUpdate() {
    Order order =
        Order.builder()
            .orderId("o1")
            .customerId("c1")
            .orderStatus(Order.OrderStatus.PLACED)
            .paymentStatus(Order.PaymentStatus.SUCCESS)
            .build();
    when(orders.findById("o1")).thenReturn(Optional.of(order));
    when(orders.save(order)).thenReturn(order);
    service.updateOrderStatus("o1", "CONFIRMED");
    assertThat(order.getOrderStatus()).isEqualTo(Order.OrderStatus.CONFIRMED);
    verify(websocket).publish(order);
    verify(events).adminEvent(eq("ORDER_STATUS_CHANGED"), eq("c1"), eq("o1"), any(), eq("o1"));
  }

  @Test
  void rejectsInvalidOrderTransition() {
    Order order = Order.builder().orderId("o1").orderStatus(Order.OrderStatus.PLACED).build();
    when(orders.findById("o1")).thenReturn(Optional.of(order));
    assertThatThrownBy(() -> service.updateOrderStatus("o1", "DELIVERED"))
        .isInstanceOf(BusinessException.class);
    verify(orders, never()).save(any());
    verifyNoInteractions(salesJournal);
  }

  @Test
  void recordsTheSaleBeforeSavingAnOrderAsDelivered() {
    Order order =
        Order.builder()
            .orderId("o1")
            .customerId("c1")
            .orderStatus(Order.OrderStatus.OUT_FOR_DELIVERY)
            .build();
    when(orders.findById("o1")).thenReturn(Optional.of(order));
    when(orders.save(order)).thenReturn(order);
    service.updateOrderStatus("o1", "DELIVERED");
    var inOrder = inOrder(salesJournal, orders);
    inOrder.verify(salesJournal).recordDelivery("o1");
    inOrder.verify(orders).save(order);
  }

  @Test
  void otherTransitionsRecordNoSale() {
    Order order = Order.builder().orderId("o1").orderStatus(Order.OrderStatus.PLACED).build();
    when(orders.findById("o1")).thenReturn(Optional.of(order));
    when(orders.save(order)).thenReturn(order);
    service.updateOrderStatus("o1", "CONFIRMED");
    verifyNoInteractions(salesJournal);
  }
}
