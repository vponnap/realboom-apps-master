package com.railcab.reports.configuration.audit;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class AuditLoggingConfig implements WebMvcConfigurer {

	private final AuditLoggingInterceptor auditLoggingInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		// Internal (service-token) calls carry no user or organization and must stay read-only: not user-audited here.
		registry.addInterceptor(auditLoggingInterceptor).addPathPatterns("/api/**")
				.excludePathPatterns(com.railcab.reports.security.GatewaySecurityConstants.INTERNAL_PATH_PATTERN);
	}
}
