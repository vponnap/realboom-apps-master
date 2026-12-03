package com.railcab.config.support;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Deployment defaults of the support contacts ({@code railcab.config.support.*}, env {@code SUPPORT_PHONE},
 * {@code SUPPORT_WHATSAPP}, {@code SUPPORT_EMAIL}). {@link SupportContactService} uses each one only when the matching
 * {@code support.*} setting resolves empty, so the apps' Call/WhatsApp/Email buttons work without manual configuration
 * while an admin value still wins, field by field.
 * <p>
 * Each value must follow the same rule as the setting (E.164 phone/WhatsApp, a single plain email). An invalid value is
 * dropped with a startup warning (never echoing it) instead of stopping the service: the button simply stays hidden.
 *
 * @param defaultPhone    helpline number in E.164 form, or null
 * @param defaultWhatsapp WhatsApp number in E.164 form, or null
 * @param defaultEmail    support email address, or null
 */
@ConfigurationProperties(prefix = SupportContactConstants.PROPERTY_PREFIX)
public record SupportContactProperties(String defaultPhone, String defaultWhatsapp, String defaultEmail) {

    private static final Logger log = LoggerFactory.getLogger(SupportContactProperties.class);

    public SupportContactProperties {
        defaultPhone = valid(SupportContactConstants.DEFAULT_PHONE_PROPERTY, defaultPhone, SupportContactConstants.E164);
        defaultWhatsapp = valid(SupportContactConstants.DEFAULT_WHATSAPP_PROPERTY, defaultWhatsapp,
                SupportContactConstants.E164);
        defaultEmail = valid(SupportContactConstants.DEFAULT_EMAIL_PROPERTY, defaultEmail, SupportContactConstants.EMAIL);
    }

    private static String valid(String property, String value, Pattern format) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (!format.matcher(trimmed).matches()) {
            log.warn("Ignoring {}: the deployment value does not have the expected format ({}); the matching support "
                    + "button stays hidden until an admin sets the support setting", property, format.pattern());
            return null;
        }
        return trimmed;
    }
}
