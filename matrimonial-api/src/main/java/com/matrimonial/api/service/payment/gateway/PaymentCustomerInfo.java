package com.matrimonial.api.service.payment.gateway;

/** Who is paying: the matrimony user id (sent as the payment's customer) and the contact details the gateway checkout needs. */
public record PaymentCustomerInfo(String userId, String fullName, String email, String phoneNumber) {
}
