package com.rider.onboardingservice.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/** Minimal page envelope for admin list endpoints (items + paging metadata). */
@Data
@Builder
public class PagedResponse<T> {
    private List<T> items;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}
