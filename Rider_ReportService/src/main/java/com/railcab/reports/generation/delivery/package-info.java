/**
 * Report delivery orchestration after an artifact has been generated.
 *
 * <p>This package owns the application-level delivery decision: where a generated
 * report should go after writing is complete and how delivery status is handled.
 *
 * <p>Keep provider protocol details in child packages or provider packages such
 * as {@code delivery.sftp}, {@code storage.s3}, {@code storage.dms}, and
 * {@code notification.email}. This package should coordinate delivery, not
 * implement every transport.
 */
package com.railcab.reports.generation.delivery;
