/**
 * AWS S3 storage provider integration.
 *
 * <p>This package contains reusable S3 provider services and helpers such as
 * in-memory multipart file adaptation. It should expose storage operations to
 * report delivery and staging code without leaking SDK details throughout the
 * application.
 *
 * <p>Keep report-specific delivery rules outside this package.
 */
package com.railcab.reports.generation.storage.s3;
