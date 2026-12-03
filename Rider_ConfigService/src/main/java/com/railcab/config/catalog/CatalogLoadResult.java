package com.railcab.config.catalog;

/** What one catalog load did. */
public record CatalogLoadResult(int inserted, int updated, int deactivated) {
}
