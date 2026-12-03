package com.matrimonial.api.config;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * Backs both API error/validation message translation (en/hi/te/ta/kn/ml/or) and account-facing
 * async content (email, push) - see DomainEnums.Language and User.preferredLanguage for
 * the split between per-request (Accept-Language) and stored-preference locale resolution.
 */
@Configuration
public class I18nConfig {

    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("i18n/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(false);
        return source;
    }

    /**
     * Wires Bean Validation's {key}-style messages (e.g. @NotBlank(message = "{validation.x}"))
     * to the same bundles - Spring wraps this with a LocaleContextMessageInterpolator
     * automatically, so it resolves per the request's Accept-Language header.
     */
    @Bean
    public LocalValidatorFactoryBean validator(MessageSource messageSource) {
        LocalValidatorFactoryBean bean = new LocalValidatorFactoryBean();
        bean.setValidationMessageSource(messageSource);
        return bean;
    }
}
