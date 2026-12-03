package com.railcab.reports.archival.dto;

import com.railcab.reports.archival.model.ArchivalTier;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArchivalRetrieveResponse {
    private String collectionName;
    private String id;
    private ArchivalTier tier;
    private boolean restoredToHot;
    private Object document;
}
