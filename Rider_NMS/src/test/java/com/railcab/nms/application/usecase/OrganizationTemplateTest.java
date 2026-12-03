package com.railcab.nms.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.nms.application.dto.OrganizationProfile;
import com.railcab.nms.application.security.NmsPrincipal;
import com.railcab.nms.application.usecase.support.OrganizationVariables;
import com.railcab.nms.domain.model.NotificationChannel;
import com.railcab.nms.domain.model.NotificationTemplate;
import com.railcab.nms.domain.repository.ITemplateRepository;
import com.railcab.nms.infrastructure.config.NmsProperties;
import com.railcab.nms.shared.NmsNotFoundException;

class OrganizationTemplateTest {

    private ITemplateRepository repository;
    private TemplateService service;

    @BeforeEach
    void setUp() {
        repository = mock(ITemplateRepository.class);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        NmsProperties props = new NmsProperties();
        props.getCache().setEnabled(false);
        service = new TemplateService(repository, props, new com.railcab.nms.infrastructure.cache.CaffeineTemplateLookupCache(props, com.github.benmanes.caffeine.cache.Ticker.systemTicker(), null));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void callerOf(String tenantId, boolean internal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new NmsPrincipal(internal ? "internal-service" : "u-1", tenantId, internal), null, List.of()));
    }

    private NotificationTemplate template(String id, String tenantId) {
        NotificationTemplate t = new NotificationTemplate();
        t.setId(id);
        t.setEvent("OTP_SENT");
        t.setChannel(NotificationChannel.SMS);
        t.setName("OTP");
        t.setBody("Ym9keQ==");
        t.setTenantId(tenantId);
        return t;
    }

    @Test
    void anOrganizationUsesItsOwnTemplateWhenItHasOne() {
        NotificationTemplate own = template("own", "acme");
        when(repository.findOrganizationTemplate("OTP_SENT", NotificationChannel.SMS, "acme")).thenReturn(Optional.of(own));

        assertThat(service.findForTenant("otp_sent", NotificationChannel.SMS, "acme")).containsSame(own);
    }

    @Test
    void anOrganizationWithoutItsOwnTemplateGetsTheSharedOne() {
        NotificationTemplate shared = template("shared", null);
        when(repository.findOrganizationTemplate(any(), any(), any())).thenReturn(Optional.empty());
        when(repository.findByEventAndChannelAndActiveTrue("OTP_SENT", NotificationChannel.SMS)).thenReturn(Optional.of(shared));

        assertThat(service.findForTenant("OTP_SENT", NotificationChannel.SMS, "acme")).containsSame(shared);
        assertThat(service.findForTenant("OTP_SENT", NotificationChannel.SMS, null)).containsSame(shared);
        verify(repository, never()).findOrganizationTemplate("OTP_SENT", NotificationChannel.SMS, null);
    }

    @Test
    void aPersonCreatesATemplateOnlyForTheirOwnOrganization() {
        callerOf("acme", false);
        NotificationTemplate request = template(null, "acme");

        assertThat(service.create(request).getTenantId()).isEqualTo("acme");

        assertThatThrownBy(() -> service.create(template(null, "globex"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aTemplateWithNoOrganizationIsShared() {
        callerOf("acme", false);

        assertThat(service.create(template(null, null)).getTenantId()).isNull();
    }

    @Test
    void anOrganizationCannotCreateASecondTemplateForTheSameEventAndChannel() {
        callerOf("acme", false);
        when(repository.existsOrganizationTemplate("OTP_SENT", NotificationChannel.SMS, "acme")).thenReturn(true);

        assertThatThrownBy(() -> service.create(template(null, "acme"))).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void anotherOrganizationsTemplateIsInvisibleAndCannotBeChangedOrRemoved() {
        callerOf("acme", false);
        NotificationTemplate theirs = template("t1", "globex");
        when(repository.findById("t1")).thenReturn(Optional.of(theirs));

        assertThat(service.findById("t1")).isEmpty();
        assertThatThrownBy(() -> service.update("t1", template("t1", "globex"))).isInstanceOf(NmsNotFoundException.class);
        service.delete("t1");
        verify(repository, never()).save(any());
    }

    @Test
    void anUpdateNeverMovesATemplateToAnotherOrganization() {
        callerOf("acme", false);
        NotificationTemplate own = template("t1", "acme");
        when(repository.findById("t1")).thenReturn(Optional.of(own));

        assertThat(service.update("t1", template("t1", "globex")).getTenantId()).isEqualTo("acme");
    }

    @Test
    void messagesCarryTheSendingOrganizationsName() {
        OrganizationVariables variables = new OrganizationVariables(
                id -> "acme".equals(id) ? Optional.of(new OrganizationProfile("Acme Corp", "ACME", "help@acme.com", null)) : Optional.empty(),
                "RealBoom");

        Map<String, String> merged = variables.merge("acme", Map.of("otp", "123456", "organizationName", "Override"));

        assertThat(merged).containsEntry("otp", "123456").containsEntry("organizationCode", "ACME")
                .containsEntry("organizationSupportEmail", "help@acme.com").containsEntry("organizationSupportPhone", "")
                .as("a value the caller sends wins").containsEntry("organizationName", "Override");
        assertThat(variables.merge("acme", null)).containsEntry("organizationName", "Acme Corp");
    }

    @Test
    void withNoOrganizationOrNoAnswerTheMessageUsesThePlatformName() {
        OrganizationVariables variables = new OrganizationVariables(id -> Optional.empty(), "RealBoom");

        assertThat(variables.merge(null, null)).containsEntry("organizationName", "RealBoom");
        assertThat(variables.merge("unknown", Map.of())).containsEntry("organizationName", "RealBoom");
    }
}
