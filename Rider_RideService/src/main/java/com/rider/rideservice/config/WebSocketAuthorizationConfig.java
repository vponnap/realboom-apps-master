package com.rider.rideservice.config;

import com.rider.rideservice.chat.service.RideParticipantAccess;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.security.JwtService;
import com.rider.rideservice.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import java.util.List;
import java.util.Date;

@Configuration
@RequiredArgsConstructor
public class WebSocketAuthorizationConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtService jwt;
    private final RideRequestRepository rides;
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null || accessor.getCommand() == null) return message;
                if (accessor.getCommand() == StompCommand.CONNECT) {
                    String bearer = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
                    if (bearer == null || !bearer.startsWith(SecurityConstants.BEARER_PREFIX)) throw new AccessDeniedException("Authentication required");
                    var claims = jwt.validateAndExtract(bearer.substring(SecurityConstants.BEARER_PREFIX.length()));
                    if (claims.getSubject() == null || claims.getExpiration() == null) throw new AccessDeniedException("Invalid identity");
                    accessor.setUser(new UsernamePasswordAuthenticationToken(
                            new AuthPrincipal(claims.getSubject(), claims.get(SecurityConstants.ROLE_CLAIM, String.class)), null, List.of()));
                    accessor.getSessionAttributes().put(ConfigConstants.SESSION_TOKEN_EXPIRES_AT, claims.getExpiration());
                } else if (accessor.getCommand() == StompCommand.SUBSCRIBE || accessor.getCommand() == StompCommand.SEND) {
                    Date expires = (Date) accessor.getSessionAttributes().get(ConfigConstants.SESSION_TOKEN_EXPIRES_AT);
                    if (expires == null || !expires.after(new Date())) throw new AccessDeniedException("Authentication expired");
                    // All writes use authorized REST endpoints. Clients cannot publish broker frames.
                    if (accessor.getCommand() == StompCommand.SEND) throw new AccessDeniedException("Use REST to publish");
                    String destination = accessor.getDestination();
                    if (!(accessor.getUser() instanceof Authentication auth) || !(auth.getPrincipal() instanceof AuthPrincipal principal))
                        throw new AccessDeniedException("Authentication required");
                    authorizeSubscription(destination, principal);
                }
                return message;
            }
        });
    }

    private static final java.util.regex.Pattern DRIVER_OFFERS = java.util.regex.Pattern.compile(
            "/topic/drivers/([^/]+)/offers");
    private static final java.util.regex.Pattern RIDE_TOPIC = java.util.regex.Pattern.compile(
            "/topic/rides/([^/]+)(/(chat|call|location))?");

    /**
     * Authorizes a SUBSCRIBE: a driver's offer topic only to that same driver, a ride topic only to
     * the ride's participants. Anything else is refused. Package-visible for unit tests.
     */
    void authorizeSubscription(String destination, AuthPrincipal principal) {
        if (destination == null) throw new AccessDeniedException("Unknown subscription");
        var offers = DRIVER_OFFERS.matcher(destination);
        if (offers.matches()) {
            if (!principal.isDriver() || principal.userId() == null || !principal.userId().equals(offers.group(1)))
                throw new AccessDeniedException("Not your offer channel");
            return;
        }
        var ride = RIDE_TOPIC.matcher(destination);
        if (!ride.matches()) throw new AccessDeniedException("Unknown subscription");
        var entity = rides.findById(ride.group(1)).orElseThrow(() -> new AccessDeniedException("Ride unavailable"));
        RideParticipantAccess.resolveRole(entity, principal, true);
    }
}
