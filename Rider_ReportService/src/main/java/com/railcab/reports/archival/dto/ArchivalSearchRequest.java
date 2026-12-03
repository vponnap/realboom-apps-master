package com.railcab.reports.archival.dto;

import lombok.Data;

@Data
public class ArchivalSearchRequest {
    private String collectionName;
    private String searchField;
    private String searchValue;
    private Integer page = 0;
    private Integer size = 20;
    private Boolean includeWarm = true;
    private Boolean includeCold = false;
    private Boolean hydrateCold = false;
    // MANIFEST (fast), FULL_S3_SCAN (manifest + hydrate), or FULL_S3_ONLY (no Mongo manifest)
    private String coldSearchMode = "MANIFEST";
    // Used only for FULL_S3_SCAN safety.
    private Integer coldScanLimit = 5000;
}
