package com.matrimonial.api.config;

import com.matrimonial.api.service.storage.DmsUploadPurpose;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** app.dms.document-types binds per purpose, defaults to nothing, and rejects a malformed code at startup. */
class DmsPropertiesBindingTest {

    @Configuration
    @EnableConfigurationProperties(DmsProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class);

    @Test
    void byDefaultNoPurposeHasADocumentType() {
        runner.run(ctx -> {
            DmsProperties properties = ctx.getBean(DmsProperties.class);
            assertThat(properties.getDocumentTypes()).isEmpty();
            for (DmsUploadPurpose purpose : DmsUploadPurpose.values()) {
                assertThat(properties.documentTypeFor(purpose)).isEmpty();
            }
            assertThat(properties.getCategory()).isEqualTo("matrimony-media");
        });
    }

    @Test
    void emptyValuesAsSetInApplicationPropertiesMeanNoType() {
        runner.withPropertyValues("app.dms.document-types.PROFILE_PHOTO=", "app.dms.document-types.MESSAGE_ATTACHMENT=").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            DmsProperties properties = ctx.getBean(DmsProperties.class);
            assertThat(properties.documentTypeFor(DmsUploadPurpose.PROFILE_PHOTO)).isEmpty();
            assertThat(properties.documentTypeFor(DmsUploadPurpose.MESSAGE_ATTACHMENT)).isEmpty();
        });
    }

    @Test
    void aConfiguredCodeBindsForItsPurposeOnly() {
        runner.withPropertyValues("app.dms.document-types.PROFILE_PHOTO=MATRIMONY_PHOTO").run(ctx -> {
            DmsProperties properties = ctx.getBean(DmsProperties.class);
            assertThat(properties.documentTypeFor(DmsUploadPurpose.PROFILE_PHOTO)).contains("MATRIMONY_PHOTO");
            assertThat(properties.documentTypeFor(DmsUploadPurpose.MESSAGE_ATTACHMENT)).isEmpty();
        });
    }

    @Test
    void aMalformedCodeFailsStartup() {
        runner.withPropertyValues("app.dms.document-types.PROFILE_PHOTO=bad code;drop").run(ctx -> assertThat(ctx).hasFailed());
    }
}
