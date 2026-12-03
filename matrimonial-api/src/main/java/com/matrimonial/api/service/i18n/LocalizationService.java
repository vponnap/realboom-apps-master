package com.matrimonial.api.service.i18n;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Resolves translated text for async, recipient-triggered content (push notifications) -
 * driven by the target user's stored User.preferredLanguage, not the Accept-Language header
 * of whoever's request triggered the send (often a different person - e.g. Person A's
 * action pushes a notification to Person B).
 */
@Service
@RequiredArgsConstructor
public class LocalizationService {

    private final UserRepository userRepository;
    private final MessageSource messageSource;

    public String message(String userId, String key, Object... args) {
        Locale locale = resolveUserLocale(userId);
        return messageSource.getMessage(key, args, key, locale);
    }

    private Locale resolveUserLocale(String userId) {
        DomainEnums.Language language = userRepository.findById(userId)
                .map(User::getPreferredLanguage)
                .orElse(DomainEnums.Language.EN);
        return toLocale(language);
    }

    private Locale toLocale(DomainEnums.Language language) {
        return switch (language) {
            case HI -> Locale.forLanguageTag("hi");
            case TE -> Locale.forLanguageTag("te");
            case TA -> Locale.forLanguageTag("ta");
            case KN -> Locale.forLanguageTag("kn");
            case ML -> Locale.forLanguageTag("ml");
            case OR -> Locale.forLanguageTag("or");
            case EN -> Locale.ENGLISH;
        };
    }
}
