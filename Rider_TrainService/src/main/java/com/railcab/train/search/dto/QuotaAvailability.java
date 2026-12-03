package com.railcab.train.search.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * Fare and seat availability for one train/date/class/quota. Field order and names are the contract
 * with the mobile apps. {@code dataFetched=false} with every other field null is the "not fetched
 * yet" placeholder (see {@code AvailabilityFetcher.nullQuota()}); the client may retry through the
 * availability endpoint.
 */
public record QuotaAvailability(
        Money fare,
        Money baseFare,
        Money tatkalFare,
        Money totalFare,
        Money superfastCharge,
        Money fuelAmount,
        Money reservationCharge,
        Money cateringCharge,
        Money otherCharge,
        Money totalConcession,
        Money serviceTax,
        Money wpServiceCharge,
        Money wpServiceTax,
        Boolean travelInsuranceEnabled,
        String travelInsuranceFareMsg,
        Money travelInsuranceCharge,
        Money travelInsuranceServiceTax,
        Integer insuredPsgnCount,
        List<AvailabilityEntry> availability,
        Boolean seniorCitizenApplicable,
        Boolean foodChoiceEnabled,
        List<String> foodDetails,
        FoodOption foodOption,
        Boolean childBerthMandatory,
        List<String> applicableBerthTypes,
        List<BerthTypeOption> applicableBerthTypesDropdown,
        boolean dataFetched,
        Long cachedAt,
        Integer maxARPDays) {
}
