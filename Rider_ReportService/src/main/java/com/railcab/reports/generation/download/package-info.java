/**
 * Report artifact read and download use cases.
 *
 * <p>This package handles user-facing report download flows, including resolving
 * the generated artifact and returning the proper response data.
 *
 * <p>Keep report generation, queued execution, and provider upload code outside
 * this package. Download services should consume existing artifacts.
 */
package com.railcab.reports.generation.download;
