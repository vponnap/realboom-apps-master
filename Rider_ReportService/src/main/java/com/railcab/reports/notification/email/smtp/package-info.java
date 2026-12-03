/**
 * SMTP email provider integration.
 *
 * <p>This package owns SMTP-specific email sending behavior. It should expose a
 * provider contract that notification services can call without depending on
 * transport details.
 *
 * <p>Keep Mailgun behavior in {@code notification.email.mailgun} and report
 * execution flow outside the email provider packages.
 */
package com.railcab.reports.notification.email.smtp;
