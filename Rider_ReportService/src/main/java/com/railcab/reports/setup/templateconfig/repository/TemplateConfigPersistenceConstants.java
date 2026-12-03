package com.railcab.reports.setup.templateconfig.repository;

/** Stored field / column names of template configurations that the persistence adapters query on. */
public final class TemplateConfigPersistenceConstants {

    /** Mongo field (and JSON property) holding the template kind (STYLE / HTML). */
    public static final String FIELD_TEMPLATE_KIND = "templateKind";

    private TemplateConfigPersistenceConstants() {
    }
}
