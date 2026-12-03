package com.railcab.config.content.appversion;

/** Admin list filter for app versions; null fields are ignored. */
public record AppVersionFilter(String app, String platform, String cityCode, Boolean active) {
}
