package com.railcab.train.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * Asks IRCTC's profile service whether an IRCTC login is registered, verified and enabled. The base
 * URL comes from configuration (never hard-coded).
 */
@Component
public class IrctcUserStatusChecker {
    private static final Logger log = LoggerFactory.getLogger(IrctcUserStatusChecker.class);

    private final IrctcClient irctc;

    /**
     * Creates the checker.
     *
     * @param irctc IRCTC transport
     */
    public IrctcUserStatusChecker(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * Outcome of a status check.
     *
     * @param ok             IRCTC answered with a usable body
     * @param valid          verified and enabled
     * @param verified       account verified
     * @param enabled        account enabled
     * @param mobileVerified mobile verified
     * @param emailVerified  e-mail verified
     * @param raw            IRCTC's raw answer, null when unreachable
     */
    public record IrctcUserStatus(boolean ok, boolean valid, boolean verified, boolean enabled,
                                  boolean mobileVerified, boolean emailVerified, JsonNode raw) {

        /** Result used when IRCTC could not be reached or answered unusably. */
        public static IrctcUserStatus unreachable() {
            return new IrctcUserStatus(false, false, false, false, false, false, null);
        }
    }

    /**
     * Checks an IRCTC login.
     *
     * @param irctcUserId the IRCTC login
     * @return the status; {@link IrctcUserStatus#ok()} is false when IRCTC was unreachable
     */
    public IrctcUserStatus check(String irctcUserId) {
        String url = irctc.properties().profileBaseUrl() + IrctcAccountConstants.PATH_USER_STATUS
                + UriUtils.encodePathSegment(irctcUserId, StandardCharsets.UTF_8);
        IrctcResult result = irctc.getResult(url, null, IrctcAccountConstants.IRCTC_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            log.warn("[irctc-status] user {} status check failed: {}", IrctcLoginMasker.mask(irctcUserId), result.kind());
            return IrctcUserStatus.unreachable();
        }
        JsonNode data = result.body();
        String statusField = data.hasNonNull("status") ? data.get("status").asText() : "";
        String[] parts = statusField.split("#");
        boolean verified = false;
        boolean enabled = false;
        boolean mobileVerified = false;
        boolean emailVerified = false;
        if (parts.length == 4) {
            verified = "1".equals(parts[0]);
            enabled = "1".equals(parts[1]);
            mobileVerified = "1".equals(parts[2]);
            emailVerified = "1".equals(parts[3]);
        }
        return new IrctcUserStatus(true, verified && enabled, verified, enabled, mobileVerified, emailVerified, data);
    }
}
