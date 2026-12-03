package com.rider.workflowservice.changerequest;

import java.util.List;

/**
 * One page of change requests.
 *
 * @param items the requests on this page, newest first
 * @param page  0-based page number
 * @param size  page size used
 * @param total how many requests match in all
 */
public record ChangeRequestPage(List<ChangeRequestView> items, int page, int size, long total) {
}
