package com.railcab.wallet.config.security;

import com.railcab.wallet.config.WalletProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

import static com.railcab.wallet.config.security.SecurityConstants.MIN_SECRET_BYTES;

/** Validates (never issues) bearer tokens minted by Rider_UAM. Fails startup without a usable secret. */
@Service
public class JwtService {

    private final SecretKey key;

    public JwtService(WalletProperties properties) {
        String secret = properties.auth().jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("railcab.wallet.auth.jwt-secret must be set and at least 32 bytes long");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** @throws io.jsonwebtoken.JwtException if the token is expired, malformed or badly signed */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
