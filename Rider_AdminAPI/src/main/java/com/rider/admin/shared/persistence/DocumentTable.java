package com.rider.admin.shared.persistence;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an Admin model to its Postgres table in rider_admin. Every such table has the shape
 * (id varchar primary key, doc jsonb, created_at, updated_at) -- see V1__admin_documents.sql --
 * and is read/written through {@link JsonDocumentStore}. Replaces Mongo's @Document(collection).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DocumentTable {
    String value();
}
