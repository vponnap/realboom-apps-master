package com.matrimonial.api.service.identity;

import com.matrimonial.api.config.UamAuthProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Only tokens issued by UAM that list this application are accepted. */
class UamTokenVerifierTest {
    private static final String SECRET = "uam-signing-secret-uam-signing-secret-0123456789";
    /** The default application code: this app's catalogue code in UAM. */
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private UamUserMirror mirror;
    private UamTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        mirror = mock(UamUserMirror.class);
        when(mirror.ensureUser(any())).thenReturn(true);
        verifier = new UamTokenVerifier(properties(SECRET), mirror);
    }

    private static UamAuthProperties properties(String secret) {
        UamAuthProperties properties = new UamAuthProperties();
        properties.setJwtSecret(secret);
        return properties;
    }

    private String token(String secret, String issuer, List<String> roles, List<String> apps, Date expiry) {
        var builder = Jwts.builder().issuer(issuer).subject("uam-user-1").claim("email", "asha@example.com")
                .claim("roles", roles).issuedAt(new Date()).expiration(expiry);
        if (apps != null) {
            builder.claim("apps", apps);
        }
        return builder.signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private Date inOneHour() {
        return Date.from(Instant.now().plusSeconds(3600));
    }

    @Test
    void acceptsATokenThatListsThisApplicationAndRecordsTheUser() {
        Optional<UamPrincipal> principal = verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of("RIDER", APP), inOneHour()));

        assertThat(principal).isPresent();
        assertThat(principal.get().userId()).isEqualTo("uam-user-1");
        assertThat(principal.get().email()).isEqualTo("asha@example.com");
        assertThat(principal.get().roles()).containsExactly("CUSTOMER");
        verify(mirror).ensureUser(any());
    }

    @Test
    void refusesATokenForAnotherApplicationAnotherSecretAnotherIssuerOrAnExpiredOne() {
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of("RIDER"), inOneHour()))).isEmpty();
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), null, inOneHour()))).isEmpty();
        // The retired codes are no longer accepted by default.
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of("MATRIMONY"), inOneHour()))).isEmpty();
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of("PASUPU_KUNKUMA_MATRIMONY"), inOneHour()))).isEmpty();
        assertThat(verifier.verify(token("another-secret-another-secret-another-secret-0123", "railcab-uam", List.of("CUSTOMER"), List.of(APP), inOneHour()))).isEmpty();
        assertThat(verifier.verify(token(SECRET, "someone-else", List.of("CUSTOMER"), List.of(APP), inOneHour()))).isEmpty();
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of(APP), Date.from(Instant.now().minusSeconds(60))))).isEmpty();
        assertThat(verifier.verify("not-a-jwt")).isEmpty();
        verify(mirror, never()).ensureUser(any());
    }

    @Test
    void mapsUamRolesToThisAppsRoles() {
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("ADMIN"), List.of(APP), inOneHour())).orElseThrow().roles())
                .containsExactly("OPS");
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("ASSOCIATE"), List.of(APP), inOneHour())).orElseThrow().roles())
                .containsExactly("AGENT");
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("SOMETHING_ELSE"), List.of(APP), inOneHour())).orElseThrow().roles())
                .containsExactly("CUSTOMER");
    }

    private String tokenWithFranchises(Object franchiseIds) {
        var builder = Jwts.builder().issuer("railcab-uam").subject("uam-user-1").claim("email", "asha@example.com")
                .claim("roles", List.of("CUSTOMER")).claim("apps", List.of(APP)).claim("franchiseIds", franchiseIds)
                .issuedAt(new Date()).expiration(inOneHour());
        return builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void readsTheFranchiseIdsClaim() {
        UamPrincipal principal = verifier.verify(tokenWithFranchises(List.of("fr-1", " fr-2 "))).orElseThrow();

        assertThat(principal.franchiseIds()).containsExactly("fr-1", "fr-2");
    }

    @Test
    void aTokenWithoutTheClaimOrWithAnEmptyListBelongsToNoFranchise() {
        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of(APP), inOneHour())).orElseThrow().franchiseIds()).isEmpty();
        assertThat(verifier.verify(tokenWithFranchises(List.of())).orElseThrow().franchiseIds()).isEmpty();
    }

    @Test
    void aMalformedFranchiseClaimRefusesTheTokenInsteadOfLiftingTheLimit() {
        assertThat(verifier.verify(tokenWithFranchises("fr-1"))).isEmpty();
        assertThat(verifier.verify(tokenWithFranchises(List.of("fr-1", 7)))).isEmpty();
        assertThat(verifier.verify(tokenWithFranchises(List.of("fr-1", " ")))).isEmpty();
        verify(mirror, never()).ensureUser(any());
    }

    @Test
    void thePrincipalWithoutFranchisesDefaultsToNone() {
        assertThat(new UamPrincipal("u", List.of(), Instant.EPOCH, null, null).franchiseIds()).isEmpty();
        assertThat(new UamPrincipal("u", List.of(), Instant.EPOCH, null, null, null).franchiseIds()).isEmpty();
    }

    @Test
    void anAccountThatCannotBeRecordedIsRefused() {
        when(mirror.ensureUser(any())).thenReturn(false);

        assertThat(verifier.verify(token(SECRET, "railcab-uam", List.of("CUSTOMER"), List.of(APP), inOneHour()))).isEmpty();
    }

    @Test
    void startsOnlyWithASigningSecret() {
        assertThatThrownBy(() -> new UamTokenVerifier(properties(""), mirror)).isInstanceOf(IllegalStateException.class);
    }
}
