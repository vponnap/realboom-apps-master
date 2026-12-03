package com.fooddelivery.customer.sales.domain;

/**
 * How a sale was paid, as the franchise ledger contract names it. Royal Food takes payments through
 * the gateway (Razorpay) or as cash on delivery; WALLET is part of the contract for when a platform
 * wallet is offered at checkout.
 */
public enum PaymentSource {
  WALLET,
  GATEWAY,
  CASH
}
