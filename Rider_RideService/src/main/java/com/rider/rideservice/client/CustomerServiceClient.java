package com.rider.rideservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.CustomerContact;
import com.rider.rideservice.client.dto.EmergencyContact;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * Outbound client for Rider_CustomerService.
 *
 * CONTRACT: {@code GET /internal/customers/{customerId}/emergency-contact} (base URL ends in /api/v1),
 * authenticated with the shared {@code X-Rider-Service-Token} header carried by the WebClient bean, so no
 * customer token is needed. 200 returns {@code {name, phone}}; 404 means no contact (customer unknown or
 * no phone stored). Every call runs through a {@link ResilientCaller} (timeout, bulkhead, circuit breaker,
 * retry of this read-only lookup). The {@link EmergencyContactClient} contract is "never throws": an
 * outage is logged with its reason and reported as no contact, because an SOS must go ahead regardless.
 * The phone number is never logged.
 */
@Component
@Slf4j
public class CustomerServiceClient implements EmergencyContactClient, CustomerPhoneClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    @Autowired
    public CustomerServiceClient(@Qualifier("customerServiceWebClient") WebClient webClient,
                                 @Qualifier("customerResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    @Override
    public Optional<EmergencyContact> findEmergencyContact(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return Optional.empty();
        }
        try {
            EmergencyContact contact = caller.callBlocking(() -> webClient.get()
                            .uri(CustomerClientConstants.EMERGENCY_CONTACT_PATH, customerId)
                            .retrieve()
                            .bodyToMono(EmergencyContact.class),
                    Idempotency.SAFE);
            if (contact == null || contact.phone() == null || contact.phone().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(contact);
        } catch (WebClientResponseException e) {
            // 4xx passes through the caller untouched: 404 means "no contact" (normal), others a refusal.
            if (e.getStatusCode().value() == 404) {
                log.info("No emergency contact stored for the customer (status 404)");
            } else {
                log.warn("Customer service refused the emergency-contact lookup (status {})", e.getStatusCode().value());
            }
            return Optional.empty();
        } catch (DownstreamUnavailableException e) {
            log.warn("Emergency-contact lookup degraded to no contact ({})", e.reason());
            return Optional.empty();
        }
    }

    /**
     * The customer's own phone, from {@code GET /internal/admin/customers/{customerId}} (service token; the customer
     * service limits it to the organization forwarded in X-Tenant-Id). Never throws: an unknown customer, a refusal or
     * an outage is logged (without the number) and reported as no phone, because the early-drop SMS and call are
     * best-effort and must never block the ride.
     */
    @Override
    public Optional<String> findCustomerPhone(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return Optional.empty();
        }
        try {
            CustomerContact customer = caller.callBlocking(() -> webClient.get()
                            .uri(CustomerClientConstants.CUSTOMER_PATH, customerId)
                            .retrieve()
                            .bodyToMono(CustomerContact.class),
                    Idempotency.SAFE);
            if (customer == null || customer.phoneNumber() == null || customer.phoneNumber().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(customer.phoneNumber().trim());
        } catch (WebClientResponseException e) {
            log.warn("Customer service refused the customer phone lookup (status {})", e.getStatusCode().value());
            return Optional.empty();
        } catch (DownstreamUnavailableException e) {
            log.warn("Customer phone lookup degraded to no phone ({})", e.reason());
            return Optional.empty();
        }
    }
}
