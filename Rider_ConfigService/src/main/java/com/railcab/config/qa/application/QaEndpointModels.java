package com.railcab.config.qa.application;

import java.time.Instant;
import java.util.List;

import com.railcab.config.qa.application.QaDashboardModels.ModuleFacet;

/**
 * Read models of the API endpoint inventory, already in the shape the API returns (docs/QA_DASHBOARD_DESIGN.md section 7.3).
 * Plain records: no framework types, no user-facing text.
 */
public final class QaEndpointModels {

    private QaEndpointModels() {
    }

    /** How much of the documented API the tests reach. Counts only documented endpoints, except where named. */
    public record Coverage(long documented, long tested, long untested, double coveragePct, long undocumentedTested,
                           long totalEndpoints, long modulesCovered, long subModulesCovered, long mappedScenarios,
                           Instant lastSyncedAt) {
    }

    /** One row of the inventory table. */
    public record Item(String id, String method, String path, String privilegeName, String module, String subModule,
                       boolean documented, long hitCount, long callCount, Instant lastHitAt, List<String> mappedTestKeys,
                       int mappedCount) {
    }

    /** One page of the inventory with the overall coverage. */
    public record EndpointPage(Coverage coverage, List<Item> items, int page, int size, long totalElements, int totalPages) {
    }

    /** A test case that called an endpoint. */
    public record TestRef(String id, String tcId, String testKey, String name, String status, Instant lastRunAt) {
    }

    /** One endpoint with the test cases that called it. */
    public record Detail(String id, String method, String path, String privilegeName, String module, String subModule,
                         boolean documented, long hitCount, long callCount, Instant lastHitAt, List<String> mappedTestKeys,
                         int mappedCount, String description, String operation, List<TestRef> tests) {
    }

    /** What the filter bar offers. */
    public record Filters(List<ModuleFacet> modules, List<String> methods) {
    }

    /** What a catalog sync did. */
    public record SyncResult(int received, int created, int updated, int retired, int merged, Instant syncedAt) {
    }
}
