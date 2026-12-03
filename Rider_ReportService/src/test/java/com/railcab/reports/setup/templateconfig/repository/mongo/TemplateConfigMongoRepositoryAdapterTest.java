package com.railcab.reports.setup.templateconfig.repository.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.persistence.EmbeddedDatabases;
import com.railcab.reports.search.ReportsSearchIndexer;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.tenant.TenantContext;
import com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate;

/**
 * Mongo adapter on a real MongoDB (embedded): the HTML fields round-trip, documents stored before the kind existed read
 * as STYLE, the per-product default-template lookup never returns an HTML template, and organization A's templates are
 * invisible to organization B.
 */
class TemplateConfigMongoRepositoryAdapterTest {

    private static final String ORG_A = "org-a";
    private static final String ORG_B = "org-b";

    private static TenantScopedMongoTemplate mongo;
    private static TemplateConfigMongoRepositoryAdapter adapter;

    @BeforeAll
    static void connect() {
        mongo = new TenantScopedMongoTemplate(
                new SimpleMongoClientDatabaseFactory(EmbeddedDatabases.mongoUri() + "/html_template_adapter_test"));
        ObjectProvider<MongoTemplate> noSecondary = new StaticListableBeanFactory().getBeanProvider(MongoTemplate.class);
        adapter = new TemplateConfigMongoRepositoryAdapter(
                new ReportsMongoTemplate<>(mongo, noSecondary, mock(ReportsSearchIndexer.class), new ObjectMapper()));
    }

    @BeforeEach
    void clean() {
        mongo.getDb().getCollection(ReportsConstants.C003TEMPLATECONFIG).drop();
    }

    private static TemplateConfig html(String code) {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateName("Summary " + code);
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateCode(code);
        template.setTemplateKind(TemplateKind.HTML);
        template.setHtmlBody("<p>{{reportName}}</p>");
        template.setHtmlBodySha256("sha");
        template.setHtmlBodyBytes(21);
        template.setHtmlWarnings(List.of("UNKNOWN_PLACEHOLDER: x"));
        template.setActive(true);
        template.setIsDeleted(false);
        template.setVersion(5);
        return template;
    }

    private static TemplateConfig style(String code) {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateName("Default " + code);
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateCode(code);
        template.setActive(true);
        template.setIsDeleted(false);
        template.setVersion(1);
        return template;
    }

    @Test
    void htmlFieldsRoundTrip() {
        TemplateConfig saved = TenantContext.callAs(ORG_A, () -> adapter.create(html("H1")));

        TemplateConfig read = TenantContext.callAs(ORG_A, () -> adapter.findByIdNotDeleted(saved.getId()).orElseThrow());

        assertThat(read.getTemplateKind()).isEqualTo(TemplateKind.HTML);
        assertThat(read.getHtmlBody()).isEqualTo("<p>{{reportName}}</p>");
        assertThat(read.getHtmlBodySha256()).isEqualTo("sha");
        assertThat(read.getHtmlBodyBytes()).isEqualTo(21);
        assertThat(read.getHtmlWarnings()).containsExactly("UNKNOWN_PLACEHOLDER: x");
        assertThat(read.getOwnerTenantId()).isEqualTo(ORG_A);
        Document raw = mongo.getDb().getCollection(ReportsConstants.C003TEMPLATECONFIG).find().first();
        assertThat(raw.getString("templateKind")).isEqualTo("HTML");
    }

    @Test
    void documentsStoredBeforeTheKindExistedReadAsStyle() {
        mongo.getDb().getCollection(ReportsConstants.C003TEMPLATECONFIG).insertOne(new Document("templateName", "Legacy")
                .append("productName", "RIDES").append("reportFormat", "PDF").append("templateCode", "OLD_1")
                .append("isDeleted", false).append("active", true).append("ownerTenantId", ORG_A));

        TemplateConfig legacy = TenantContext.callAs(ORG_A, () -> adapter.findByTemplateCode("OLD_1").orElseThrow());

        assertThat(legacy.getTemplateKind()).isEqualTo(TemplateKind.STYLE);
        assertThat(legacy.isHtmlTemplate()).isFalse();
        assertThat(legacy.getHtmlBody()).isNull();
        assertThat(TenantContext.callAs(ORG_A,
                () -> adapter.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF)))
                .hasValueSatisfying(t -> assertThat(t.getTemplateCode()).isEqualTo("OLD_1"));
    }

    @Test
    void theProductDefaultTemplateLookupNeverReturnsAnHtmlTemplate() {
        TenantContext.runAs(ORG_A, () -> {
            adapter.create(html("H1"));
            assertThat(adapter.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF)).isEmpty();
            adapter.create(style("S1"));
            assertThat(adapter.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF))
                    .hasValueSatisfying(t -> assertThat(t.getTemplateCode()).isEqualTo("S1"));
            assertThat(adapter.findByProductNameActiveNotDeleted("RIDES")).hasSize(2);
        });
    }

    @Test
    void organizationBCannotSeeOrOverwriteOrganizationATemplates() {
        TemplateConfig mine = TenantContext.callAs(ORG_A, () -> adapter.create(html("H1")));

        TenantContext.runAs(ORG_B, () -> {
            assertThat(adapter.findById(mine.getId())).isEmpty();
            assertThat(adapter.findByIdNotDeleted(mine.getId())).isEmpty();
            assertThat(adapter.findByTemplateCode("H1")).isEmpty();
            assertThat(adapter.findByTemplateCodeNotDeleted("H1")).isEmpty();
            assertThat(adapter.findAllNotDeleted()).isEmpty();
            assertThat(adapter.findByProductNameActiveNotDeleted("RIDES")).isEmpty();
            assertThat(adapter.findByProductNameTemplateNameReportFormatNotDeleted("RIDES", "Summary H1",
                    ReportFormatEnum.PDF)).isEmpty();
            TemplateConfig stolen = html("H1");
            stolen.setId(mine.getId());
            assertThatThrownBy(() -> adapter.update(stolen)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("another organization");
        });
        assertThat(TenantContext.callAs(ORG_A, () -> adapter.findAllNotDeleted())).hasSize(1);
    }
}
