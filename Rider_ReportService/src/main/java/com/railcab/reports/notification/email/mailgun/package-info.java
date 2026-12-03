/**
 * Mailgun email provider integration.
 *
 * <p>This package owns Mailgun-specific email sending behavior. It should expose
 * a provider contract that notification services can call without depending on
 * Mailgun request details.
 *
 * <p>Keep SMTP behavior in {@code notification.email.smtp} and report execution
 * flow outside the email provider packages.
 */
package com.railcab.reports.notification.email.mailgun;
