package com.railcab.train.admin.traveluser.dto;

import java.util.List;

/** One page of saved passengers (one-based {@code page}). */
public record TravelUserAdminListResponse(List<TravelUserAdminItem> items, long total, int page, int pageSize) {
}
