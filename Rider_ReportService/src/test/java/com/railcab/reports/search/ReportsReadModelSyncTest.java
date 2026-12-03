package com.railcab.reports.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.model.AuditLogEntry;

/** After a relational save the search service (Rider_SearchAPI) is told; the report service keeps no search index of its own. */
class ReportsReadModelSyncTest {

    private final ReportsSearchIndexer indexer = mock(ReportsSearchIndexer.class);
    private final ReportsReadModelSync sync = new ReportsReadModelSync(indexer);

    private static ReportsMetadata report() {
        ReportsMetadata report = new ReportsMetadata();
        report.setId("r1");
        report.setOwnerTenantId("org-1");
        report.setProductName("Matrimony");
        report.setReportName("Daily signups");
        return report;
    }

    @Test
    void aSavedReportIsPublishedToTheSearchService() {
        ReportsMetadata report = report();

        sync.onSaved(report);

        verify(indexer).index(report);
    }

    @Test
    void aRecordTypeThatIsNotSearchedIsIgnoredEntirely() {
        sync.onSaved("something else");

        verifyNoInteractions(indexer);
    }

    @Test
    void everyRecordTypeMapsToItsCollection() {
        assertThat(ReportsReadModelSync.collectionOf(new com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration()))
                .isEqualTo(ReportsConstants.C004REPORTSCONFIGURATION);
        assertThat(ReportsReadModelSync.collectionOf(new com.railcab.reports.setup.systemconfig.model.SystemConfiguration()))
                .isEqualTo(ReportsConstants.C001SYSTEMCONFIGURATION);
        assertThat(ReportsReadModelSync.collectionOf(new com.railcab.reports.setup.customfield.model.CustomFieldConfig()))
                .isEqualTo(ReportsConstants.C002CUSTOMFIELDCONFIG);
        assertThat(ReportsReadModelSync.collectionOf(new com.railcab.reports.setup.templateconfig.model.TemplateConfig()))
                .isEqualTo(ReportsConstants.C003TEMPLATECONFIG);
        assertThat(ReportsReadModelSync.collectionOf(new AuditLogEntry())).isEqualTo(ReportsConstants.C011_AUDIT_LOG);
        assertThat(ReportsReadModelSync.collectionOf(new com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry()))
                .isEqualTo(ReportsConstants.C012_MERCHANT_DETAILS);
        assertThat(ReportsReadModelSync.collectionOf("nothing")).isNull();
    }
}
