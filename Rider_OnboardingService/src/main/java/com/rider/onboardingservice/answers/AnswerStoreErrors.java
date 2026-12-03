package com.rider.onboardingservice.answers;

import java.sql.SQLException;

/**
 * Describes an answer-store failure for the log without its message: a database error message can quote the failing row
 * ("Failing row contains (... Asha ...)"), i.e. an applicant's answers, so only the exception type and SQL state are kept.
 */
public final class AnswerStoreErrors {

    private AnswerStoreErrors() {
    }

    /** {@code ExceptionType} or {@code ExceptionType (SQL state 23502)}; never the message. */
    public static String describe(Throwable error) {
        String state = null;
        for (Throwable t = error; t != null && state == null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql) {
                state = sql.getSQLState();
            }
        }
        String type = error.getClass().getSimpleName();
        return state == null ? type : type + " (SQL state " + state + ")";
    }
}
