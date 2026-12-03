package com.railcab.reports.execution;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.security.ReportsSecurityProperties;
import com.railcab.reports.security.ReportsSecurityProperties.UnresolvedRestrictionPolicy;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;

class ReportAccessScopeServiceTest {

	private final ReportAccessScopeService deny = new ReportAccessScopeService(
			new ReportsSecurityProperties("k", UnresolvedRestrictionPolicy.DENY));
	private final ReportAccessScopeService allow = new ReportAccessScopeService(
			new ReportsSecurityProperties("k", UnresolvedRestrictionPolicy.ALLOW));

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	private static ReportsPrincipal user(String id, boolean elevated, String... roles) {
		return new ReportsPrincipal(id, null, List.of(roles), "t1", elevated);
	}

	private static ReportSpec spec(Boolean visibleToAll, List<String> users, List<String> roles, List<String> depts,
			List<String> groups) {
		ReportSpec s = new ReportSpec();
		s.setVisibleToAll(visibleToAll);
		s.setAllowedUsers(users);
		s.setAllowedRoles(roles);
		s.setAllowedDepartments(depts);
		s.setAllowedUserGroups(groups);
		return s;
	}

	@Test
	void noCallerAndElevatedCallerAreAlwaysAllowed() {
		ReportSpec restricted = spec(false, List.of("someone"), null, null, null);
		assertTrue(deny.canAccess(restricted, (ReportsPrincipal) null));
		assertTrue(deny.canAccess(restricted, user("u", true)));
		assertTrue(deny.canAccess(restricted), "no authentication in the context means a background run");
	}

	@Test
	void nullSpecOrMetadataIsDenied() {
		assertFalse(deny.canAccess((ReportSpec) null, user("u", false)));
		assertFalse(deny.canAccess((ReportsMetadata) null, user("u", false)));
		assertFalse(deny.canAccessSnapshot((Map<String, Object>) null));
	}

	@Test
	void openReportsAreVisibleToEveryone() {
		ReportsPrincipal u = user("u", false);
		assertTrue(deny.canAccess(spec(null, List.of("x"), null, null, null), u));
		assertTrue(deny.canAccess(spec(true, List.of("x"), null, null, null), u));
		assertTrue(deny.canAccess(spec(false, List.of(), List.of(), List.of(), List.of()), u));
		assertTrue(deny.canAccess(spec(false, null, null, null, null), u));
	}

	@Test
	void restrictedReportMatchesByUserIdIgnoringCase() {
		ReportSpec s = spec(false, new ArrayList<>(java.util.Arrays.asList(null, "Alice")), null, null, null);
		assertTrue(deny.canAccess(s, user("alice", false)));
		assertFalse(deny.canAccess(s, user("bob", false)));
	}

	@Test
	void restrictedReportMatchesByRoleWithOrWithoutRolePrefix() {
		ReportSpec s = spec(false, null, List.of("ROLE_Finance", "Ops"), null, null);
		assertTrue(deny.canAccess(s, user("x", false, "finance")));
		assertTrue(deny.canAccess(s, user("x", false, "ROLE_ops")));
		assertFalse(deny.canAccess(s, user("x", false, "sales")));
		assertFalse(deny.canAccess(s, user("x", false)));
	}

	@Test
	void departmentAndGroupRestrictionsFollowThePolicy() {
		ReportSpec byDept = spec(false, null, null, List.of("D1"), null);
		ReportSpec byGroup = spec(false, null, null, null, List.of("G1"));
		ReportsPrincipal u = user("u", false);
		assertFalse(deny.canAccess(byDept, u));
		assertFalse(deny.canAccess(byGroup, u));
		assertTrue(allow.canAccess(byDept, u));
		assertTrue(allow.canAccess(byGroup, u));
		// a user restriction that does not match is never relaxed by the policy
		assertFalse(allow.canAccess(spec(false, List.of("other"), null, null, null), u));
	}

	@Test
	void metadataUsesTheSameRules() {
		ReportsMetadata m = new ReportsMetadata();
		m.setVisibleToAll(false);
		m.setAllowedUsers(List.of("u"));
		assertTrue(deny.canAccess(m, user("u", false)));
		assertFalse(deny.canAccess(m, user("z", false)));
	}

	@Test
	void currentCallerIsReadFromTheSecurityContext() {
		ReportsPrincipal u = user("u", false);
		SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u, "n", List.of()));
		ReportSpec s = spec(false, List.of("other"), null, null, null);
		assertFalse(deny.canAccess(s));
		ReportsMetadata m = new ReportsMetadata();
		m.setVisibleToAll(false);
		m.setAllowedUsers(List.of("u"));
		assertTrue(deny.canAccess(m));
		assertFalse(deny.canAccessSnapshot(false, null, null, List.of("other"), null));
		assertTrue(deny.canAccessSnapshot(true, null, null, List.of("other"), null));
	}

	@Test
	void snapshotMapsAreParsedDefensively() {
		SecurityContextHolder.getContext()
				.setAuthentication(new UsernamePasswordAuthenticationToken(user("u", false, "ops"), "n", List.of()));
		Map<String, Object> snap = new HashMap<>();
		snap.put("visibleToAll", false);
		snap.put("allowedUsers", "u");
		assertTrue(deny.canAccessSnapshot(snap));
		snap.put("allowedUsers", " ");
		snap.put("allowedRoles", List.of("ops", 5));
		assertTrue(deny.canAccessSnapshot(snap));
		snap.put("allowedRoles", 42);
		snap.put("allowedUsers", List.of("someone"));
		assertFalse(deny.canAccessSnapshot(snap));
		snap.put("visibleToAll", "not-a-boolean");
		assertTrue(deny.canAccessSnapshot(snap), "a non-boolean flag counts as unset, and an unset flag means open access");
	}

	@Test
	void filterConfigurationKeepsOnlyVisibleSpecs() {
		SecurityContextHolder.getContext()
				.setAuthentication(new UsernamePasswordAuthenticationToken(user("u", false), "n", List.of()));
		ReportSpec visible = spec(true, null, null, null, null);
		ReportSpec hidden = spec(false, List.of("other"), null, null, null);
		ReportsConfiguration cfg = new ReportsConfiguration();
		List<ReportSpec> specs = new ArrayList<>();
		specs.add(visible);
		specs.add(null);
		specs.add(hidden);
		cfg.setReportSpecifications(specs);
		assertSame(cfg, deny.filterConfiguration(cfg));
		assertEquals(List.of(visible), cfg.getReportSpecifications());

		assertNull(deny.filterConfiguration(null));
		ReportsConfiguration none = new ReportsConfiguration();
		assertSame(none, deny.filterConfiguration(none));
	}
}
