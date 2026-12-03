/**
 * Manual report execution preparation, dispatch, and outcome handling.
 *
 * <p>This package contains services used when a user explicitly requests a report
 * run. It prepares the manual execution request, validates user access, and
 * starts the generation flow for that request.
 *
 * <p>Keep scheduled trigger logic and low-level writer implementations outside
 * this package. Manual execution should delegate to shared generation and
 * execution components once the request is prepared.
 */
package com.railcab.reports.generation.manual;
