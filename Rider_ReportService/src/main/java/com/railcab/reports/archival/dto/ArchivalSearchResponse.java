package com.railcab.reports.archival.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArchivalSearchResponse {
    private long total;
    private int page;
    private int size;
    private List<Map<String, Object>> results;
}
