package com.fooddelivery.customer.payment.repository;

import com.fooddelivery.customer.payment.model.PaymentWebhookEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentWebhookEventRepository
    extends MongoRepository<PaymentWebhookEvent, String> {}
