package com.railcab.reports.notification.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MailConfig represents the configuration required to send emails from the
 * application.
 * 
 * Annotations: - @Data: Lombok annotation to generate getters, setters,
 * toString, equals, and hashCode. - @NoArgsConstructor: Lombok annotation to
 * generate a no-argument constructor. - @AllArgsConstructor: Lombok annotation
 * to generate a constructor with all fields.
 * - @JsonInclude(JsonInclude.Include.NON_NULL): Jackson annotation to exclude
 * null fields when serializing to JSON.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class MailConfig {

	@JsonPropertyDescription("Mail service provider (e.g., SMTP, AWS SES)")
	private MailProvidersEnum provider;

	@JsonPropertyDescription("SMTP or mail server host")
	@NotEmpty(message = "Host cannot be empty")
	private String host;

	@JsonPropertyDescription("SMTP or mail server port")
	@NotEmpty(message = "Port cannot be empty")
	private int port;

	@JsonPropertyDescription("Username for mail server authentication")
	private String username;

	@JsonPropertyDescription("Password for mail server authentication")
	private String password;

	@JsonPropertyDescription("Indicates whether authentication is required")
	private boolean isAuth;

	@JsonPropertyDescription("Indicates whether STARTTLS is enabled")
	private boolean isStartTls;

	@JsonPropertyDescription("Indicates whether SSL is enabled")
	private boolean isSsl;

	@JsonPropertyDescription("Full URL of the mail server if applicable")
	private String url;

	@JsonPropertyDescription("Email address used in the 'from' field for outgoing emails")
	private String fromEmail;
}
