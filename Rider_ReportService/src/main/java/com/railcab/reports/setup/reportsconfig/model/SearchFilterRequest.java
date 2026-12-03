package com.railcab.reports.setup.reportsconfig.model;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import lombok.Data;

@Data
public class SearchFilterRequest {

    @JsonPropertyDescription("Name of the field to filter on")
    private String fieldName;

    @JsonPropertyDescription("Value to filter the field by")
    private String fieldValue;

    @JsonPropertyDescription("Data type of the field (e.g., string, number, date, boolean)")
    private String fieldType; // string | number | date | boolean
    
    @JsonPropertyDescription("condition")
    private String condition;
    
    @JsonPropertyDescription("operator")
    private String operator;

    @JsonPropertyDescription("dateGroup")
    private boolean dateGroup;
}

