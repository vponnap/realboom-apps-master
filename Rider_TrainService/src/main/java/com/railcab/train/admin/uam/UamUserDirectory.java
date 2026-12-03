package com.railcab.train.admin.uam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.security.SecurityConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@link UserDirectory} backed by Rider_UAM, the source of truth for users.
 *
 * <p>Names and phones are looked up in batches ({@code GET /api/v1/uam/users/batch?ids=...}, at most
 * {@code batchSize} ids per request), never one request per row. Results, and confirmed misses, are remembered for
 * a short while in a bounded cache so paging through a list does not repeat the same lookups.
 *
 * <p>Every call goes through a {@link ResilientCaller} (timeout, bulkhead, circuit breaker; retried because a read is
 * {@link Idempotency#SAFE}) and carries a freshly signed, two-minute service token whose subject is
 * {@code train-service}. The token has NO role claims: UAM's user endpoints only require an authenticated caller, so
 * the directory gets the minimum it needs, not a super-admin identity.
 *
 * <p>A UAM outage never fails an admin screen: the affected ids are left out of the result (rows then show only the
 * contact details stored on the booking), the reason is logged at WARN, and the failure is not cached, so the next
 * request tries again. The port promises never to throw, so this class catches at that boundary only.
 */
public class UamUserDirectory implements UserDirectory {

    private static final Logger log = LoggerFactory.getLogger(UamUserDirectory.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final WebClient uam;
    private final ResilientCaller caller;
    private final SecretKey key;
    private final UamDirectoryProperties props;
    private final Clock clock;
    private final BoundedTtlCache<String, Optional<UserSummary>> cache;

    /**
     * @param uam    client whose base URL is the UAM host, or null when no URL is configured (lookups are skipped)
     * @param caller resilience wrapper for the UAM calls
     * @param secret HMAC secret shared with UAM (the same one that validates incoming tokens)
     * @param props  settings
     * @param clock  time source (token times and cache expiry)
     */
    public UamUserDirectory(WebClient uam, ResilientCaller caller, String secret, UamDirectoryProperties props, Clock clock) {
        this.uam = uam;
        this.caller = caller;
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.props = props;
        this.clock = clock;
        this.cache = new BoundedTtlCache<>(props.cacheMaxEntries(), props.cacheTtl(), clock);
    }

    @Override
    public Optional<UserSummary> find(String userId) {
        if (userId == null || userId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(findAll(List.of(userId)).get(userId));
    }

    @Override
    public Map<String, UserSummary> findAll(Collection<String> ids) {
        Set<String> wanted = new LinkedHashSet<>();
        if (ids != null) {
            for (String id : ids) {
                if (id != null && !id.isBlank()) {
                    wanted.add(id.trim());
                }
            }
        }
        Map<String, UserSummary> found = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String id : wanted) {
            Optional<Optional<UserSummary>> cached = cache.get(id);
            if (cached.isEmpty()) {
                missing.add(id);
            } else {
                cached.get().ifPresent(user -> found.put(id, user));
            }
        }
        if (missing.isEmpty() || uam == null) {
            return found;
        }
        if (missing.size() > props.maxLookupsPerCall()) {
            log.warn("train.uam-directory.truncated requested={} limit={}", missing.size(), props.maxLookupsPerCall());
            missing = missing.subList(0, props.maxLookupsPerCall());
        }
        for (int from = 0; from < missing.size(); from += props.batchSize()) {
            List<String> batch = missing.subList(from, Math.min(missing.size(), from + props.batchSize()));
            fetch(batch, found);
        }
        return found;
    }

    /** Looks one batch up; on failure the batch is skipped (and not cached) after logging why. */
    private void fetch(List<String> batch, Map<String, UserSummary> found) {
        try {
            String joined = String.join(",", batch);
            String body = caller.callBlocking(() -> uam.get()
                    .uri(uri -> uri.path(UamDirectoryConstants.BATCH_PATH)
                            .queryParam(UamDirectoryConstants.IDS_PARAM, joined).build())
                    .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + serviceToken())
                    .retrieve()
                    .bodyToMono(String.class)
                    .defaultIfEmpty(""), Idempotency.SAFE);
            Map<String, UserSummary> parsed = parse(body);
            for (String id : batch) {
                UserSummary user = parsed.get(id);
                cache.put(id, Optional.ofNullable(user));
                if (user != null) {
                    found.put(id, user);
                }
            }
        } catch (DownstreamUnavailableException e) {
            log.warn("train.uam-directory.unavailable reason={} ids={}", e.reason(), batch.size());
        } catch (RuntimeException e) {
            log.warn("train.uam-directory.failed reason={} ids={}", e.getClass().getSimpleName(), batch.size());
        }
    }

    /** Reads UAM's envelope ({@code responseObject} is an array of users); unreadable content means "nobody". */
    static Map<String, UserSummary> parse(String body) {
        Map<String, UserSummary> out = new HashMap<>();
        if (body == null || body.isBlank()) {
            return out;
        }
        try {
            JsonNode list = JSON.readTree(body).path("responseObject");
            if (!list.isArray()) {
                return out;
            }
            for (JsonNode u : list) {
                String id = text(u, "id");
                if (id == null) {
                    continue;
                }
                String name = text(u, "displayName");
                if (name == null) {
                    name = text(u, "userName");
                }
                out.put(id, new UserSummary(id, name, text(u.path("phoneNumber"), "number"), text(u, "email")));
            }
        } catch (java.io.IOException e) {
            log.warn("train.uam-directory.unreadable reason={}", e.getClass().getSimpleName());
        }
        return out;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.asText().isBlank()) {
            return null;
        }
        return v.asText();
    }

    /** A new short-lived token per call: it never expires under a long-running service. No role claims. */
    private String serviceToken() {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(UamDirectoryConstants.TOKEN_SUBJECT)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(UamDirectoryConstants.TOKEN_TTL)))
                .signWith(key)
                .compact();
    }

    /** Insertion-ordered cache that drops the oldest entry when full and treats old entries as absent. */
    static final class BoundedTtlCache<K, V> {
        private record Entry<V>(V value, Instant expiresAt) {
        }

        private final Map<K, Entry<V>> map;
        private final java.time.Duration ttl;
        private final Clock clock;

        BoundedTtlCache(int maxEntries, java.time.Duration ttl, Clock clock) {
            this.ttl = ttl;
            this.clock = clock;
            this.map = new java.util.LinkedHashMap<>(16, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<K, Entry<V>> eldest) {
                    return size() > maxEntries;
                }
            };
        }

        synchronized Optional<V> get(K key) {
            Entry<V> e = map.get(key);
            if (e == null) {
                return Optional.empty();
            }
            if (!e.expiresAt().isAfter(clock.instant())) {
                map.remove(key);
                return Optional.empty();
            }
            return Optional.of(e.value());
        }

        synchronized void put(K key, V value) {
            map.remove(key);
            map.put(key, new Entry<>(value, clock.instant().plus(ttl)));
        }
    }
}
