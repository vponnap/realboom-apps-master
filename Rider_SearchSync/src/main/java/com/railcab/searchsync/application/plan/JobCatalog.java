package com.railcab.searchsync.application.plan;

import com.railcab.searchsync.domain.job.JobSpec;
import java.util.Set;

/** The jobs declared in configuration. A job whose definition is malformed fails only when it is requested. */
public interface JobCatalog {

    /** The names of all declared jobs. */
    Set<String> names();

    /**
     * The definition of a job.
     *
     * @throws com.railcab.searchsync.domain.error.InvalidJobException when there is no such job or it is malformed
     */
    JobSpec require(String name);
}
