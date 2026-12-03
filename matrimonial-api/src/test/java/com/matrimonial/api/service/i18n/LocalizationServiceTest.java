package com.matrimonial.api.service.i18n;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalizationServiceTest {

    @Mock
    private UserRepository userRepository;

    private LocalizationService localizationService;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        localizationService = new LocalizationService(userRepository, messageSource);
    }

    @Test
    void resolvesMessageInUserPreferredLanguage() {
        User user = User.builder().id("user-1").preferredLanguage(DomainEnums.Language.HI).build();
        when(userRepository.findById("user-1")).thenReturn(Optional.of(user));

        String message = localizationService.message("user-1", "push.newInterest.title");

        assertThat(message).isEqualTo("नया इंटरेस्ट प्राप्त हुआ");
    }

    @Test
    void interpolatesArgsIntoTranslatedMessage() {
        User user = User.builder().id("user-1").preferredLanguage(DomainEnums.Language.TE).build();
        when(userRepository.findById("user-1")).thenReturn(Optional.of(user));

        String message = localizationService.message("user-1", "push.newInterest.body", "Priya");

        assertThat(message).isEqualTo("Priya మీపై ఆసక్తి చూపుతున్నారు");
    }

    @Test
    void defaultsToEnglishWhenUserNotFound() {
        when(userRepository.findById("user-1")).thenReturn(Optional.empty());

        String message = localizationService.message("user-1", "push.newInterest.title");

        assertThat(message).isEqualTo("New interest received");
    }
}
