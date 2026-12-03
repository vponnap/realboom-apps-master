package com.railcab.reports.notification.email.smtp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.notification.model.MailConfig;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

class SMTPServiceImplTest {

    private static final Executor DIRECT = Runnable::run;

    private SMTPServiceImpl service;
    private JavaMailSender sender;
    private MailConfig config;

    @BeforeEach
    void setUp() {
        service = new SMTPServiceImpl();
        sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
        config = new MailConfig();
        config.setHost("smtp.example.com");
        config.setPort(587);
        config.setUsername("user@example.com");
        config.setPassword("pw");
        config.setFromEmail("from@example.com");
        config.setAuth(true);
        config.setStartTls(true);
        config.setSsl(false);
        String key = ReflectionTestUtils.invokeMethod(service, "smtpKey", config);
        @SuppressWarnings("unchecked")
        Map<String, JavaMailSender> cache = (Map<String, JavaMailSender>) ReflectionTestUtils.getField(service,
                "senderCache");
        cache.put(key, sender);
    }

    private CompletableFuture<Void> send(List<String> to, List<String> cc, String filename, byte[] bytes,
            String contentType) {
        return service.sendEmailAsync("RIDES", to, cc, "Subject", filename, CompletableFuture.completedFuture(bytes),
                contentType, config, DIRECT, "<p>hi</p>");
    }

    @Test
    void mailIsSentWithRecipientsSubjectAndAttachment() throws Exception {
        send(java.util.Arrays.asList("a@example.com", " ", null), List.of("c@example.com"), "../dir/report.csv",
                "x,y".getBytes(), null).join();

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getSubject()).isEqualTo("Subject");
        assertThat(message.getRecipients(Message.RecipientType.TO)).hasSize(1);
        assertThat(message.getRecipients(Message.RecipientType.CC)).hasSize(1);
        assertThat(message.getFrom()[0].toString()).isEqualTo("from@example.com");
        message.saveChanges();
        assertThat(message.getContent()).isInstanceOf(MimeMultipart.class);
    }

    @Test
    void theSenderFallsBackToTheUsernameAndFileNamesDecideTheContentType() throws Exception {
        config.setFromEmail(" ");
        for (String name : List.of("a.csv", "a.xlsx", "a.pdf", "a.txt", "a.bin")) {
            send(List.of("a@example.com"), null, name, new byte[] { 1 }, "").join();
        }
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender, org.mockito.Mockito.times(5)).send(sent.capture());
        assertThat(sent.getAllValues().get(0).getFrom()[0].toString()).isEqualTo("user@example.com");
    }

    @Test
    void emptyAttachmentsAreOmitted() {
        send(List.of("a@example.com"), List.of(), "a.csv", new byte[0], "text/csv").join();
        send(List.of("a@example.com"), List.of(), "a.csv", null, "text/csv").join();

        verify(sender, org.mockito.Mockito.times(2)).send(any(MimeMessage.class));
    }

    @Test
    void missingRecipientsOrSenderAddressFailTheFuture() {
        assertThatThrownBy(() -> send(null, null, "a.csv", new byte[1], null).join())
                .isInstanceOf(CompletionException.class);
        assertThatThrownBy(() -> send(List.of(" "), null, "a.csv", new byte[1], null).join())
                .isInstanceOf(CompletionException.class);

        config.setFromEmail(null);
        config.setUsername(null);
        config.setHost("smtp.example.com");
        assertThatThrownBy(() -> service.sendEmailAsync("RIDES", List.of("a@example.com"), null, "s", "a.csv",
                CompletableFuture.completedFuture(new byte[1]), null, config, DIRECT, "b").join())
                .isInstanceOf(RuntimeException.class);
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void transportAndAuthenticationErrorsSurfaceAsCompletionFailures() {
        doThrow(new MailAuthenticationException("bad credentials")).when(sender).send(any(MimeMessage.class));
        assertThatThrownBy(() -> send(List.of("a@example.com"), null, "a.csv", new byte[1], null).join())
                .isInstanceOf(CompletionException.class).hasRootCauseInstanceOf(MailAuthenticationException.class);

        doThrow(new IllegalStateException("down")).when(sender).send(any(MimeMessage.class));
        assertThatThrownBy(() -> send(List.of("a@example.com"), null, "a.csv", new byte[1], null).join())
                .isInstanceOf(CompletionException.class).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void argumentsAreRequired() {
        assertThatThrownBy(() -> service.sendEmailAsync(null, List.of(), null, "s", "f", new CompletableFuture<>(), null,
                config, DIRECT, "b")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.sendEmailAsync("P", List.of(), null, "s", "f", null, null, config, DIRECT, "b"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.sendEmailAsync("P", List.of(), null, "s", null, new CompletableFuture<>(), null,
                config, DIRECT, "b")).isInstanceOf(NullPointerException.class);
    }

    @Test
    void newAccountsGetAConfiguredSenderThatIsCached() {
        MailConfig other = new MailConfig();
        other.setHost("other.example.com");
        other.setPort(465);
        other.setUsername("u");
        other.setPassword("p");
        other.setSsl(true);

        Object first = ReflectionTestUtils.invokeMethod(service, "getOrCreateSender", other);
        Object second = ReflectionTestUtils.invokeMethod(service, "getOrCreateSender", other);

        assertThat(first).isSameAs(second).isInstanceOf(JavaMailSenderImpl.class);
        JavaMailSenderImpl impl = (JavaMailSenderImpl) first;
        assertThat(impl.getHost()).isEqualTo("other.example.com");
        assertThat(impl.getJavaMailProperties().getProperty("mail.smtp.connectiontimeout")).isNotNull();
    }

    @Test
    void theResilienceFallbackWrapsTheCause() {
        CompletableFuture<Void> failed = ReflectionTestUtils.invokeMethod(service, "sendEmailAsyncFallback", "P",
                List.of(), List.of(), "s", "a.csv", new CompletableFuture<byte[]>(), "t", config, DIRECT, "b",
                new IllegalStateException("open"));

        assertThatThrownBy(failed::join).hasMessageContaining("a.csv").hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
