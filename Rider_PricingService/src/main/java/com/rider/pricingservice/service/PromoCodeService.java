package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.discount.DiscountStrategy;
import com.rider.pricingservice.domain.AmountCurrency;
import com.rider.pricingservice.domain.DiscountType;
import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.PromoCodeRepository;
import com.rider.pricingservice.repository.PromoCodeUsageRepository;
import com.rider.pricingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Promo code validation and redemption. Ported from the monolith's
 * booking.service.PromoCodeService, with one deliberate scope reduction: the monolith
 * uses a Redis distributed lock plus a short-TTL cache to survive flash-sale-scale
 * concurrency; this service has no Redis dependency (out of scope per the extraction
 * brief), so the check-then-act sequence here relies on the DB's atomic
 * incrementUsedCount() for the usage-limit counter, without the extra in-flight lock.
 * Under very high concurrent redemption of the same code by the same user this could
 * theoretically let one extra redemption slip past the per-user limit — acceptable for
 * now, revisit with a shared cache/lock if this becomes a real hot path.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PromoCodeService {

    private final PromoCodeRepository promoCodeRepository;
    private final PromoCodeUsageRepository promoCodeUsageRepository;
    private final List<DiscountStrategy> discountStrategies;
    /** Currency a redemption is recorded in when its promo names none. */
    private final MoneyProperties moneyProperties;

    /**
     * Validates {@code code} for the user and vehicle type against {@code fare}; the discount and the amount to pay are
     * returned in the fare's currency.
     *
     * @throws IllegalArgumentException (400) when the fare is negative
     */
    public PromoValidateResponse validate(String code, String userId, String vehicleType, Money fare) {
        String upperCode = code.trim().toUpperCase();
        BigDecimal fareAmount = fare.value();
        String currency = fare.code();
        if (fareAmount.signum() < 0) {
            throw new IllegalArgumentException("fareAmount must not be negative");
        }

        PromoCodeEntity promo = promoCodeRepository.findActiveByCodeFor(upperCode, TenantAccess.stamp()).orElse(null);
        if (promo == null) {
            return invalid(currency, "Promo code not found or inactive.", upperCode);
        }

        LocalDateTime now = LocalDateTime.now();
        if (promo.getValidFrom() != null && now.isBefore(promo.getValidFrom())) {
            return invalid(currency, "Promo code is not yet active.", upperCode);
        }
        if (promo.getValidUntil() != null && now.isAfter(promo.getValidUntil())) {
            return invalid(currency, "Promo code has expired.", upperCode);
        }
        if (promo.getUsageLimit() != null && promo.getUsageLimit() > 0
                && promo.getUsedCount() >= promo.getUsageLimit()) {
            return invalid(currency, "Promo code usage limit reached.", upperCode);
        }
        if (promo.getMinOrderAmount() != null && fareAmount.compareTo(promo.getMinOrderAmount()) < 0) {
            return invalid(currency, String.format("Minimum fare of ₹%.0f required to use this code.", promo.getMinOrderAmount()), upperCode);
        }

        List<String> applicableTypes = promo.getApplicableVehicleTypes();
        if (applicableTypes != null && !applicableTypes.isEmpty()
                && !applicableTypes.contains(vehicleType)) {
            return invalid(currency, "This promo code is not valid for " + vehicleType + ".", upperCode);
        }

        long userUsage = promoCodeUsageRepository.countByUserIdAndPromoCode(userId, upperCode, TenantAccess.scope());
        int perUserLimit = promo.getPerUserLimit() != null ? promo.getPerUserLimit() : 1;
        if (userUsage >= perUserLimit) {
            return invalid(currency, "You have already used this promo code.", upperCode);
        }

        BigDecimal discount = calculateDiscount(promo, fareAmount);
        BigDecimal finalAmount = fareAmount.subtract(discount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        String msg = DiscountType.PERCENTAGE.name().equals(promo.getDiscountType())
                ? String.format("%.0f%% off applied! You save ₹%.0f.", promo.getDiscountValue(), discount)
                : String.format("₹%.0f off applied!", discount);

        log.info("Promo {} validated for user {}: discount={}", upperCode, userId, discount);
        return new PromoValidateResponse(true, Money.of(discount, currency), Money.of(finalAmount, currency), msg,
                upperCode, promo.getDiscountType(), promo.getDiscountValue());
    }

    @Transactional
    public void recordUsage(String code, String userId, String rideId, BigDecimal discountAmount) {
        String upperCode = code.trim().toUpperCase();
        // The promo row that applies to this organization (its own, else the shared one): the redemption is counted
        // against it and recorded in its currency.
        Optional<PromoCodeEntity> promo = promoCodeRepository.findActiveByCodeFor(upperCode, TenantAccess.stamp());
        String currency = promo.map(p -> p.currencyOr(moneyProperties.getCurrency())).orElse(moneyProperties.getCurrency());

        promoCodeUsageRepository.save(PromoCodeUsageEntity.builder()
                .id(UUID.randomUUID().toString())
                .userId(userId)
                .promoCode(upperCode)
                .rideId(rideId)
                .discountAmount(discountAmount)
                .discountAmountCurrency(AmountCurrency.of(discountAmount, currency))
                .usedAt(LocalDateTime.now())
                .tenantId(TenantAccess.stamp())
                .build());

        promo.ifPresent(p -> promoCodeRepository.incrementUsedCount(p.getId()));
    }

    private BigDecimal calculateDiscount(PromoCodeEntity promo, BigDecimal fareAmount) {
        return discountStrategies.stream()
                .filter(s -> s.supports(promo.getDiscountType()))
                .findFirst()
                .orElseThrow(() -> new PricingException("Unknown discount type: " + promo.getDiscountType()))
                .calculate(promo, fareAmount);
    }

    private PromoValidateResponse invalid(String currency, String message, String code) {
        Money zero = Money.of(BigDecimal.ZERO, currency);
        return new PromoValidateResponse(false, zero, zero, message, code, null, null);
    }
}
