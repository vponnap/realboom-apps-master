package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.common.ConfigException;

/** Formats of the contact and address STRING settings; empty always passes, other keys are not checked. */
class StringSettingValidatorTest {

    private final StringSettingValidator validator = new StringSettingValidator();

    @Test
    void phoneAndWhatsappMustBeE164() {
        for (String key : List.of("support.phone", "support.whatsapp")) {
            for (String ok : List.of("+919876543210", "+14155552671", "+971500000000", "+12345678")) {
                assertThatCode(() -> validator.validate(key, ok)).as(ok).doesNotThrowAnyException();
            }
            for (String bad : List.of("919876543210", "+0919876543210", "+91 9876543210", "+1234567", "+1234567890123456", "+91abc")) {
                assertThatThrownBy(() -> validator.validate(key, bad)).as(bad).isInstanceOf(ConfigException.class)
                        .hasMessageContaining("international format");
            }
        }
    }

    @Test
    void emailMustBeOnePlainAddress() {
        for (String ok : List.of("support@example.com", "help.desk+in@org-a.co.in", "a@b.io")) {
            assertThatCode(() -> validator.validate("support.email", ok)).as(ok).doesNotThrowAnyException();
        }
        for (String bad : List.of("support", "a@b", "@example.com", "a@-x.com", "a,b@example.com", "x@example.com y@example.com")) {
            assertThatThrownBy(() -> validator.validate("support.email", bad)).as(bad).isInstanceOf(ConfigException.class);
        }
    }

    @Test
    void theShareBaseUrlMustBeAPlainWebAddress() {
        for (String ok : List.of("https://track.example.com", "http://localhost:4200", "https://app.example.com/rider")) {
            assertThatCode(() -> validator.validate("ride.share.baseUrl", ok)).as(ok).doesNotThrowAnyException();
        }
        for (String bad : List.of("track.example.com", "ftp://x.example.com", "https://x.example.com/?a=1", "https://x.example.com/#t",
                "javascript:alert(1)", "https://user@x.example.com", "https://exa mple.com")) {
            assertThatThrownBy(() -> validator.validate("ride.share.baseUrl", bad)).as(bad).isInstanceOf(ConfigException.class);
        }
    }

    @Test
    void emptyAndOtherKeysPass() {
        for (String key : List.of("support.phone", "support.email", "support.whatsapp", "ride.share.baseUrl")) {
            assertThatCode(() -> validator.validate(key, "")).doesNotThrowAnyException();
            assertThatCode(() -> validator.validate(key, null)).doesNotThrowAnyException();
        }
        assertThatCode(() -> validator.validate("workflow.allocation.rules", "not a phone")).doesNotThrowAnyException();
    }
}
