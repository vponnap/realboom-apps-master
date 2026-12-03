package com.rider.customerservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

import com.railcab.phone.PhoneNumbers;
import com.rider.customerservice.shared.constants.HttpHeaderConstants;

/**
 * Minimal JWT bearer-token validation. This service only ever validates tokens issued
 * elsewhere in the platform (Ride/Auth) — it does not log users in — so no
 * token-generation endpoint is exposed here, only the validation machinery the
 * security filter needs to authenticate incoming requests.
 */
@Service
public class JwtService {

    private final SecretKey key;

    public JwtService(JwtProperties props) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
    }

    public Claims validateAndExtract(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUserId(String token) {
        return validateAndExtract(token).getSubject();
    }

    public String extractRole(String token) {
        return validateAndExtract(token).get("role", String.class);
    }

    /** The organization of the session (the {@code tenantId} claim), or null when the token carries none. */
    public String extractTenantId(String token) {
        return validateAndExtract(token).get("tenantId", String.class);
    }

    /** A username that is only digits (optionally with a leading plus): customers log in by phone, so it is often a number. */
    private static final Pattern PHONE_SHAPED = Pattern.compile("^\\+?\\d{7,15}$");

    /**
     * The account details Rider_UAM embeds in the tokens it issues ("fullName", "email",
     * "username"), read from an {@code Authorization: Bearer ...} header. Lets a customer with a
     * login but no profile row yet have one built without any network call. Empty when the header
     * is missing/invalid or the token carries nothing usable. The phone comes from the username
     * only when that looks like a mobile number; UAM is asked for the real one separately.
     */
    public Optional<com.rider.customerservice.client.UamServiceClient.UamAccount> accountFromAuthorization(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.regionMatches(true, 0, HttpHeaderConstants.BEARER_PREFIX, 0,
                HttpHeaderConstants.BEARER_PREFIX.length())) {
            return Optional.empty();
        }
        try {
            Claims claims = validateAndExtract(authorizationHeader.substring(HttpHeaderConstants.BEARER_PREFIX.length()).trim());
            String username = blankToNull(claims.get("username", String.class));
            String name = blankToNull(claims.get("fullName", String.class));
            String email = blankToNull(claims.get("email", String.class));
            String phone = phoneFromUsername(username);
            if (name == null) {
                name = username != null && phone == null ? username : null;
            }
            if (name == null && email == null && phone == null) {
                return Optional.empty();
            }
            return Optional.of(new com.rider.customerservice.client.UamServiceClient.UamAccount(name, email, phone));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** The username as an E.164 phone number when it is phone-shaped and valid (a bare number is read as Indian), else null. */
    static String phoneFromUsername(String username) {
        if (username == null || !PHONE_SHAPED.matcher(username).matches()) {
            return null;
        }
        return PhoneNumbers.toE164(username).orElse(null);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public boolean isValid(String token) {
        try {
            validateAndExtract(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
