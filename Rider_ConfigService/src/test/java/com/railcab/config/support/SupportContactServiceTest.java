package com.railcab.config.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Configuration;
import org.junit.jupiter.api.extension.ExtendWith;

import com.railcab.config.definition.model.ValueType;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.SettingResolver.ResolvedValue;
import com.railcab.config.setting.SettingResolver.Resolution;
import com.railcab.config.setting.SettingResolver.Source;

/** Deployment defaults of the support contacts: used per field only when the setting is empty; invalid ones ignored. */
@ExtendWith(OutputCaptureExtension.class)
class SupportContactServiceTest {

    private static final String PHONE = "+919876543210";
    private static final String WHATSAPP = "+919812345678";
    private static final String EMAIL = "help@example.com";

    @Configuration
    @EnableConfigurationProperties(SupportContactProperties.class)
    static class Bind {
    }

    private final SettingResolver resolver = mock(SettingResolver.class);

    private void settings(String phone, String email, String whatsapp) {
        Map<String, ResolvedValue> values = new HashMap<>();
        values.put(SupportContactConstants.PHONE_KEY, new ResolvedValue(phone, ValueType.STRING, Source.DEFAULT, 0));
        values.put(SupportContactConstants.EMAIL_KEY, new ResolvedValue(email, ValueType.STRING, Source.GLOBAL, 1));
        if (whatsapp != null) {
            values.put(SupportContactConstants.WHATSAPP_KEY, new ResolvedValue(whatsapp, ValueType.STRING, Source.GLOBAL, 1));
        }
        when(resolver.resolve(isNull(), eq(SupportContactConstants.KEYS))).thenReturn(new Resolution(1, values, List.of()));
    }

    @Test
    void emptySettingsFallBackToTheDeploymentDefaults() {
        settings("", " ", null);
        SupportContactService service = new SupportContactService(resolver,
                new SupportContactProperties(PHONE, WHATSAPP, EMAIL));

        assertThat(service.current()).isEqualTo(new SupportContactService.SupportContacts(PHONE, EMAIL, WHATSAPP));
    }

    @Test
    void anAdminValueWinsFieldByField() {
        settings("+911234567890", "", null);
        SupportContactService service = new SupportContactService(resolver,
                new SupportContactProperties(PHONE, WHATSAPP, EMAIL));

        assertThat(service.current()).isEqualTo(
                new SupportContactService.SupportContacts("+911234567890", EMAIL, WHATSAPP));
    }

    @Test
    void nothingSetAnywhereStaysNull() {
        settings("", "", null);
        SupportContactService service = new SupportContactService(resolver, new SupportContactProperties(null, "", " "));

        assertThat(service.current()).isEqualTo(new SupportContactService.SupportContacts(null, null, null));
    }

    @Test
    void deploymentValuesAreTrimmedAndInvalidOnesIgnoredWithAWarning(CapturedOutput output) {
        SupportContactProperties props = new SupportContactProperties(" " + PHONE + " ", "98123 45678", "not-an-email");

        assertThat(props.defaultPhone()).isEqualTo(PHONE);
        assertThat(props.defaultWhatsapp()).isNull();
        assertThat(props.defaultEmail()).isNull();
        assertThat(output).contains("Ignoring " + SupportContactConstants.DEFAULT_WHATSAPP_PROPERTY)
                .contains("Ignoring " + SupportContactConstants.DEFAULT_EMAIL_PROPERTY)
                .doesNotContain("98123 45678").doesNotContain("not-an-email");
    }

    @Test
    void bindsFromPropertiesAndAnInvalidValueDoesNotStopStartup() {
        new ApplicationContextRunner().withUserConfiguration(Bind.class)
                .withPropertyValues(SupportContactConstants.DEFAULT_PHONE_PROPERTY + "=" + PHONE,
                        SupportContactConstants.DEFAULT_WHATSAPP_PROPERTY + "=12345",
                        SupportContactConstants.DEFAULT_EMAIL_PROPERTY + "=" + EMAIL)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    SupportContactProperties props = ctx.getBean(SupportContactProperties.class);
                    assertThat(props.defaultPhone()).isEqualTo(PHONE);
                    assertThat(props.defaultWhatsapp()).isNull();
                    assertThat(props.defaultEmail()).isEqualTo(EMAIL);
                });
    }
}
