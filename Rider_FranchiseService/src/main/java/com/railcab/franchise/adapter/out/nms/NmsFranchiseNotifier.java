package com.railcab.franchise.adapter.out.nms;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;

/**
 * {@link FranchiseNotifier} through the notification service (NMS). Names and addresses of the applications are read from UAM
 * here, not by the caller. Mails are sent on a bounded executor, off the request thread; one that cannot be queued or
 * delivered is logged and dropped, never an error for the onboarding. Every message carries its origin (this service, the
 * event code, the user who triggered it, the franchise and the correlation id).
 */
@Component
class NmsFranchiseNotifier implements FranchiseNotifier {
    private static final Logger log = LoggerFactory.getLogger(NmsFranchiseNotifier.class);

    private final NmsClient nms;
    private final UamAccess uam;
    private final FranchiseSettings settings;
    private final Executor executor;

    NmsFranchiseNotifier(NmsClient nms, UamAccess uam, FranchiseSettings settings,
                         @Qualifier("franchiseNotificationExecutor") Executor executor) {
        this.nms = nms;
        this.uam = uam;
        this.settings = settings;
        this.executor = executor;
        // The sign-in page is the one link every welcome carries, so a missing or odd address is a start-up error, not an empty link.
        if (!isWebAddress(settings.portalUrl())) {
            throw new IllegalStateException("franchise.portal-url must be the https:// address of the sign-in page, for example https://ops.example.com");
        }
    }

    @Override
    public void welcome(FranchiseWelcome welcome) {
        if (!StringUtils.hasText(welcome.email())) {
            return;
        }
        Map<String, String> variables = new HashMap<>();
        variables.put(NmsConstants.VAR_PERSON_NAME, welcome.personName());
        variables.put(NmsConstants.VAR_ROLE_LABEL, welcome.owner() ? NmsConstants.ROLE_LABEL_OWNER : NmsConstants.ROLE_LABEL_AGENT);
        variables.put(NmsConstants.VAR_FRANCHISE_CODE, welcome.franchiseCode());
        variables.put(NmsConstants.VAR_APPLICATIONS, applicationList(welcome.applicationCodes()));
        variables.put(NmsConstants.VAR_PORTAL_URL, settings.portalUrl());
        variables.put(NmsConstants.VAR_SIGN_IN_DETAILS, signInDetails(welcome.email()));
        enqueue(request(NmsConstants.EVENT_FRANCHISE_WELCOME, variables, List.of(welcome.email()),
                StringUtils.hasText(welcome.phone()) ? welcome.phone() : null, welcome.tenantId(), welcome.triggeringUserId(),
                welcome.franchiseId()));
    }

    @Override
    public boolean moreAgentsRequested(MoreAgentsRequest request) {
        Optional<String> admin = uam.supportEmail(request.tenantId());
        if (admin.isEmpty()) {
            return false;
        }
        String application = uam.application(request.applicationCode()).map(ApplicationInfo::name).filter(StringUtils::hasText)
                .orElse(request.applicationCode());
        Map<String, String> variables = new HashMap<>();
        variables.put(NmsConstants.VAR_OWNER_NAME, request.ownerName());
        variables.put(NmsConstants.VAR_OWNER_EMAIL, request.ownerEmail());
        variables.put(NmsConstants.VAR_FRANCHISE_CODE, request.franchiseCode());
        variables.put(NmsConstants.VAR_APPLICATION_NAME, application);
        variables.put(NmsConstants.VAR_REQUESTED_AGENTS, String.valueOf(request.requestedAgents()));
        variables.put(NmsConstants.VAR_CURRENT_LIMIT, String.valueOf(request.currentLimit()));
        variables.put(NmsConstants.VAR_NOTE, request.note() == null ? "" : request.note());
        enqueue(request(NmsConstants.EVENT_FRANCHISE_AGENT_REQUEST, variables, List.of(admin.get()), null, request.tenantId(),
                request.triggeringUserId(), request.franchiseId()));
        return true;
    }

    private NmsNotification request(String event, Map<String, String> variables, List<String> to, String phone, String tenantId,
                                    String triggeringUserId, String franchiseId) {
        // One id per logical message, made here once: a retry of the same message carries it again and NMS drops the repeat.
        String messageId = NmsConstants.MESSAGE_ID_PREFIX + ":" + event + ":" + UUID.randomUUID();
        return new NmsNotification(messageId, new NmsNotification.Request(event, variables, to, phone, null, null,
                NmsConstants.SOURCE_SERVICE, event, tenantId, triggeringUserId, NmsConstants.ENTITY_TYPE_FRANCHISE, franchiseId,
                MDC.get(NmsConstants.CORRELATION_MDC_KEY)));
    }

    private void enqueue(NmsNotification notification) {
        try {
            executor.execute(() -> nms.send(notification));
        } catch (RejectedExecutionException e) {
            log.warn("Franchise message dropped, the mail queue is full: event={}, franchise={}", notification.requestObject().event(),
                    notification.requestObject().entityId());
        }
    }

    /**
     * The applications the person was given, as one line of HTML: each name links to the application's page when it has an
     * http(s) address. Names and addresses come from UAM and are escaped, so nothing in them is markup. An application UAM
     * cannot describe right now is listed by its code.
     */
    private String applicationList(List<String> codes) {
        return String.join(", ", codes.stream().map(code -> {
            Optional<ApplicationInfo> found = lookup(code);
            String name = HtmlUtils.htmlEscape(found.map(ApplicationInfo::name).filter(StringUtils::hasText).orElse(code));
            // The landing page when it is a web address, else the base address: an unsafe or missing one never becomes a link.
            String address = found.map(app -> Stream.of(app.landingPage(), app.baseUrl()).filter(StringUtils::hasText)
                    .map(String::trim).filter(NmsFranchiseNotifier::isWebAddress).findFirst().orElse("")).orElse("");
            return address.isEmpty() ? name : "<a href=\"" + HtmlUtils.htmlEscape(address) + "\">" + name + "</a>";
        }).toList());
    }

    private Optional<ApplicationInfo> lookup(String code) {
        try {
            return uam.application(code);
        } catch (RuntimeException e) {
            log.warn("Application {} could not be described for a welcome message: {}", code, e.getMessage());
            return Optional.empty();
        }
    }

    /** Only http and https addresses are made into links: never javascript: or anything else. */
    static boolean isWebAddress(String value) {
        String lower = value == null ? "" : value.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    /**
     * How to sign in, as one ready sentence. No password is ever sent: a franchise login has none anyone has seen, so the
     * person confirms with a one-time code sent to the same email, or sets their own through "Forgot password".
     */
    private static String signInDetails(String email) {
        return "Your username is " + HtmlUtils.htmlEscape(email) + ". Open the sign-in page and sign in with it: a one-time code is sent to this email to confirm it is you. "
                + "You can also choose \"Forgot password\" there to set a password of your own. You will see only the applications listed above.";
    }
}
