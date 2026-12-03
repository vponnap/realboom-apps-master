package com.matrimonial.api.service.engagement;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OperatingModelClient;
import com.matrimonial.api.service.identity.UamIdentityConstants;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The single place where matrimony decides, from the organization's operating model, whether a customer acts on their own or
 * through an agent (docs/OPERATING_MODEL_DESIGN.md). Nothing else in matrimony branches on the model for this question.
 * <ul>
 *   <li>DIRECT, or a model this version does not know: self-service (today's behaviour);</li>
 *   <li>FRANCHISE: agent-led for every customer; a customer in no franchise is served by the organization's own staff;</li>
 *   <li>HYBRID: agent-led for a customer in a franchise, self-service for one the organization serves directly.</li>
 * </ul>
 * Off unless {@code app.franchise-matrimony.agent-led-engagement-enabled} is on, so nothing changes until organizations are set up.
 * A UAM outage surfaces as {@code DownstreamUnavailableException}; callers that only hide data treat it as agent-led.
 */
@Component
@RequiredArgsConstructor
public class MatrimonyEngagementPolicyResolver {

    private final OperatingModelClient models;
    private final UserRepository users;
    private final FranchiseMatrimonyProperties properties;
    private final Clock clock;

    /** A model answer and when it was read; the model changes rarely, so a short cache spares UAM a call per profile view. */
    private record CachedModel(String model, Instant readAt) {
    }

    private final Map<String, CachedModel> cache = new ConcurrentHashMap<>();

    /** The policy that applies to the customer acting alone. */
    public EngagementPolicy forUser(String userId) {
        if (!properties.isAgentLedEngagementEnabled()) {
            return EngagementPolicy.selfService(null);
        }
        Optional<User> user = users.findById(userId);
        if (user.isEmpty() || isBlank(user.get().getTenantId())) {
            return EngagementPolicy.selfService(null);
        }
        return resolve(user.get().getTenantId(), user.get().getFranchiseId());
    }

    /** The policy for an interaction between two customers: agent-led if either side is. */
    public EngagementPolicy forPair(String userId, String otherUserId) {
        EngagementPolicy mine = forUser(userId);
        if (mine.agentLed()) {
            return mine;
        }
        return mine.strictest(forUser(otherUserId));
    }

    /** The policy for a customer of the given organization and franchise (null franchise = served by the organization). */
    public EngagementPolicy resolve(String tenantId, String franchiseId) {
        String model = modelOf(tenantId);
        if (UamIdentityConstants.MODEL_FRANCHISE.equalsIgnoreCase(model)) {
            return EngagementPolicy.agentLed(model);
        }
        if (UamIdentityConstants.MODEL_HYBRID.equalsIgnoreCase(model)) {
            return isBlank(franchiseId) ? EngagementPolicy.selfService(model) : EngagementPolicy.agentLed(model);
        }
        return EngagementPolicy.selfService(model);
    }

    private String modelOf(String tenantId) {
        Instant now = clock.instant();
        Duration ttl = Duration.ofSeconds(properties.getModelCacheSeconds());
        CachedModel cached = cache.get(tenantId);
        if (cached != null && cached.readAt().plus(ttl).isAfter(now)) {
            return cached.model();
        }
        String model = models.modelOf(tenantId).orElse(null);
        if (cache.size() >= properties.getModelCacheMaxEntries()) {
            cache.clear();
        }
        cache.put(tenantId, new CachedModel(model, now));
        return model;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
