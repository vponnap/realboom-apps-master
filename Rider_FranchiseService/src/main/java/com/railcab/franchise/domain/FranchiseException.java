package com.railcab.franchise.domain;

/** Business-rule failure of a franchise operation; the inbound adapter maps {@link Kind} to HTTP. */
public class FranchiseException extends RuntimeException {

    /** What went wrong, in terms the web layer maps to a status. */
    public enum Kind { INVALID, NOT_FOUND, CONFLICT, FORBIDDEN }

    private final Kind kind;

    public FranchiseException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public FranchiseException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static FranchiseException invalid(String message) {
        return new FranchiseException(Kind.INVALID, message);
    }

    public static FranchiseException notFound(String message) {
        return new FranchiseException(Kind.NOT_FOUND, message);
    }

    public static FranchiseException conflict(String message) {
        return new FranchiseException(Kind.CONFLICT, message);
    }

    public static FranchiseException forbidden(String message) {
        return new FranchiseException(Kind.FORBIDDEN, message);
    }
}
