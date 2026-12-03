package com.rider.rideservice.events;


import com.rider.rideservice.shared.Money;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.service.RideService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentResultConsumer {
    private final ObjectMapper mapper;
    private final RideService rides;
    @KafkaListener(topics = "ride-payment-results", groupId = "${rider.kafka.payment-group:ride-payment-results}")
    public void consume(String payload) throws Exception {
        var json = mapper.readTree(payload);
        String rideId = json.path("rideId").asText();
        if (rideId.isBlank() || json.path("paymentId").asText().isBlank())
            throw new IllegalArgumentException("rideId and paymentId required");
        rides.applyPaymentResult(rideId, new PaymentResultRequest(
                json.path("status").asText(), json.path("paymentId").asText(),
                // {code, value}, or the legacy bare number (read in the configured currency).
                json.hasNonNull("finalAmount") ? mapper.treeToValue(json.get("finalAmount"), Money.class) : null));
    }
}
