package com.fooddelivery.customer.coupon.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.fooddelivery.customer.coupon.model.Coupon;
import com.fooddelivery.customer.coupon.repository.CouponUsageRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import org.junit.jupiter.api.Test;

class CouponUsageServiceTest {
  private final CouponUsageRepository repository = mock(CouponUsageRepository.class);
  private final CouponUsageService service = new CouponUsageService(repository);

  @Test
  void rejectsGlobalUsageLimit() {
    Coupon coupon = Coupon.builder().couponId("coupon-1").code("SAVE").usageLimit(2).build();
    when(repository.countByCouponId("coupon-1")).thenReturn(2L);

    assertThrows(BusinessException.class, () -> service.validate(coupon, "customer-1"));
  }

  @Test
  void rejectsPerCustomerUsageLimit() {
    Coupon coupon = Coupon.builder().couponId("coupon-1").code("SAVE").perCustomerLimit(1).build();
    when(repository.countByCouponIdAndCustomerId("coupon-1", "customer-1")).thenReturn(1L);

    assertThrows(BusinessException.class, () -> service.validate(coupon, "customer-1"));
  }

  @Test
  void recordsSuccessfulOrderOnlyOnce() {
    Coupon coupon = Coupon.builder().couponId("coupon-1").code("SAVE").build();
    Order order = Order.builder().orderId("order-1").customerId("customer-1").build();

    service.record(coupon, order);
    verify(repository).save(argThat(usage -> usage.getOrderId().equals("order-1")));

    when(repository.existsByOrderId("order-1")).thenReturn(true);
    service.record(coupon, order);
    verify(repository, times(1)).save(any());
  }
}
