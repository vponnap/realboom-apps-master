package com.rider.paymentservice.payment.gateway.dto;

/** Generic result of a {@link com.rider.paymentservice.payment.gateway.port.RefundGatewayClient} refund call. */
public record GatewayRefundResult(String refundId, String status) {
}
