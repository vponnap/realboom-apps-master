package com.rider.workflowservice.changerequest;

import com.rider.workflowservice.exception.WorkflowException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Decides which callback addresses a change request may name. It must be an absolute http(s) URL with a host and no
 * user info. When {@code workflow.change-requests.callback-allowed-hosts} (comma separated host names; an entry
 * {@code *.example.com} also matches every sub-domain) is not empty, the host must be listed; empty allows any host.
 */
@Component
public class CallbackUrlPolicy {

    private final List<String> allowedHosts;

    public CallbackUrlPolicy(@Value("${workflow.change-requests.callback-allowed-hosts:}") String allowedHosts) {
        this.allowedHosts = allowedHosts == null ? List.of() : Arrays.stream(allowedHosts.split(","))
                .map(h -> h.trim().toLowerCase(Locale.ROOT)).filter(h -> !h.isEmpty()).toList();
    }

    /**
     * Checks {@code callbackUrl}.
     *
     * @param callbackUrl the address the maker named
     * @throws WorkflowException (HTTP 400) with the reason when it is not acceptable
     */
    public void validate(String callbackUrl) {
        URI uri;
        try {
            uri = new URI(callbackUrl == null ? "" : callbackUrl.trim());
        } catch (java.net.URISyntaxException e) {
            throw new WorkflowException("callbackUrl is not a valid URL.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new WorkflowException("callbackUrl must be an http or https URL.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new WorkflowException("callbackUrl must name a host.");
        }
        if (uri.getUserInfo() != null) {
            throw new WorkflowException("callbackUrl must not contain a user name or password.");
        }
        if (!allowedHosts.isEmpty() && !isAllowed(host.toLowerCase(Locale.ROOT))) {
            throw new WorkflowException("callbackUrl host '" + host + "' is not an allowed callback host.");
        }
    }

    private boolean isAllowed(String host) {
        for (String entry : allowedHosts) {
            if (entry.equals(host) || (entry.startsWith("*.") && host.endsWith(entry.substring(1)))) {
                return true;
            }
        }
        return false;
    }
}
