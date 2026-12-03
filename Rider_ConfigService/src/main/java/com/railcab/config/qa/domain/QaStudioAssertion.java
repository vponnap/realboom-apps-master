package com.railcab.config.qa.domain;

/**
 * One check a studio case makes on the response.
 *
 * @param type     STATUS, JSON_PATH_EXISTS, JSON_PATH_EQUALS, JSON_PATH_CONTAINS, HEADER_CONTAINS or MAX_TIME_MS
 * @param path     JSON path such as {@code $.responseObject.id} (the JSON_PATH_* types)
 * @param name     response header name (HEADER_CONTAINS)
 * @param expected STATUS: a list of 1 to 5 status codes; MAX_TIME_MS: a whole number of milliseconds; the others: text
 */
public record QaStudioAssertion(String type, String path, String name, Object expected) {
}
