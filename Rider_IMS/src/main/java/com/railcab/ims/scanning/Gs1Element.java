package com.railcab.ims.scanning;

/** One decoded (application identifier, value) pair from a GS1 barcode (§5.11 FR-SCN-001). */
public record Gs1Element(String applicationIdentifier, String value) {
}
