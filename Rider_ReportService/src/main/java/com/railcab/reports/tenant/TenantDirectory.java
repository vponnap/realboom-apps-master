package com.railcab.reports.tenant;

import java.util.List;

/**
 * Lists the organizations that have data in this service. It exists for the maintenance jobs that sweep every
 * organization (queue workers, schedulers): they take the list from here and process each organization inside
 * {@link TenantContext#runAs(String, Runnable)}. An organization appears once it has a system configuration, which every
 * report job requires.
 */
public interface TenantDirectory {

    /** Ids of the organizations that own at least one system configuration; never null. */
    List<String> listTenantIds();
}
