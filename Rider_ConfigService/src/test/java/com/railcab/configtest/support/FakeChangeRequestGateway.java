package com.railcab.configtest.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.railcab.config.changerequest.ChangeRequestGateway;
import com.railcab.config.common.ConfigException;

/** Stands in for Rider_WorkflowService: records what would have been submitted, or fails like an outage. */
public class FakeChangeRequestGateway implements ChangeRequestGateway {

    /** One recorded call. */
    public record Call(Submission submission, String bearerToken, String id) {
    }

    private final List<Call> calls = new ArrayList<>();
    private final AtomicInteger sequence = new AtomicInteger();
    private volatile boolean unavailable;

    @Override
    public synchronized SubmittedChangeRequest submit(Submission submission, String bearerToken) {
        if (unavailable) {
            throw ConfigException.unavailable("The approval service is unavailable. Nothing was changed.");
        }
        String id = "cr-" + sequence.incrementAndGet();
        calls.add(new Call(submission, bearerToken, id));
        return new SubmittedChangeRequest(id, "PENDING");
    }

    public void setUnavailable(boolean unavailable) {
        this.unavailable = unavailable;
    }

    public synchronized List<Call> calls() {
        return List.copyOf(calls);
    }

    public synchronized Call last() {
        return calls.get(calls.size() - 1);
    }

    public synchronized void reset() {
        calls.clear();
        sequence.set(0);
        unavailable = false;
    }
}
