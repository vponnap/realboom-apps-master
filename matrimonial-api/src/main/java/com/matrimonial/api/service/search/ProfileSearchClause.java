package com.matrimonial.api.service.search;

/** One filter condition on an indexed field, in Rider_SearchAPI's terms: {@code operator} is EQ, NE, GE, GT, LE, LT, LIKE or IN. */
public record ProfileSearchClause(String field, String operator, String value) {

    public static ProfileSearchClause eq(String field, Object value) {
        return new ProfileSearchClause(field, "EQ", String.valueOf(value));
    }

    public static ProfileSearchClause ge(String field, Object value) {
        return new ProfileSearchClause(field, "GE", String.valueOf(value));
    }

    public static ProfileSearchClause le(String field, Object value) {
        return new ProfileSearchClause(field, "LE", String.valueOf(value));
    }

    public static ProfileSearchClause like(String field, Object value) {
        return new ProfileSearchClause(field, "LIKE", String.valueOf(value));
    }
}
