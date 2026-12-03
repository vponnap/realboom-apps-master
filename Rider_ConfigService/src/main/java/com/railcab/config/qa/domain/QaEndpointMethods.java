package com.railcab.config.qa.domain;

import java.util.List;

/** Which HTTP methods an operation of the privilege catalog stands for. Pure and stateless. */
public final class QaEndpointMethods {

    private QaEndpointMethods() {
    }

    /**
     * The methods of an operation: CREATE = POST, READ and LIST = GET, UPDATE = PUT and PATCH, DELETE = DELETE,
     * MANAGE = every method that reads or changes.
     *
     * @param operation the catalog operation, may be null
     * @return the methods in display order; empty for an unknown operation
     */
    public static List<String> forOperation(String operation) {
        if (operation == null) {
            return List.of();
        }
        return switch (operation) {
            case "CREATE" -> List.of("POST");
            case "READ", "LIST" -> List.of("GET");
            case "UPDATE" -> List.of("PUT", "PATCH");
            case "DELETE" -> List.of("DELETE");
            case "MANAGE" -> List.of("GET", "POST", "PUT", "PATCH", "DELETE");
            default -> List.of();
        };
    }
}
