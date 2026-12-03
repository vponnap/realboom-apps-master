package com.railcab.reports.util;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class EnvironmentResolver {

	private final Environment environment;

	public EnvironmentResolver(Environment environment) {
		this.environment = environment;
	}

	public String getActiveProfile() {
		String[] profiles = environment.getActiveProfiles();

		// Banking-safe fallback
		return profiles.length > 0 ? profiles[0].toLowerCase() : "default";
	}
}
