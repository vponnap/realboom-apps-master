package com.railcab.reports.archival.dto;

import lombok.Data;

@Data
public class ArchivalRetrieveRequest {
    private String collectionName;
    private String id;
    private Boolean restoreToHot;
}
