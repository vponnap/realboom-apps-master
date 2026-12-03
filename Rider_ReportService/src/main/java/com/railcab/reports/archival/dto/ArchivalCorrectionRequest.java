package com.railcab.reports.archival.dto;

import lombok.Data;

import java.util.Map;

@Data
public class ArchivalCorrectionRequest {
    private String collectionName;
    private String id;
    private Map<String, Object> correctedFields;
    private String reason;
}
