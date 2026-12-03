package com.railcab.config.qa.domain;

/**
 * A screenshot a UI test attached, kept as a document in the DMS. Opened in the portal with the DMS document opener; never
 * inlined.
 *
 * @param documentId DMS document id (letters, digits and dashes, at most 100)
 * @param kind       SCREEN (the final state of the scenario) or FAILURE (the screen when it failed)
 * @param name       short label, at most 100 characters, may be null
 */
public record QaEvidence(String documentId, String kind, String name) {
}
