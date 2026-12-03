package com.rider.pricingservice.service;

import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.security.FareQuoteService;
import com.rider.pricingservice.shared.money.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Fare estimate and quote verification as one use case, shared by the customer-facing
 * {@code PricingController} (end-user JWT) and the service-to-service {@code InternalPricingController}
 * (service token), so the two entry points can never price differently.
 */
@Service
@RequiredArgsConstructor
public class PricingEstimateService {

    private final FareCalculationService fareCalculationService;
    private final FareQuoteService fareQuoteService;
    private final PromoCodeService promoCodeService;
    /** Currency of a verified quote: the token carries the amounts, the deployment's currency names them. */
    private final MoneyProperties moneyProperties;

    /** Computes the fare and, when a promo code and user id are present, applies a valid promo on top of the total. */
    public FareEstimateResponse estimateWithPromo(FareEstimateRequest request) {
        FareEstimateResponse response = fareCalculationService.estimate(request);
        if (request.getPromoCode() != null && !request.getPromoCode().isBlank()
                && request.getUserId() != null && !request.getUserId().isBlank()) {
            PromoValidateResponse promoResult = promoCodeService.validate(
                    request.getPromoCode(), request.getUserId(), request.getVehicleType(), response.getTotal());
            if (promoResult.valid()) {
                response.setPromoCode(promoResult.promoCode());
                response.setDiscountAmount(promoResult.discountAmount());
                response.setTotal(promoResult.finalAmount());
            }
        }
        return response;
    }

    /** Checks a previously issued quote token against the trip it is being used for. */
    public QuoteVerifyResponse verifyQuote(QuoteVerifyRequest request) {
        Optional<FareQuoteService.FareQuote> quote = fareQuoteService.verify(
                request.quoteToken(), request.vehicleType(), request.pickupLat(), request.pickupLng(), request.cityCode());
        String currency = moneyProperties.getCurrency();
        return quote
                .map(q -> new QuoteVerifyResponse(true, q.distanceKm(), Money.ofNullable(q.fareAmount(), currency),
                        q.surgeMultiplier(), "Quote is valid — fare locked at the quoted price.", q.cityCode(),
                        Money.ofNullable(q.zonePickupFee(), currency), Money.ofNullable(q.zoneDropFee(), currency),
                        Money.ofNullable(q.outsideAreaFee(), currency)))
                .orElseGet(() -> new QuoteVerifyResponse(false, null, null, null,
                        "Quote is missing, expired, already used, or no longer matches the requested trip. "
                                + "Recompute the fare via /pricing/estimate."));
    }
}
