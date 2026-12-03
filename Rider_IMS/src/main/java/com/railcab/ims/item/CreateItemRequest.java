package com.railcab.ims.item;

import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateItemRequest(
        @NotBlank String sku,
        String description,
        @NotNull ItemType itemType,
        String baseUom,
        TrackingMode trackingMode,
        boolean perishable,
        Integer shelfLifeDays,
        String categoryId,
        HazmatClass hazmatClass,
        TemperatureBand temperatureBand) {
}
