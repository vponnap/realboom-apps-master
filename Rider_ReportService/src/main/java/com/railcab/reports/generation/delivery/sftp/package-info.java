/**
 * SFTP dispatch services for generated report artifacts.
 *
 * <p>This package contains report delivery rules for SFTP destinations, such as
 * dispatching generated artifacts to a configured remote path.
 *
 * <p>Keep the reusable SFTP client/provider implementation in
 * {@code storage.sftp}. This package should translate report delivery intent
 * into provider calls.
 */
package com.railcab.reports.generation.delivery.sftp;
