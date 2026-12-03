package com.railcab.reports;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.railcab.reports.security.ReportsSecurityProperties;
import com.railcab.reports.security.ReportsSecurityProperties.UnresolvedRestrictionPolicy;

/** Security settings for slice tests (a dummy gateway key; nothing real). */
@TestConfiguration
public class TestSecurityBeans {

	@Bean
	ReportsSecurityProperties reportsSecurityProperties() {
		return new ReportsSecurityProperties("test-gateway-forward-key", UnresolvedRestrictionPolicy.DENY);
	}

	@Bean
	com.railcab.reports.security.InternalAuthProperties internalAuthProperties() {
		return new com.railcab.reports.security.InternalAuthProperties("");
	}
}
