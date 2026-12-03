package com.railcab.reports.archival.dto;

import com.railcab.reports.archival.model.ArchivalTier;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArchivalCorrectionResponse {
    private String correctionId;
    private String collectionName;
    private String id;
    private int correctionVersion;
    private ArchivalTier tierAtCorrection;
    private String reason;
    private String correctedBy;
    private Instant correctedAt;
}
