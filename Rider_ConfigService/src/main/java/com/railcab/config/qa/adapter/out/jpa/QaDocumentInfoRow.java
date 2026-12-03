package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;

/** Closed projection: the list columns of a document, never the markdown. */
public interface QaDocumentInfoRow {

    String getName();

    String getTitle();

    Instant getUpdatedAt();

    int getSizeBytes();

    String getCategory();

    String getModule();
}
