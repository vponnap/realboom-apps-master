package com.rider.pricingservice.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ported from the monolith's booking.persistence.jpa.FareConfigEntity. Owns the
 * data-driven fare formula per vehicle type — nothing here is hard-coded per city;
 * different cities/markets are just different rows with active=true windows.
 */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@Table(name = "fare_configs")
@Data
public class FareConfigEntity {

    @Id
    private String id;

    @Column(nullable = false)
    private boolean active;

    private Instant effectiveFrom;

    /** Admin user that created this config via the internal admin API; null otherwise (V2 migration). */
    @Column(name = "created_by")
    private String createdBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "fare_config_vehicle_rates", joinColumns = @JoinColumn(name = "fare_config_id"))
    @MapKeyColumn(name = "vehicle_type")
    private Map<String, VehicleRateEmbeddable> vehicleRates = new LinkedHashMap<>();

    /** Organization that owns this row; null = shared by every organization (V5 migration). */
    @Column(name = "tenant_id")
    private String tenantId;

    /** City this card is for (upper case); null = the organization's default card (V6 migration). */
    @Column(name = "city_code", length = PricingConstants.CITY_CODE_MAX_LENGTH)
    private String cityCode;

    @Embedded
    private SurgeSettingsEmbeddable surgeSettings = new SurgeSettingsEmbeddable();

    /**
     * Records the amounts of every rate in the rate's currency: the one it is already stored in, else
     * {@code defaultCurrency}.
     */
    public void recordAmountsIn(String defaultCurrency) {
        if (vehicleRates != null) {
            vehicleRates.values().forEach(rate ->
                    rate.recordAmountsIn(AmountCurrency.firstSet(rate.getBaseFareCurrency(), defaultCurrency)));
        }
    }
}
