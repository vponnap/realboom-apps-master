package com.railcab.reports.htmltemplate.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.htmltemplate.adapter.out.audit.AuditLogHtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.adapter.out.customfield.CustomFieldConfigCatalog;
import com.railcab.reports.htmltemplate.adapter.out.mustache.JMustacheTemplateFiller;
import com.railcab.reports.htmltemplate.adapter.out.render.BoundedRenderExecutor;
import com.railcab.reports.htmltemplate.adapter.out.render.BundledFonts;
import com.railcab.reports.htmltemplate.adapter.out.render.OpenHtmlToPdfRenderer;
import com.railcab.reports.htmltemplate.adapter.out.sanitise.JsoupHtmlSanitiser;
import com.railcab.reports.htmltemplate.application.HtmlReportModelBuilder;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateResolver;
import com.railcab.reports.htmltemplate.application.HtmlTemplateSelectionValidator;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog;
import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlPdfRenderer;
import com.railcab.reports.htmltemplate.domain.HtmlSanitiser;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimits;
import com.railcab.reports.htmltemplate.domain.TemplateFiller;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;

/** Wiring of the HTML report template feature: adapters behind their ports, limits from the properties. */
@Configuration
@EnableConfigurationProperties(HtmlTemplateProperties.class)
public class HtmlTemplateConfiguration {

    /** Classpath location of the starter template returned to the editor. */
    static final String STARTER_TEMPLATE = "/templates/html/starter-report.html";

    @Bean
    @ConditionalOnMissingBean
    Clock reportsClock() {
        return Clock.systemUTC();
    }

    @Bean
    HtmlTemplateLimits htmlTemplateLimits(HtmlTemplateProperties properties) {
        return new HtmlTemplateLimits(properties.maxBodyBytes(), properties.maxDataUriBytes(), properties.maxRows(),
                properties.maxPreviewRows(), properties.maxPages(), properties.renderTimeout(),
                properties.defaultTimeZone());
    }

    @Bean
    DataUriPolicy htmlTemplateDataUriPolicy(HtmlTemplateProperties properties) {
        return new DataUriPolicy(properties.maxDataUriBytes());
    }

    @Bean
    HtmlSanitiser htmlSanitiser(DataUriPolicy dataUriPolicy) {
        return new JsoupHtmlSanitiser(dataUriPolicy);
    }

    @Bean
    TemplateFiller htmlTemplateFiller() {
        return new JMustacheTemplateFiller();
    }

    @Bean
    BundledFonts bundledFonts() {
        return BundledFonts.load();
    }

    @Bean
    HtmlPdfRenderer htmlPdfRenderer(BundledFonts fonts, DataUriPolicy dataUriPolicy) {
        return new OpenHtmlToPdfRenderer(fonts, dataUriPolicy);
    }

    @Bean(destroyMethod = "close")
    BoundedRenderExecutor htmlRenderExecutor(HtmlTemplateProperties properties) {
        return new BoundedRenderExecutor(properties.maxConcurrentRenders(), properties.renderQueueCapacity());
    }

    @Bean
    CustomFieldCatalog htmlTemplateCustomFieldCatalog(CustomFieldConfigRepository repository) {
        return new CustomFieldConfigCatalog(repository);
    }

    @Bean
    HtmlTemplateAuditTrail htmlTemplateAuditTrail(AuditLogService auditLogService, ObjectMapper objectMapper) {
        return new AuditLogHtmlTemplateAuditTrail(auditLogService, objectMapper);
    }

    @Bean
    HtmlReportModelBuilder htmlReportModelBuilder(Clock clock, CustomFieldCatalog catalog,
            HtmlTemplateProperties properties) {
        return new HtmlReportModelBuilder(clock, catalog, properties.defaultTimeZone());
    }

    @Bean
    HtmlTemplateApplicationService htmlTemplateApplicationService(HtmlSanitiser sanitiser, TemplateFiller filler,
            HtmlPdfRenderer renderer, BoundedRenderExecutor executor, HtmlReportModelBuilder modelBuilder,
            HtmlTemplateLimits limits) {
        return new HtmlTemplateApplicationService(sanitiser, filler, renderer, executor, modelBuilder, limits,
                loadStarterTemplate());
    }

    @Bean
    HtmlTemplateResolver htmlTemplateResolver(TemplateConfigRepository templateConfigRepository) {
        return new HtmlTemplateResolver(templateConfigRepository);
    }

    @Bean
    HtmlTemplateSelectionValidator htmlTemplateSelectionValidator(TemplateConfigRepository templateConfigRepository) {
        return new HtmlTemplateSelectionValidator(templateConfigRepository);
    }

    static String loadStarterTemplate() {
        try (InputStream in = HtmlTemplateConfiguration.class.getResourceAsStream(STARTER_TEMPLATE)) {
            if (in == null) {
                throw new UncheckedIOException(new IOException("Missing resource " + STARTER_TEMPLATE));
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
