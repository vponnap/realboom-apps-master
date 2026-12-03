package com.railcab.searchsync.adapter.in.cli;

import com.railcab.searchsync.domain.job.RunOptions;
import java.util.List;

/**
 * What the command line asked for.
 *
 * @param jobs     job names, run one after the other
 * @param options  options shared by every job (the run key is filled per job when absent)
 * @param listJobs print the available jobs and exit
 */
public record LaunchRequest(List<String> jobs, RunOptions options, boolean listJobs) {
}
