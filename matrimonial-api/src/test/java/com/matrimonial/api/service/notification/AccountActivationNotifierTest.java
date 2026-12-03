package com.matrimonial.api.service.notification;

import com.matrimonial.api.service.identity.IssuedCredentials;
import com.matrimonial.api.service.identity.UamProvisioningClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The activation email: a new account's password goes in once, a returning person is told how to sign in. */
class AccountActivationNotifierTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-10-16T08:00:00Z"), ZoneOffset.UTC);
    private final NmsClient nms = mock(NmsClient.class);
    private final IssuedCredentials issued = new IssuedCredentials(clock);
    private final UamProvisioningClient uam = mock(UamProvisioningClient.class);
    private final AccountActivationNotifier notifier = new AccountActivationNotifier(nms, issued, uam);

    private NmsClient.Message sent() {
        ArgumentCaptor<NmsClient.Message> message = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms).send(message.capture());
        return message.getValue();
    }

    @Test
    void aNewAccountGetsItsEmailAndOneTimePasswordInTheMessage() {
        issued.remember("cust-1", "asha@example.com", "Temp#1234");
        notifier.notifyActivated("cust-1", "Asha", "asha@example.com");
        NmsClient.Message message = sent();
        assertThat(message.event()).isEqualTo("MATRIMONY_ACCOUNT_ACTIVATED");
        assertThat(message.channels()).containsExactly("EMAIL");
        assertThat(message.toEmail()).isEqualTo("asha@example.com");
        assertThat(message.variables().get("customerName")).isEqualTo("Asha");
        assertThat(message.variables().get("signInDetails")).contains("asha@example.com").contains("Temp#1234");
    }

    @Test
    void thePasswordIsHandedOutOnlyOnce() {
        issued.remember("cust-1", "asha@example.com", "Temp#1234");
        assertThat(issued.take("cust-1")).isPresent();
        assertThat(issued.take("cust-1")).isEmpty();
    }

    @Test
    void aPersonWithNothingHeldIsToldHowToSignInWithoutAPassword() {
        notifier.notifyActivated("cust-2", "Bala", "bala@example.com");
        assertThat(sent().variables().get("signInDetails")).doesNotContain("temporary password").contains("one-time code");
    }

    @Test
    void noEmailAddressMeansNothingIsSent() {
        notifier.notifyActivated("cust-3", "Chitra", " ");
        verify(nms, never()).send(any());
    }

    @Test
    void aHeldPasswordExpires() {
        MutableClock mutable = new MutableClock(Instant.parse("2026-10-16T08:00:00Z"));
        IssuedCredentials store = new IssuedCredentials(mutable);
        store.remember("cust-9", "x@example.com", "Temp#9999");
        mutable.now = mutable.now.plus(Duration.ofHours(25));
        assertThat(store.take("cust-9")).isEmpty();
    }

    /** A clock the test can move. */
    private static final class MutableClock extends Clock {
        Instant now;
        MutableClock(Instant now) {
            this.now = now;
        }
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }
        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void theNotificationNeverShowsThePasswordWhenPrinted() {
        assertThat(new IssuedCredentials.Issued("a@example.com", "Secret#1").toString()).doesNotContain("Secret#1");
    }

    @Test
    void aCustomerWhoSignedUpWithACodeGetsATemporaryPasswordFromUam() {
        when(uam.issueTemporaryPassword("cust-4")).thenReturn(java.util.Optional.of("Issued#5678"));

        notifier.notifyActivated("cust-4", "Dev", "dev@example.com");

        assertThat(sent().variables().get("signInDetails")).contains("dev@example.com").contains("Issued#5678");
    }

    @Test
    void anAccountThatAlreadyHasAPasswordIsToldToUseIt() {
        when(uam.issueTemporaryPassword("cust-5")).thenReturn(java.util.Optional.empty());

        notifier.notifyActivated("cust-5", "Esha", "esha@example.com");

        assertThat(sent().variables().get("signInDetails")).doesNotContain("temporary password").contains("one-time code");
    }

    @Test
    void whenUamCannotBeReachedActivationStillSendsTheEmail() {
        when(uam.issueTemporaryPassword("cust-6")).thenThrow(new IllegalStateException("down"));

        notifier.notifyActivated("cust-6", "Farid", "farid@example.com");

        assertThat(sent().variables().get("signInDetails")).doesNotContain("temporary password").contains("one-time code");
    }

    @Test
    void uamIsNotAskedWhenTheCredentialsWereRememberedAtCreation() {
        issued.remember("cust-7", "gita@example.com", "Held#1234");

        notifier.notifyActivated("cust-7", "Gita", "gita@example.com");

        verify(uam, never()).issueTemporaryPassword(any());
        assertThat(sent().variables().get("signInDetails")).contains("Held#1234");
    }
}
