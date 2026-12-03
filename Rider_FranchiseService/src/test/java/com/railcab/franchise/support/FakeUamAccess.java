package com.railcab.franchise.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.railcab.franchise.domain.UamAccess;
import com.railcab.resilient.DownstreamUnavailableException;

/** An in-memory Rider_UAM for tests: logins, roles, memberships and subscriptions, plus switches to make a call fail. */
public class FakeUamAccess implements UamAccess {

    public final Set<String> applications = ConcurrentHashMap.newKeySet();
    public final Map<String, ApplicationInfo> applicationInfo = new ConcurrentHashMap<>();
    public final Map<String, UamUser> usersById = new ConcurrentHashMap<>();
    public final Set<String> members = ConcurrentHashMap.newKeySet();
    public final Set<String> roles = ConcurrentHashMap.newKeySet();
    public final Map<String, String> supportEmails = new ConcurrentHashMap<>();
    /** Subscriptions as {@code tenant:APPLICATION}; used when {@link #everyoneSubscribed} is off. */
    public final Set<String> subscriptions = ConcurrentHashMap.newKeySet();
    /** Organization names by id, for the refusal message. */
    public final Map<String, String> organizationNames = new ConcurrentHashMap<>();
    /** What people hold, as {@code userId:PRIVILEGE_NAME}. */
    public final Set<String> privileges = ConcurrentHashMap.newKeySet();
    public final Set<String> emailsInUse = ConcurrentHashMap.newKeySet();
    public final List<String> createdLogins = new CopyOnWriteArrayList<>();
    public final List<String> deletedLogins = new CopyOnWriteArrayList<>();
    public final AtomicInteger loginsCreated = new AtomicInteger();
    public final Map<String, Set<String>> addedRoles = new ConcurrentHashMap<>();
    public final Map<String, Set<String>> ensuredRoles = new ConcurrentHashMap<>();
    public final Map<String, String> ensuredNames = new ConcurrentHashMap<>();
    /** Every ensureRole call in order (role code), including repeats. */
    public final List<String> ensureCalls = new CopyOnWriteArrayList<>();

    public FakeUamAccess() {
        applications.addAll(Set.of("MATRIMONY", "RIDE", "FOOD"));
    }

    /** When true (the default) every organization uses every application; turn off to test the refusal for an unsubscribed one. */
    public boolean everyoneSubscribed = true;
    /** When set, adding roles to an existing login fails like an outage (the step after a place is reserved for a reused agent). */
    public boolean failAddRoles;
    /** When set, removing a login fails like an outage. */
    public boolean failDeletes;
    /** When set, creating a login fails like an outage. */
    public boolean failCreates;
    /** When set, every call fails like an outage. */
    public boolean down;

    public void user(String userId, String name, String email, String... roleCodes) {
        usersById.put(userId, new UamUser(userId, name, email, List.of(roleCodes)));
    }

    public void member(String tenantId, String userId) {
        members.add(tenantId + ":" + userId);
    }

