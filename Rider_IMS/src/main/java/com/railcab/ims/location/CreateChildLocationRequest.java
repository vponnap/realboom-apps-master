package com.railcab.ims.location;

import java.math.BigDecimal;
import java.util.Set;

import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateChildLocationRequest(
        @NotBlank String parentId,
        @NotBlank String code,
        @NotBlank String name,
        @NotNull LocationLevel level,
        @NotNull LocationType locationType,
        Integer pickSequence,
        BigDecimal capacityWeight,
        BigDecimal capacityVolume,
        MixingRule mixingRule,
        TemperatureBand temperatureBand,
        Set<HazmatClass> hazmatAllowed,
        boolean pickable,
        boolean countable) {
}
