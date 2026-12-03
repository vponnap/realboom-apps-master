package com.railcab.reports.readiness.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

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
import com.railcab.reports.readiness.domain.ReportsReadinessPort.SystemConfigurationFacts;
import com.railcab.reports.search.ReportsSearchIndexer;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.customfield.repository.mongo.CustomFieldConfigMongoRepositoryAdapter;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.reportsconfig.repository.mongo.ReportsConfigurationMongoRepositoryAdapter;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.systemconfig.repository.mongo.SystemConfigurationMongoRepositoryAdapter;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.setup.templateconfig.repository.mongo.TemplateConfigMongoRepositoryAdapter;
import com.railcab.reports.tenant.TenantContext;
import com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate;

/**
 * The readiness adapter over the real setup repositories on an embedded MongoDB: it counts what an organization
 * configured, ignores deleted / inactive / superseded records, and never sees another organization's records.
 */
class SetupRepositoriesReadinessAdapterTest {

    private static final String ORG_A = "readiness-org-a";
    private static final String ORG_B = "readiness-org-b";
    private static final String PRODUCT = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private static TenantScopedMongoTemplate mongo;
    private static SetupRepositoriesReadinessAdapter adapter;
    private static SystemConfigurationMongoRepositoryAdapter systems;
    private static CustomFieldConfigMongoRepositoryAdapter fields;
    private static TemplateConfigMongoRepositoryAdapter templates;
    private static ReportsConfigurationMongoRepositoryAdapter reports;

    @BeforeAll
    static void connect() {
        mongo = new TenantScopedMongoTemplate(
                new SimpleMongoClientDatabaseFactory(EmbeddedDatabases.mongoUri() + "/readiness_adapter_test"));
        systems = new SystemConfigurationMongoRepositoryAdapter(template());
        fields = new CustomFieldConfigMongoRepositoryAdapter(template());
        templates = new TemplateConfigMongoRepositoryAdapter(template());
        reports = new ReportsConfigurationMongoRepositoryAdapter(template());
        adapter = new SetupRepositoriesReadinessAdapter(systems, fields, templates, reports);
    }

    private static <T> ReportsMongoTemplate<T> template() {
        ObjectProvider<MongoTemplate> noSecondary = new StaticListableBeanFactory().getBeanProvider(MongoTemplate.class);
        return new ReportsMongoTemplate<>(mongo, noSecondary, mock(ReportsSearchIndexer.class), new ObjectMapper());
    }

    @BeforeEach
    void clean() {
        for (String collection : List.of(ReportsConstants.C001SYSTEMCONFIGURATION,
                ReportsConstants.C002CUSTOMFIELDCONFIG, ReportsConstants.C003TEMPLATECONFIG,
                ReportsConstants.C004REPORTSCONFIGURATION)) {
            mongo.getDb().getCollection(collection).drop();
        }
    }

    private static SystemConfiguration systemConfiguration(boolean tested, List<ReportFormatEnum> formats) {
        SystemConfiguration config = new SystemConfiguration();
        config.setProductName(PRODUCT);
        config.setIsDeleted(false);
        config.setActive(true);
        config.setDatabaseConnectionVerified(tested);
        config.setCloudConnectionVerified(true);
        config.setReportFormat(formats);
        config.setBusinessTimeZone("Asia/Kolkata");
        return config;
    }

