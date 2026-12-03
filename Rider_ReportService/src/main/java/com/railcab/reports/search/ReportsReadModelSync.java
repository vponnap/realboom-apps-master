package com.railcab.reports.search;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

/**
 * Publishes a record to the search service (Rider_SearchAPI, the only search owner) after it is saved when the data lives in
 * PostgreSQL. With MongoDB the same job is done after each write by {@code ReportsMongoTemplate}. A failure never fails
 * the save: it is logged by the indexer.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportsReadModelSync {

    private final ReportsSearchIndexer searchIndexer;

    public ReportsReadModelSync(ReportsSearchIndexer searchIndexer) {
        this.searchIndexer = searchIndexer;
    }

    /** Indexes {@code saved} (a record just persisted for the bound organization); other types are ignored. */
    public void onSaved(Object saved) {
        if (collectionOf(saved) != null) {
            searchIndexer.index(saved);
        }
    }

    /** The collection code a record type is stored under, null for a type that is not searched. */
    static String collectionOf(Object saved) {
        if (saved instanceof ReportsConfiguration) {
            return ReportsConstants.C004REPORTSCONFIGURATION;
        } else if (saved instanceof SystemConfiguration) {
            return ReportsConstants.C001SYSTEMCONFIGURATION;
        } else if (saved instanceof CustomFieldConfig) {
            return ReportsConstants.C002CUSTOMFIELDCONFIG;
        } else if (saved instanceof TemplateConfig) {
            return ReportsConstants.C003TEMPLATECONFIG;
        } else if (saved instanceof ReportsMetadata) {
            return ReportsConstants.C005REPORTSMETADATA;
        } else if (saved instanceof AuditLogEntry) {
            return ReportsConstants.C011_AUDIT_LOG;
        } else if (saved instanceof MerchantDirectoryEntry) {
            return ReportsConstants.C012_MERCHANT_DETAILS;
        }
        return null;
    }
}
