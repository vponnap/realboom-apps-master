package com.matrimonial.api.service.notification;

import com.matrimonial.api.service.identity.IssuedCredentials;
import com.matrimonial.api.service.identity.UamProvisioningClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Emails a customer their sign-in details once their account is activated (after the fee was collected by an agent or
 * confirmed by Ops). A customer UAM just created for them gets their email and the one-time password; a person who
 * already had an account is told how to sign in with what they have. Best effort: it goes through Rider_NMS, which logs
 * every attempt, and a failure never undoes the activation.
 */
@Component
public class AccountActivationNotifier {

    private static final Logger log = LoggerFactory.getLogger(AccountActivationNotifier.class);

    private final NmsClient nms;
    private final IssuedCredentials issuedCredentials;
    private final UamProvisioningClient uam;

    public AccountActivationNotifier(NmsClient nms, IssuedCredentials issuedCredentials, UamProvisioningClient uam) {
        this.nms = nms;
        this.issuedCredentials = issuedCredentials;
        this.uam = uam;
    }

    /** Sends the activation email with the customer's sign-in details; does nothing when there is no email address. */
    public void notifyActivated(String userId, String customerName, String email) {
        notifyActivated(userId, customerName, email, null);
    }

    /**
     * As {@link #notifyActivated(String, String, String)}, and when the customer's mobile number is known also texts them that the
     * account is active and that the sign-in details are in their email. The text never carries the password: SMS is not a safe
     * place for it. Nothing is sent when there is no email address, since the text points to the email.
     */
    public void notifyActivated(String userId, String customerName, String email, String phone) {
        if (email == null || email.isBlank()) {
            return;
        }
        String signInDetails = heldOrNewlyIssued(userId, email)
                .map(issued -> NotificationConstants.ACTIVATION_WITH_PASSWORD.formatted(issued.loginEmail() == null ? email : issued.loginEmail(), issued.temporaryPassword()))
                .orElse(NotificationConstants.ACTIVATION_WITHOUT_PASSWORD);
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("customerName", customerName == null ? "" : customerName);
        variables.put("signInDetails", signInDetails);
        boolean textToo = phone != null && !phone.isBlank();
        List<String> channels = textToo
                ? List.of(NotificationConstants.CHANNEL_EMAIL, NotificationConstants.CHANNEL_SMS)
                : List.of(NotificationConstants.CHANNEL_EMAIL);
        nms.send(new NmsClient.Message(NotificationConstants.EVENT_ACCOUNT_ACTIVATED, variables, List.of(userId), channels, userId, email, textToo ? phone : null));
    }

    /**
     * The credentials remembered when this service created the account, or, for a customer who signed up with a one-time code and has
     * no password, a temporary one UAM issues now. UAM leaves an account that already has a password alone, and a failed call only means
     * the message tells the customer to sign in with a one-time code instead: activation never fails because of it.
     */
    private java.util.Optional<IssuedCredentials.Issued> heldOrNewlyIssued(String userId, String email) {
        java.util.Optional<IssuedCredentials.Issued> held = issuedCredentials.take(userId);
        if (held.isPresent()) {
            return held;
        }
        try {
            return uam.issueTemporaryPassword(userId).map(password -> new IssuedCredentials.Issued(email, password));
        } catch (RuntimeException e) {
            log.warn("Could not get a temporary password for the activated account userId={}: {}", userId, e.getMessage());
            return java.util.Optional.empty();
        }
    }
}