    private static CustomFieldConfig customFields(int count, boolean latest) {
        CustomFieldConfig config = new CustomFieldConfig();
        config.setProductName(PRODUCT);
        config.setIsDeleted(false);
        config.setIsLatest(latest);
        config.setCustomFieldConfigData(java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> new CustomFieldConfigData()).toList());
        return config;
    }

    private static TemplateConfig template(String code, TemplateKind kind, boolean active, boolean deleted) {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateName("T " + code);
        template.setTemplateCode(code);
        template.setProductName(PRODUCT);
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateKind(kind);
        template.setActive(active);
        template.setIsDeleted(deleted);
        return template;
    }

    private static ReportsConfiguration reportConfiguration(int specs) {
        ReportsConfiguration config = new ReportsConfiguration();
        config.setProductName(PRODUCT);
        config.setIsDeleted(false);
        config.setReportSpecifications(java.util.stream.IntStream.range(0, specs).mapToObj(i -> new ReportSpec())
                .toList());
        return config;
    }

    @Test
    void countsOrganizationAsSetupAndShowsNothingOfItToOrganizationB() {
        TenantContext.runAs(ORG_A, () -> {
            systems.save(systemConfiguration(true, List.of(ReportFormatEnum.CSV, ReportFormatEnum.PDF)));
            fields.save(customFields(3, true));
            fields.save(customFields(9, false)); // a superseded version is not counted
            templates.create(template("S1", TemplateKind.STYLE, true, false));
            templates.create(template("H1", TemplateKind.HTML, true, false));
            templates.create(template("OFF", TemplateKind.STYLE, false, false));
            templates.create(template("DEL", TemplateKind.STYLE, true, true));
            reports.save(reportConfiguration(2));
        });

        assertThat(adapter.systemConfiguration(ORG_A, PRODUCT))
                .contains(new SystemConfigurationFacts(true, true, 2));
        assertThat(adapter.customFieldCount(ORG_A, PRODUCT)).isEqualTo(3);
        assertThat(adapter.activeTemplateCount(ORG_A, PRODUCT)).as("style and HTML, active, not deleted").isEqualTo(2);
        assertThat(adapter.reportConfigurationCount(ORG_A, PRODUCT)).isEqualTo(2);

        assertThat(adapter.systemConfiguration(ORG_B, PRODUCT)).isEmpty();
        assertThat(adapter.customFieldCount(ORG_B, PRODUCT)).isZero();
        assertThat(adapter.activeTemplateCount(ORG_B, PRODUCT)).isZero();
        assertThat(adapter.reportConfigurationCount(ORG_B, PRODUCT)).isZero();
    }

    @Test
    void anotherProductIsNotCounted() {
        TenantContext.runAs(ORG_A, () -> reports.save(reportConfiguration(1)));
        assertThat(adapter.reportConfigurationCount(ORG_A, "ECOMMERCE_APP")).isZero();
        assertThat(adapter.systemConfiguration(ORG_A, "ECOMMERCE_APP")).isEmpty();
    }

    @Test
    void untestedConfigurationWithoutFormatsAndEmptyListsCountAsZero() {
        TenantContext.runAs(ORG_A, () -> {
            systems.save(systemConfiguration(false, null));
            fields.save(customFields(0, true));
            ReportsConfiguration none = reportConfiguration(0);
            none.setReportSpecifications(null);
            reports.save(none);
        });
        assertThat(adapter.systemConfiguration(ORG_A, PRODUCT)).contains(new SystemConfigurationFacts(false, true, 0));
        assertThat(adapter.customFieldCount(ORG_A, PRODUCT)).isZero();
        assertThat(adapter.reportConfigurationCount(ORG_A, PRODUCT)).isZero();
    }

    @Test
    void restoresTheCallersOrganizationBinding() {
        TenantContext.runAs("caller-org", () -> {
            adapter.activeTemplateCount(ORG_A, PRODUCT);
            assertThat(TenantContext.currentTenantId()).contains("caller-org");
        });
        adapter.activeTemplateCount(ORG_B, PRODUCT);
        assertThat(TenantContext.currentTenantId()).isEmpty();
    }

    @Test
    void eachQueryRunsBoundToTheRequestedOrganization() {
        // with plain mocks: the repositories see exactly the organization asked about while they run
        SystemConfigurationRepository sys = mock(SystemConfigurationRepository.class);
        CustomFieldConfigRepository cf = mock(CustomFieldConfigRepository.class);
        TemplateConfigRepository tpl = mock(TemplateConfigRepository.class);
        ReportsConfigurationRepository rc = mock(ReportsConfigurationRepository.class);
        when(sys.findByProductNameNotDeleted(PRODUCT)).thenAnswer(i -> ORG_A.equals(bound())
                ? Optional.of(systemConfiguration(true, List.of(ReportFormatEnum.XLSX))) : Optional.empty());
        when(cf.findByProductNameActiveLatest(PRODUCT)).thenAnswer(i -> ORG_A.equals(bound())
                ? Optional.of(customFields(1, true)) : Optional.empty());
        when(tpl.findByProductNameActiveNotDeleted(PRODUCT)).thenAnswer(i -> ORG_A.equals(bound())
                ? List.of(template("S", TemplateKind.STYLE, true, false)) : List.of());
        when(rc.findByProductNameActive(PRODUCT)).thenAnswer(i -> ORG_A.equals(bound())
                ? Optional.of(reportConfiguration(1)) : Optional.empty());
        SetupRepositoriesReadinessAdapter scoped = new SetupRepositoriesReadinessAdapter(sys, cf, tpl, rc);

        assertThat(scoped.systemConfiguration(ORG_A, PRODUCT)).isPresent();
        assertThat(scoped.customFieldCount(ORG_A, PRODUCT)).isOne();
        assertThat(scoped.activeTemplateCount(ORG_A, PRODUCT)).isOne();
        assertThat(scoped.reportConfigurationCount(ORG_A, PRODUCT)).isOne();
        assertThat(scoped.systemConfiguration(ORG_B, PRODUCT)).isEmpty();
        assertThat(scoped.customFieldCount(ORG_B, PRODUCT)).isZero();
        assertThat(scoped.activeTemplateCount(ORG_B, PRODUCT)).isZero();
        assertThat(scoped.reportConfigurationCount(ORG_B, PRODUCT)).isZero();
    }

    private static String bound() {
        return TenantContext.currentTenantId().orElse(null);
    }
}
