package com.railcab.searchsync.domain.index;

/**
 * An indexed document as seen by a reconcile scan.
 *
 * @param id       document id
 * @param model    the {@code model} field
 * @param modelKey the {@code modelKey} field
 * @param ownerKey the {@code ownerKey} field, or null
 */
public record ScannedDocument(String id, String model, String modelKey, String ownerKey) {
}
