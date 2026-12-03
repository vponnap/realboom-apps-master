package com.railcab.config.qa.domain;

/** No QA document has the requested name. */
public class QaDocumentNotFoundException extends RuntimeException {

    public QaDocumentNotFoundException() {
        super(QaConstants.MESSAGE_DOCUMENT_NOT_FOUND);
    }
}
