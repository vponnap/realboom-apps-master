package com.railcab.config.support;

import java.util.Map;

import org.springframework.stereotype.Service;

import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.SettingResolver.ResolvedValue;

/**
 * The support contacts of the caller's organization. They are the {@code support.*} catalog settings resolved like any
 * setting ({@link SettingResolver}): the organization's own value wins, else the shared value, else the catalog default
 * (empty), else the deployment default ({@link SupportContactProperties}, env {@code SUPPORT_PHONE} /
 * {@code SUPPORT_WHATSAPP} / {@code SUPPORT_EMAIL}), field by field. The organization is the caller's verified token's
 * ({@code TenantAccess}); an anonymous caller gets the shared values. A value still empty comes back as null so the apps
 * can hide that button.
 */
@Service
public class SupportContactService {

    /** What the apps show: each field null when not set. */
    public record SupportContacts(String supportPhone, String supportEmail, String supportWhatsapp) {
    }

    private final SettingResolver resolver;
    private final SupportContactProperties defaults;

    public SupportContactService(SettingResolver resolver, SupportContactProperties defaults) {
        this.resolver = resolver;
        this.defaults = defaults;
    }

    public SupportContacts current() {
        Map<String, ResolvedValue> values = resolver.resolve(null, SupportContactConstants.KEYS).values();
        return new SupportContacts(
                value(values, SupportContactConstants.PHONE_KEY, defaults.defaultPhone()),
                value(values, SupportContactConstants.EMAIL_KEY, defaults.defaultEmail()),
                value(values, SupportContactConstants.WHATSAPP_KEY, defaults.defaultWhatsapp()));
    }

    private static String value(Map<String, ResolvedValue> values, String key, String fallback) {
        ResolvedValue v = values.get(key);
        return v == null || v.value() == null || v.value().isBlank() ? fallback : v.value();
    }
}
