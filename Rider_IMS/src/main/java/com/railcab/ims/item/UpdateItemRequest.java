package com.railcab.ims.item;

import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

public record UpdateItemRequest(
        String description,
        String baseUom,
        TrackingMode trackingMode,
        boolean perishable,
        Integer shelfLifeDays,
        String categoryId,
        HazmatClass hazmatClass,
        TemperatureBand temperatureBand) {
}
