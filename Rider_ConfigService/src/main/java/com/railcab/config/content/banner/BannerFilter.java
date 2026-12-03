package com.railcab.config.content.banner;

/** Admin list filter for banners; null fields are ignored. */
public record BannerFilter(String q, String audience, String cityCode, String language, Boolean active) {
}
