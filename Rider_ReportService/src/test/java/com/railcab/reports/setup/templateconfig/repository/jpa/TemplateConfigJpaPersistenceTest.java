package com.railcab.reports.setup.templateconfig.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.railcab.reports.ReportsApplication;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.persistence.EmbeddedDatabases;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.tenant.TenantContext;

/**
 * Relational mode on a real PostgreSQL (embedded binaries): Flyway applies V2 (template_kind with default STYLE),
 * Hibernate validates the entity against it, the HTML fields round-trip through the jsonb payload, a row written before
 * V2 reads as STYLE, the per-product default-template lookup leaves HTML templates out, and organization A's templates
 * are invisible to organization B.
 */
@SpringBootTest(classes = ReportsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.profiles.active=test,jpa"})
class TemplateConfigJpaPersistenceTest {

    private static final String ORG_A = "org-a";
    private static final String ORG_B = "org-b";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        String url = EmbeddedDatabases.freshPostgresDatabase("reports_html_templates");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @Autowired
    private TemplateConfigRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from template_config");
    }

    private static TemplateConfig html(String code) {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateName("Summary " + code);
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateCode(code);
        template.setTemplateKind(TemplateKind.HTML);
        template.setHtmlBody("<p>{{reportName}} राहुल</p>");
        template.setHtmlBodySha256("sha");
        template.setHtmlBodyBytes(30);
        template.setHtmlWarnings(List.of("UNKNOWN_PLACEHOLDER: x"));
        template.setActive(true);
        template.setIsDeleted(false);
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
        return template;
    }

    @Test
    void migrationAddsTheKindColumnWithAStyleDefault() {
        assertThat(jdbc.queryForObject("select column_default from information_schema.columns "
                + "where table_name = 'template_config' and column_name = 'template_kind'", String.class))
                .contains("STYLE");
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where version = '2' and success",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void htmlFieldsRoundTripAndTheKindIsAColumn() {
        TemplateConfig saved = TenantContext.callAs(ORG_A, () -> repository.create(html("H1")));

        TemplateConfig read = TenantContext.callAs(ORG_A, () -> repository.findByIdNotDeleted(saved.getId()).orElseThrow());

        assertThat(read.getTemplateKind()).isEqualTo(TemplateKind.HTML);
        assertThat(read.getHtmlBody()).isEqualTo("<p>{{reportName}} राहुल</p>");
        assertThat(read.getHtmlBodySha256()).isEqualTo("sha");
        assertThat(read.getHtmlBodyBytes()).isEqualTo(30);
        assertThat(read.getHtmlWarnings()).containsExactly("UNKNOWN_PLACEHOLDER: x");
        assertThat(jdbc.queryForObject("select template_kind from template_config where id = ?", String.class,
                saved.getId())).isEqualTo("HTML");
        assertThat(jdbc.queryForObject("select owner_tenant_id from template_config where id = ?", String.class,
                saved.getId())).isEqualTo(ORG_A);
    }

    @Test
    void rowsWrittenBeforeTheKindExistedReadAsStyle() {
        String id = UUID.randomUUID().toString();
        jdbc.update("insert into template_config (id, owner_tenant_id, product_name, template_name, report_format, "
                + "template_code, is_deleted, active, payload) values (?, ?, 'RIDES', 'Legacy', 'PDF', 'OLD_1', false, true, "
                + "cast(? as jsonb))", id, ORG_A,
                "{\"templateName\":\"Legacy\",\"productName\":\"RIDES\",\"reportFormat\":\"PDF\",\"templateCode\":\"OLD_1\"}");

        TemplateConfig legacy = TenantContext.callAs(ORG_A, () -> repository.findByTemplateCode("OLD_1").orElseThrow());

        assertThat(legacy.getTemplateKind()).isEqualTo(TemplateKind.STYLE);
        assertThat(jdbc.queryForObject("select template_kind from template_config where id = ?", String.class, id))
                .isEqualTo("STYLE");
        assertThat(TenantContext.callAs(ORG_A,
                () -> repository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF)))
                .hasValueSatisfying(t -> assertThat(t.getTemplateCode()).isEqualTo("OLD_1"));
    }

    @Test
    void theProductDefaultTemplateLookupNeverReturnsAnHtmlTemplate() {
        TenantContext.runAs(ORG_A, () -> {
            repository.create(html("H1"));
            assertThat(repository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF)).isEmpty();
            repository.create(style("S1"));
            assertThat(repository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF))
                    .hasValueSatisfying(t -> assertThat(t.getTemplateCode()).isEqualTo("S1"));
        });
    }

    @Test
    void organizationBCannotSeeOrganizationATemplates() {
        TemplateConfig mine = TenantContext.callAs(ORG_A, () -> repository.create(html("H1")));

        TenantContext.runAs(ORG_B, () -> {
            assertThat(repository.findById(mine.getId())).isEmpty();
            assertThat(repository.findByIdNotDeleted(mine.getId())).isEmpty();
            assertThat(repository.findByTemplateCode("H1")).isEmpty();
            assertThat(repository.findByTemplateCodeNotDeleted("H1")).isEmpty();
            assertThat(repository.findAllNotDeleted()).isEmpty();
            assertThat(repository.findByProductNameActiveNotDeleted("RIDES")).isEmpty();
        });
        assertThat(TenantContext.callAs(ORG_A, () -> repository.findAllNotDeleted())).hasSize(1);
    }
}
