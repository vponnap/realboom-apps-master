package com.rider.customerservice.offer.service;



import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.shared.money.MoneyDefaults;
import com.rider.customerservice.offer.OfferConstants;
import com.rider.customerservice.offer.dto.OfferResponse;
import com.rider.customerservice.offer.entity.PromoCodeEntity;
import com.rider.customerservice.offer.repository.PromoCodeRepository;
import com.rider.customerservice.offer.repository.PromoCodeUsageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** Ported filter chain, field-for-field, from Rider_BookingsAPI's OfferController#listOffers. */
@Service
@RequiredArgsConstructor
public class OfferService {

    private final PromoCodeRepository promoCodeRepository;
    private final PromoCodeUsageRepository promoCodeUsageRepository;

    public List<OfferResponse> listOffers(String userId) {
        LocalDateTime now = LocalDateTime.now();
        List<PromoCodeEntity> live = promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc().stream()
                .filter(promo -> promo.getValidFrom() == null || !now.isBefore(promo.getValidFrom()))
                .filter(promo -> promo.getValidUntil() == null || !now.isAfter(promo.getValidUntil()))
                .filter(promo -> promo.getUsageLimit() == null
                        || promo.getUsageLimit() == 0
                        || promo.getUsedCount() < promo.getUsageLimit())
                .toList();
        // One grouped count for all remaining promos instead of one count query per promo.
        Map<String, Long> used = live.isEmpty() ? Map.of() : promoCodeUsageRepository.countByUserIdPerPromoCode(userId,
                live.stream().map(PromoCodeEntity::getCode).filter(Objects::nonNull).collect(Collectors.toSet()));
        return live.stream()
                .filter(promo -> (promo.getCode() == null ? 0L : used.getOrDefault(promo.getCode(), 0L))
                        < (promo.getPerUserLimit() == null ? OfferConstants.DEFAULT_PER_USER_LIMIT : promo.getPerUserLimit()))
                .map(this::toOffer)
                .toList();
    }

    private OfferResponse toOffer(PromoCodeEntity promo) {
        return new OfferResponse(
                promo.getCode(),
                Optional.ofNullable(promo.getDescription()).orElse(""),
                promo.getDiscountType(),
                promo.getDiscountValue(),
                Money.of(Optional.ofNullable(promo.getMaxDiscountAmount()).orElse(BigDecimal.ZERO),
                        currency(promo.getMaxDiscountAmountCurrency())),
                Money.of(Optional.ofNullable(promo.getMinOrderAmount()).orElse(BigDecimal.ZERO),
                        currency(promo.getMinOrderAmountCurrency())),
                promo.getValidUntil() == null ? "" : promo.getValidUntil().toString(),
                promo.getApplicableVehicleTypes() == null ? List.of() : promo.getApplicableVehicleTypes()
        );
    }

    /** The currency stored with an amount, or the deployment currency when the amount (and so its currency) is not set. */
    private static String currency(String stored) {
        return stored != null ? stored : MoneyDefaults.currency();
    }
}
