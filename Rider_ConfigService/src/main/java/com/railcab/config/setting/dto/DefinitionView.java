package com.railcab.config.setting.dto;

import java.util.List;

import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;

/** A setting definition as shown to admins. */
public record DefinitionView(String key, ValueType valueType, String defaultValue, String min, String max,
                             List<String> enumValues, String unit, String category, String description, Risk risk,
                             boolean cityOverridable, String ownerService, boolean active, Integer wave,
                             String consumerReadiness, boolean seedDefault) {
}
