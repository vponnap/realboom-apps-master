package com.railcab.franchise.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.railcab.franchise.domain.audit.AuditRecorder;

/** An audit recorder that keeps the changes it is given, so a test can check what was audited. */
public class RecordingAudit implements AuditRecorder {

    public final List<Change> changes = new CopyOnWriteArrayList<>();

    @Override
    public void record(Change change) {
        changes.add(change);
    }

    public List<String> actions() {
        return changes.stream().map(Change::action).toList();
    }

    public Change last() {
        return changes.get(changes.size() - 1);
    }
}
