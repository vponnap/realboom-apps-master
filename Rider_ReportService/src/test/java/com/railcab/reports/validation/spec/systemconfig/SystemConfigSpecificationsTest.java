package com.railcab.reports.validation.spec.systemconfig;

import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemConfigSpecificationsTest {

    @Test
    void shouldRejectMissingStorageProvider() {
        StorageConfigPresentSpecification spec = new StorageConfigPresentSpecification();
        FileStorageInfo candidate = new FileStorageInfo();
        assertTrue(spec.validate(candidate).isPresent());
    }

    @Test
    void shouldAcceptStorageProviderWhenPresent() {
        StorageConfigPresentSpecification spec = new StorageConfigPresentSpecification();
        FileStorageInfo candidate = new FileStorageInfo();
        candidate.setProvider(StorageCategoryEnum.CLOUD);
        assertTrue(spec.validate(candidate).isEmpty());
    }

    @Test
    void shouldRejectMailConfigWithoutProvider() {
        MailConfigPresentSpecification spec = new MailConfigPresentSpecification();
        MailConfig candidate = new MailConfig();
        assertTrue(spec.validate(candidate).isPresent());
    }

    @Test
    void shouldRejectSmtpConfigWithoutRequiredFields() {
        SmtpMailConfigRequiredFieldsSpecification spec = new SmtpMailConfigRequiredFieldsSpecification();
        MailConfig candidate = new MailConfig();
        candidate.setProvider(MailProvidersEnum.SMTP);
        assertTrue(spec.validate(candidate).isPresent());
    }

    @Test
    void shouldAcceptSmtpConfigWithRequiredFields() {
        SmtpMailConfigRequiredFieldsSpecification spec = new SmtpMailConfigRequiredFieldsSpecification();
        MailConfig candidate = new MailConfig();
        candidate.setProvider(MailProvidersEnum.SMTP);
        candidate.setHost("smtp.example.com");
        candidate.setPort(587);
        candidate.setUsername("tester@example.com");
        candidate.setPassword("secret");
        candidate.setFromEmail("noreply@example.com");
        assertTrue(spec.validate(candidate).isEmpty());
    }
}
