package com.railcab.reports.notification.websocket;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.railcab.reports.security.ReportsPrincipal;

/**
 * Guards the STOMP channel. The original service validated a bearer token carried in the STOMP CONNECT frame and let
 * unauthenticated clients in as "guest-*" users. Authentication is now the gateway's: the HTTP handshake of
 * {@code /api/v1/reports/ws-notifications} passes {@code GatewayAuthFilter}, and Spring binds that authenticated user to
 * the WebSocket session. This interceptor therefore
 * <ul>
 *   <li>rejects CONNECT without a gateway-authenticated user that has an organization (no guests);</li>
 *   <li>allows SUBSCRIBE only to the user's own queues and to the notification topic of the user's own organization
 *       ({@code /topic/notifications/<tenantId>}), so one organization never receives another's broadcasts.</li>
 * </ul>
 */
@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    /** Prefix of the per-organization broadcast topic. */
    public static final String TENANT_TOPIC_PREFIX = "/topic/notifications/";
    private static final String USER_QUEUE_PREFIX = "/user/queue/";

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            ReportsPrincipal user = principalOf(accessor.getUser());
            if (user == null || !user.hasTenant()) {
                throw new MessageDeliveryException("Unauthorized websocket connection");
            }
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            ReportsPrincipal user = principalOf(accessor.getUser());
            String destination = accessor.getDestination();
            if (user == null || !user.hasTenant() || !subscriptionAllowed(user, destination)) {
                throw new MessageDeliveryException("Subscription not allowed");
            }
        }
        return message;
    }

    static boolean subscriptionAllowed(ReportsPrincipal user, String destination) {
        if (destination == null) {
            return false;
        }
        return destination.startsWith(USER_QUEUE_PREFIX)
                || destination.equals(TENANT_TOPIC_PREFIX + user.tenantId());
    }

    /** The reports principal behind a STOMP user, or null when the session has no gateway-authenticated user. */
    public static ReportsPrincipal principalOf(Principal principal) {
        if (principal instanceof ReportsPrincipal reportsPrincipal) {
            return reportsPrincipal;
        }
        if (principal instanceof Authentication authentication
                && authentication.getPrincipal() instanceof ReportsPrincipal reportsPrincipal) {
            return reportsPrincipal;
        }
        return null;
    }
}
