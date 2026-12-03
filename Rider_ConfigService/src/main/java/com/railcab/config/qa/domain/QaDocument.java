package com.railcab.config.qa.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * A QA document (test plan, pilot script) kept as markdown.
 *
 * @param name      unique slug, a-z 0-9 and dash, 1 to 64 characters
 * @param title     display title
 * @param markdown  the content
 * @param updatedAt last create or replace
 * @param category  QA (test plan, pilot script) or API (one document per API module)
 * @param module    the API module of an API document, null for a QA document
 */
public record QaDocument(String name, String title, String markdown, Instant updatedAt, String category, String module) {

    /** A QA document (no module). */
    public QaDocument(String name, String title, String markdown, Instant updatedAt) {
        this(name, title, markdown, updatedAt, QaConstants.CATEGORY_QA, null);
    }

    /** Size of the markdown in UTF-8 bytes. */
    public int sizeBytes() {
        return markdown.getBytes(StandardCharsets.UTF_8).length;
    }
}
