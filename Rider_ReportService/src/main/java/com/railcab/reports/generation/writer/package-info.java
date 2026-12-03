/**
 * Report file writing use cases that stream rows into generated artifacts.
 *
 * <p>This package coordinates row data with the selected format writer and
 * returns the generated artifact details. It is the bridge between report data
 * preparation and the lower-level CSV, XLSX, or PDF writer strategy.
 *
 * <p>Keep provider integrations such as S3, SFTP, DMS, SMTP, and Mailgun outside
 * this package. Generated files should be handed off to delivery or storage
 * packages after writing is complete.
 */
package com.railcab.reports.generation.writer;
