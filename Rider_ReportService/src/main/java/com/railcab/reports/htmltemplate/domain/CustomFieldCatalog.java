package com.railcab.reports.htmltemplate.domain;

import java.util.List;

/**
 * Port: the custom fields an application (product) has configured, for the template data model.
 */
public interface CustomFieldCatalog {

    /** One configured custom field. */
    record CustomField(String name, String label, String dataType, boolean sensitive) {
    }

    /**
     * @param productName the application
     * @return its active custom fields in configured order; empty when it has none
     */
    List<CustomField> fieldsOf(String productName);
}
