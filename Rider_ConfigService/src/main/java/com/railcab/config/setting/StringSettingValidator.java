package com.railcab.config.setting;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.railcab.config.common.ConfigException;
import com.railcab.config.support.SupportContactConstants;

/**
 * Content rules of the STRING settings that carry a contact or an address, applied when a value is set (and to the
 * catalog default). Empty always passes (it means "not set": the apps hide the button, share links are off).
 * <ul>
 * <li>phone keys ({@link StringSettingConstants#PHONE_KEYS}): E.164, e.g. {@code +919876543210};</li>
 * <li>email keys: a single plain address;</li>
 * <li>URL keys: an absolute {@code http(s)://host[/path]} address without query or fragment.</li>
 * </ul>
 * Other keys pass. Messages state what is expected and never echo the value.
 */
@Component
public class StringSettingValidator {

    /**
     * @throws ConfigException 400 naming the expected format
     */
    public void validate(String key, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        if (StringSettingConstants.PHONE_KEYS.contains(key)) {
            if (!SupportContactConstants.E164.matcher(value).matches()) {
                throw new ConfigException("Setting " + key
                        + " must be a phone number in international format: + and country code, digits only, e.g. +919876543210");
            }
        } else if (StringSettingConstants.EMAIL_KEYS.contains(key)) {
            if (!SupportContactConstants.EMAIL.matcher(value).matches()) {
                throw new ConfigException("Setting " + key + " must be a single email address such as support@example.com");
            }
        } else if (StringSettingConstants.URL_KEYS.contains(key) && !isWebAddress(value)) {
            throw new ConfigException("Setting " + key
                    + " must be an http(s) address without query or fragment, e.g. https://track.example.com");
        }
    }

    private static boolean isWebAddress(String value) {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return (scheme.equals("https") || scheme.equals("http")) && uri.getHost() != null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null && uri.getRawUserInfo() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
