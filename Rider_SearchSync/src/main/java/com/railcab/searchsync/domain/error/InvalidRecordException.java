package com.railcab.searchsync.domain.error;

/** One source record cannot become a valid document (no key, bad value, id too long). It is skipped and recorded. */
public class InvalidRecordException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String key;
    private final String stage;

    public InvalidRecordException(String key, String stage, String reason) {
        super(reason);
        this.key = key;
        this.stage = stage;
    }

    public InvalidRecordException(String key, String stage, String reason, Throwable cause) {
        super(reason, cause);
        this.key = key;
        this.stage = stage;
    }

    /** The source key of the record, or null when it has none. */
    public String key() {
        return key;
    }

    /** The stage that rejected it (see {@code RejectionStage}). */
    public String stage() {
        return stage;
    }
}
