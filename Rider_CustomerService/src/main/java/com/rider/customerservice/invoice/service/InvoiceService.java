package com.rider.customerservice.invoice.service;



import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.shared.money.MoneyDefaults;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.dto.RideDetailResponse;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.invoice.InvoiceConstants;
import com.rider.customerservice.invoice.dto.InvoiceResponse;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Ported from Rider_BookingsAPI's booking/service/InvoiceService.java, rebuilt against
 * Rider_RideService instead of the monolith's TripHistory/RideRequest/Driver reads (see
 * InvoiceResponse's javadoc for the two accepted narrower fields this implies).
 */
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private static final DateTimeFormatter INVOICE_MONTH_FORMAT =
            DateTimeFormatter.ofPattern(InvoiceConstants.INVOICE_MONTH_PATTERN);

    private final RideServiceClient rideServiceClient;
    private final CustomerRepository customerRepository;

    public InvoiceResponse getInvoice(String customerId, String rideId, String authorizationHeader) {
        if (rideId == null || rideId.isBlank()) {
            throw new CustomerServiceException("rideId is required");
        }

        RideDetailResponse ride = rideServiceClient.getRide(rideId, authorizationHeader);

        // Ported ownership check: a customer may only fetch the invoice for their own ride.
        if (ride.customerId() == null || !ride.customerId().equals(customerId)) {
            throw new AccessDeniedException("Access denied: this ride does not belong to you");
        }
        if (ride.status() == null || !InvoiceConstants.INVOICEABLE_STATUSES.contains(ride.status())) {
            throw new NotFoundException("Invoice not available — this ride has not been completed");
        }

        CustomerEntity customer = customerRepository.findById(customerId).orElse(null);

        String invoiceNumber = buildInvoiceNumber(ride);
        // The ride's own currency; a ride without any fare is shown at zero in the deployment currency.
        String currency = ride.finalFare() != null ? ride.finalFare().code()
                : ride.estimatedFare() != null ? ride.estimatedFare().code() : MoneyDefaults.currency();
        Money fareAmount = ride.estimatedFare() != null ? ride.estimatedFare() : Money.of(BigDecimal.ZERO, currency);
        Money totalAmount = ride.finalFare() != null ? ride.finalFare() : fareAmount;

        RideDetailResponse.RideDriverSummary driverSummary = ride.driverSummary();

        return new InvoiceResponse(
                invoiceNumber,
                ride.id(),
                ride.status(),
                ride.createdAt(),
                null,
                customer != null && customer.getName() != null && !customer.getName().isBlank()
                        ? customer.getName() : InvoiceConstants.DEFAULT_CUSTOMER_NAME,
                maskPhone(customer != null ? customer.getPhoneNumber() : null),
                driverSummary != null && driverSummary.name() != null && !driverSummary.name().isBlank()
                        ? driverSummary.name() : InvoiceConstants.DEFAULT_DRIVER_NAME,
                ride.vehicleType(),
                driverSummary != null ? driverSummary.vehicleNumber() : null,
                driverSummary != null ? driverSummary.vehicleModel() : null,
                ride.pickupAddress(),
                ride.dropAddress(),
                0.0,
                fareAmount,
                Money.of(BigDecimal.ZERO, currency),
                totalAmount,
                ride.paymentMethod() != null ? ride.paymentMethod() : InvoiceConstants.DEFAULT_PAYMENT_METHOD,
                ride.paymentStatus() != null ? ride.paymentStatus() : InvoiceConstants.DEFAULT_PAYMENT_STATUS
        );
    }

    /** Ported formula: "RC-" + yyyyMM(tripDate) + "-" + last 6 chars of rideId, uppercased. */
    private String buildInvoiceNumber(RideDetailResponse ride) {
        String monthPart;
        try {
            monthPart = ride.createdAt() != null
                    ? LocalDateTime.parse(ride.createdAt()).format(INVOICE_MONTH_FORMAT)
                    : InvoiceConstants.UNKNOWN_MONTH_PART;
        } catch (Exception e) {
            monthPart = InvoiceConstants.UNKNOWN_MONTH_PART;
        }
        String rideId = ride.id() != null ? ride.id() : "";
        int suffixLength = InvoiceConstants.RIDE_ID_SUFFIX_LENGTH;
        String last6 = rideId.length() > suffixLength ? rideId.substring(rideId.length() - suffixLength) : rideId;
        return InvoiceConstants.INVOICE_NUMBER_PREFIX + monthPart
                + InvoiceConstants.INVOICE_NUMBER_SEPARATOR + last6.toUpperCase();
    }

    /** Ported masking: all but the last 4 digits replaced with X. */
    private String maskPhone(String phone) {
        int visible = InvoiceConstants.PHONE_VISIBLE_DIGITS;
        if (phone == null || phone.length() < visible) {
            return phone;
        }
        String last4 = phone.substring(phone.length() - visible);
        return InvoiceConstants.PHONE_MASK_CHAR.repeat(phone.length() - visible) + last4;
    }
}
