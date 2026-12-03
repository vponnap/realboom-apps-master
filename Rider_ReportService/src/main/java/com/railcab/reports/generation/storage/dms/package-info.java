/**
 * DMS document storage provider integration.
 *
 * <p>This package contains the DMS upload contract and implementation. It is a
 * storage provider boundary, similar to S3 and SFTP, and should hide the DMS
 * request details from report execution and delivery code.
 *
 * <p>Keep report-generation rules and notification logic outside this package.
 */
package com.railcab.reports.generation.storage.dms;
