package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * A document without its content, for the list.
 *
 * @param name      slug
 * @param title     display title
 * @param updatedAt last change
 * @param sizeBytes markdown size in UTF-8 bytes
 * @param category  QA or API
 * @param module    the API module, null for a QA document
 */
public record QaDocumentInfo(String name, String title, Instant updatedAt, int sizeBytes, String category, String module) {

    /** A QA document (no module). */
    public QaDocumentInfo(String name, String title, Instant updatedAt, int sizeBytes) {
        this(name, title, updatedAt, sizeBytes, QaConstants.CATEGORY_QA, null);
    }
}
