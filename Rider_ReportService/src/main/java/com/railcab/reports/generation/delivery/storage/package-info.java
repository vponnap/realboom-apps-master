/**
 * Artifact staging services that place generated reports into durable storage.
 *
 * <p>This package prepares generated artifacts for storage-backed delivery. It
 * should contain shared storage handoff logic that is specific to report
 * artifacts, while provider clients remain in the storage packages.
 *
 * <p>Keep S3, DMS, and other provider SDK details behind their own provider
 * services.
 */
package com.railcab.reports.generation.delivery.storage;