    private void check() {
        if (down) {
            throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.FAILED, null);
        }
    }

    @Override
    public boolean applicationExists(String applicationCode) {
        check();
        return applications.contains(applicationCode.toUpperCase(Locale.ROOT));
    }

    @Override
    public List<String> applicationCodes() {
        check();
        return applications.stream().sorted().toList();
    }

    @Override
    public Optional<ApplicationInfo> application(String applicationCode) {
        check();
        return Optional.ofNullable(applicationInfo.get(applicationCode.toUpperCase(Locale.ROOT)));
    }

    @Override
    public Optional<UamUser> userByEmail(String tenantId, String email) {
        check();
        return usersById.values().stream()
                .filter(u -> email.equalsIgnoreCase(u.email()) && members.contains(tenantId + ":" + u.userId())).findFirst();
    }

    @Override
    public Optional<UamUser> user(String tenantId, String userId) {
        check();
        return members.contains(tenantId + ":" + userId) ? Optional.ofNullable(usersById.get(userId)) : Optional.empty();
    }

    @Override
    public Map<String, UamUser> users(String tenantId, java.util.Collection<String> userIds) {
        check();
        Map<String, UamUser> found = new java.util.LinkedHashMap<>();
        for (String id : userIds) {
            if (members.contains(tenantId + ":" + id) && usersById.get(id) != null) {
                found.put(id, usersById.get(id));
            }
        }
        return found;
    }

    @Override
    public boolean isActiveMember(String tenantId, String userId) {
        check();
        return members.contains(tenantId + ":" + userId);
    }

    @Override
    public void addMember(String tenantId, String userId, String actor) {
        check();
        members.add(tenantId + ":" + userId);
    }

    @Override
    public Optional<String> supportEmail(String tenantId) {
        check();
        return Optional.ofNullable(supportEmails.get(tenantId));
    }

    @Override
    public Set<String> roleCodes(String tenantId) {
        check();
        return Set.copyOf(roles);
    }

    @Override
    public boolean emailInUse(String tenantId, String email) {
        check();
        return emailsInUse.contains(email.toLowerCase(Locale.ROOT)) || userByEmail(tenantId, email).isPresent();
    }

    @Override
    public void ensureRole(String roleCode, String name, String description, Set<String> privileges) {
        check();
        roles.add(roleCode.toUpperCase(Locale.ROOT));
        // Like UAM: privileges are added to what the role has, never removed.
        ensuredRoles.merge(roleCode.toUpperCase(Locale.ROOT), privileges, (have, wanted) -> {
            Set<String> union = new java.util.HashSet<>(have);
            union.addAll(wanted);
            return union;
        });
        ensureCalls.add(roleCode.toUpperCase(Locale.ROOT));
        ensuredNames.put(roleCode.toUpperCase(Locale.ROOT), name);
    }

    @Override
    public void addRoles(String tenantId, String userId, Set<String> roleCodes) {
        check();
        if (failAddRoles) {
            throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null);
        }
        addedRoles.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).addAll(roleCodes);
        UamUser user = usersById.get(userId);
        if (user != null) {
            List<String> merged = new ArrayList<>(user.roles());
            roleCodes.stream().filter(r -> merged.stream().noneMatch(r::equalsIgnoreCase)).forEach(merged::add);
            usersById.put(userId, new UamUser(userId, user.displayName(), user.email(), merged));
        }
    }

    /** Operating model per organization; DIRECT when none is set. */
    public final Map<String, String> operatingModels = new ConcurrentHashMap<>();

    @Override
    public List<String> subscribedApplications(String tenantId) {
        check();
        String prefix = tenantId + ":";
        return subscriptions.stream().filter(s -> s.startsWith(prefix)).map(s -> s.substring(prefix.length())).sorted().toList();
    }

    @Override
    public String operatingModel(String tenantId) {
        check();
        return operatingModels.getOrDefault(tenantId, "DIRECT");
    }

    @Override
    public SubscriptionStatus subscription(String tenantId, String applicationCode) {
        check();
        boolean subscribed = everyoneSubscribed || subscriptions.contains(tenantId + ":" + applicationCode.toUpperCase(Locale.ROOT));
        return new SubscriptionStatus(subscribed, organizationNames.get(tenantId), applicationInfo.containsKey(applicationCode.toUpperCase(Locale.ROOT))
                ? applicationInfo.get(applicationCode.toUpperCase(Locale.ROOT)).name() : null);
    }

    @Override
    public boolean holdsPrivilege(String tenantId, String userId, String privilege) {
        check();
        return privileges.contains(userId + ":" + privilege);
    }

    @Override
    public String createLogin(String tenantId, String email, String name, String phone, List<String> roleCodes) {
        check();
        if (failCreates) {
            throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null);
        }
        loginsCreated.incrementAndGet();
        String userId = "user-" + UUID.randomUUID();
        user(userId, name, email, roleCodes.toArray(String[]::new));
        member(tenantId, userId);
        createdLogins.add(email);
        return userId;
    }

    @Override
    public void deleteLogin(String tenantId, String userId) {
        check();
        if (failDeletes) {
            throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.FAILED, null);
        }
        usersById.remove(userId);
        members.remove(tenantId + ":" + userId);
        deletedLogins.add(userId);
    }
}
