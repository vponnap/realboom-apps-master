package com.matrimonial.api.service.identity;

import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Records the organization of members who were created before organizations existed and have not signed in since, so they are
 * found by the people of their own organization instead of waiting for their next sign-in. The organization comes from UAM, which
 * owns the accounts. Repeatable: only accounts without an organization are looked at, and a UAM outage just leaves them for the
 * next run.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserTenantBackfill {

    static final int BATCH = 100;
    static final int MAX_BATCHES = 500;

    private final UserRepository userRepository;
    private final UamProvisioningClient uam;

    /** @return how many accounts were given an organization */
    public int run() {
        int stamped = 0;
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            List<User> pending = userRepository.findWithoutTenant(BATCH);
            if (pending.isEmpty()) {
                break;
            }
            Map<String, String> tenants = uam.tenantsOf(pending.stream().map(User::getId).toList());
            int stampedInBatch = 0;
            for (User user : pending) {
                String tenant = tenants.get(user.getId());
                if (tenant != null && !tenant.isBlank()) {
                    user.setTenantId(tenant);
                    user.setUpdatedAt(Instant.now());
                    userRepository.save(user);
                    stampedInBatch++;
                }
            }
            stamped += stampedInBatch;
            if (stampedInBatch == 0) {
                // None of this batch has an organization in UAM, and the same accounts would come back: stop rather than loop.
                break;
            }
        }
        log.info("Recorded the organization of {} existing members", stamped);
        return stamped;
    }
}
