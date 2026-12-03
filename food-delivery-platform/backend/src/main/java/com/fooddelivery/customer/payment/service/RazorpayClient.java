package com.fooddelivery.customer.payment.service;

import com.fooddelivery.customer.exception.BusinessException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class RazorpayClient {
  static final String TEST_KEY_ID = "rzp_test_SYcoE53g3bDHZo";
  static final String TEST_KEY_SECRET = "sserjvmZTF3fOoSLiMOgdf2U";

  private final RestClient http;
  private final String keyId = TEST_KEY_ID;
  private final String keySecret = TEST_KEY_SECRET;

  public RazorpayClient(RestClient.Builder b) {
    http = b.baseUrl("https://api.razorpay.com/v1").build();
  }

  public ProviderOrder create(String receipt, BigDecimal amount) {
    if (keyId.isBlank() || keySecret.isBlank())
      throw new BusinessException(
          "PAYMENT_NOT_CONFIGURED",
          "Razorpay credentials are not configured",
          HttpStatus.SERVICE_UNAVAILABLE);
    long paise = amount.movePointRight(2).longValueExact();
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.post()
            .uri("/orders")
            .header(
                HttpHeaders.AUTHORIZATION,
                "Basic "
                    + Base64.getEncoder()
                        .encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8)))
            .body(Map.of("amount", paise, "currency", "INR", "receipt", receipt))
            .retrieve()
            .body(Map.class);
    if (body == null || body.get("id") == null)
      throw new BusinessException(
          "PAYMENT_PROVIDER_ERROR",
          "Payment provider returned an invalid response",
          HttpStatus.BAD_GATEWAY);
    return new ProviderOrder(body.get("id").toString(), paise, "INR", keyId);
  }

  public String refund(String paymentId, BigDecimal amount) {
    long paise = amount.movePointRight(2).longValueExact();
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.post()
            .uri("/payments/{id}/refund", paymentId)
            .header(HttpHeaders.AUTHORIZATION, authorization())
            .body(Map.of("amount", paise, "speed", "normal"))
            .retrieve()
            .body(Map.class);
    if (body == null || body.get("id") == null)
      throw new BusinessException(
          "REFUND_PROVIDER_ERROR",
          "Refund provider returned an invalid response",
          HttpStatus.BAD_GATEWAY);
    return body.get("id").toString();
  }

  private String authorization() {
    return "Basic "
        + Base64.getEncoder()
            .encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
  }

  public record ProviderOrder(String id, long amount, String currency, String keyId) {}
}
