package com.railcab.config.qa.domain;

import java.time.Instant;

/**
 * A named group of tests, picked by a Cucumber tag expression, that can be run from the portal.
 *
 * @param id            generated UUID
 * @param name          unique name, 3 to 100 characters
 * @param workspace     UI or API
 * @param suite         REGRESSION, SMOKE or OTHER
 * @param tagExpression Cucumber tag expression
 * @param description   free text, may be empty
 * @param createdBy     user id of the creator
 * @param createdAt     creation time
 * @param updatedAt     last change
 * @param version       optimistic lock; null until stored
 */
public record QaTestSet(String id, String name, String workspace, String suite, String tagExpression,
                        String description, String createdBy, Instant createdAt, Instant updatedAt, Long version) {
}
