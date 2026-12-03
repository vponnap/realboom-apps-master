package com.railcab.reports.setup.systemconfig.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductInfoDTO(String productName, String description) {
}
