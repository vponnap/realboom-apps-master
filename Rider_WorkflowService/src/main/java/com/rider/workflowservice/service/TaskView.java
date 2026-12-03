package com.rider.workflowservice.service;

/** Which tasks the list returns: all of them, the caller's own, those nobody has taken yet, or those past their SLA deadline. */
public enum TaskView {
    ALL, MINE, UNASSIGNED, OVERDUE,
    /** Only the tasks the caller is allowed to act on (assigned or offered to them, or open to everyone). */
    ACTIONABLE;

    /** Parses the request parameter; blank or unknown means ALL. */
    public static TaskView parse(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ALL;
        }
    }
}
