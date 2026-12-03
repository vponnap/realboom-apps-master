package com.railcab.config.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.railcab.config.workspace.domain.WorkspaceDraft;
import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceRules;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceValidationException;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

/** The pure rules of the workspace: what each kind needs, what it drops, and who may do what to an item. */
class WorkspaceRulesTest {

    private static final Instant NOW = Instant.parse("2026-10-24T10:00:00Z");
    private static final Instant DUE = Instant.parse("2026-10-25T10:00:00Z");

    private static WorkspaceDraft draft(WorkspaceKind kind, String title, String body) {
        return new WorkspaceDraft(kind, title, body, "bob", WorkspacePriority.HIGH, DUE, DUE, "PROFILE", "p1");
    }

    private static WorkspaceItem item(WorkspaceKind kind, String owner, String assignee) {
        return new WorkspaceItem("i1", "org-a", kind, "t", null, owner, assignee, WorkspaceRules.visibilityOf(kind),
                WorkspaceStatus.OPEN, WorkspacePriority.NORMAL, null, null, null, null, NOW, NOW, null);
    }

    @Test
    void aNoteNeedsATitleAndIsTrimmed() {
        WorkspaceDraft clean = WorkspaceRules.normalize(WorkspaceKind.NOTE, draft(WorkspaceKind.NOTE, "  call back  ", "  later "));

        assertThat(clean.title()).isEqualTo("call back");
        assertThat(clean.body()).isEqualTo("later");
        assertThatThrownBy(() -> WorkspaceRules.normalize(WorkspaceKind.NOTE, draft(WorkspaceKind.NOTE, "   ", null)))
                .isInstanceOf(WorkspaceValidationException.class)
                .satisfies(e -> assertThat(((WorkspaceValidationException) e).getProblems()).containsExactly("title: is required"));
    }

    @Test
    void aNoteDropsWhatItDoesNotUseButKeepsItsReminder() {
        WorkspaceDraft clean = WorkspaceRules.normalize(WorkspaceKind.NOTE, draft(WorkspaceKind.NOTE, "t", null));

        assertThat(clean.assigneeId()).isNull();
        assertThat(clean.dueAt()).isNull();
        assertThat(clean.refType()).isNull();
        assertThat(clean.refId()).isNull();
        assertThat(clean.priority()).isEqualTo(WorkspacePriority.NORMAL);
        assertThat(clean.remindAt()).isEqualTo(DUE);
    }

    @Test
    void aTodoKeepsItsDueDateReminderAndPriorityButHasNoAssignee() {
        WorkspaceDraft clean = WorkspaceRules.normalize(WorkspaceKind.TODO, draft(WorkspaceKind.TODO, "t", null));

        assertThat(clean.dueAt()).isEqualTo(DUE);
        assertThat(clean.remindAt()).isEqualTo(DUE);
        assertThat(clean.priority()).isEqualTo(WorkspacePriority.HIGH);
        assertThat(clean.assigneeId()).isNull();
    }

    @Test
    void aTaskMayBeAssignedAndDefaultsToNormalPriority() {
        WorkspaceDraft withAssignee = WorkspaceRules.normalize(WorkspaceKind.TASK, draft(WorkspaceKind.TASK, "t", null));
        WorkspaceDraft noPriority = WorkspaceRules.normalize(WorkspaceKind.TASK,
                new WorkspaceDraft(WorkspaceKind.TASK, "t", null, " ", null, null, null, null, null));

        assertThat(withAssignee.assigneeId()).isEqualTo("bob");
        assertThat(noPriority.assigneeId()).isNull();
        assertThat(noPriority.priority()).isEqualTo(WorkspacePriority.NORMAL);
    }

    @Test
    void aRecordNoteNeedsABodyAndTheRecordItIsAbout() {
        WorkspaceDraft ok = WorkspaceRules.normalize(WorkspaceKind.RECORD_NOTE,
                new WorkspaceDraft(WorkspaceKind.RECORD_NOTE, null, "called the member", null, null, null, null, " MATRIMONY_PROFILE ", " p-1 "));

        assertThat(ok.refType()).isEqualTo("MATRIMONY_PROFILE");
        assertThat(ok.refId()).isEqualTo("p-1");
        assertThatThrownBy(() -> WorkspaceRules.normalize(WorkspaceKind.RECORD_NOTE,
                new WorkspaceDraft(WorkspaceKind.RECORD_NOTE, null, null, null, null, null, null, "bad type!", null)))
                .isInstanceOf(WorkspaceValidationException.class)
                .satisfies(e -> assertThat(((WorkspaceValidationException) e).getProblems())
                        .anyMatch(p -> p.startsWith("body:")).anyMatch(p -> p.startsWith("refType:")).anyMatch(p -> p.startsWith("refId:")));
    }

    @Test
    void aHandoverNoteNeedsABodyAndIgnoresTheRecordFields() {
        WorkspaceDraft clean = WorkspaceRules.normalize(WorkspaceKind.HANDOVER, draft(WorkspaceKind.HANDOVER, null, "two reports failed"));

        assertThat(clean.refType()).isNull();
        assertThatThrownBy(() -> WorkspaceRules.normalize(WorkspaceKind.HANDOVER, draft(WorkspaceKind.HANDOVER, "title only", null)))
                .isInstanceOf(WorkspaceValidationException.class);
    }

    @Test
    void textLongerThanTheLimitsIsRefused() {
        assertThatThrownBy(() -> WorkspaceRules.normalize(WorkspaceKind.NOTE, draft(WorkspaceKind.NOTE, "x".repeat(201), "y".repeat(4001))))
                .isInstanceOf(WorkspaceValidationException.class)
                .satisfies(e -> assertThat(((WorkspaceValidationException) e).getProblems()).hasSize(2));
    }

    @Test
    void personalKindsArePrivateAndTheRestAreShared() {
        assertThat(WorkspaceRules.visibilityOf(WorkspaceKind.NOTE)).isEqualTo(WorkspaceVisibility.PRIVATE);
        assertThat(WorkspaceRules.visibilityOf(WorkspaceKind.TODO)).isEqualTo(WorkspaceVisibility.PRIVATE);
        assertThat(WorkspaceRules.visibilityOf(WorkspaceKind.TASK)).isEqualTo(WorkspaceVisibility.SHARED);
        assertThat(WorkspaceRules.visibilityOf(WorkspaceKind.RECORD_NOTE)).isEqualTo(WorkspaceVisibility.SHARED);
        assertThat(WorkspaceRules.visibilityOf(WorkspaceKind.HANDOVER)).isEqualTo(WorkspaceVisibility.SHARED);
    }

    @Test
    void aPrivateItemIsSeenOnlyByItsOwner() {
        WorkspaceItem note = item(WorkspaceKind.NOTE, "alice", null);

        assertThat(WorkspaceRules.canView(note, "alice")).isTrue();
        assertThat(WorkspaceRules.canView(note, "bob")).isFalse();
        assertThat(WorkspaceRules.canView(note, null)).isFalse();
    }

    @Test
    void aSharedItemIsSeenByEveryoneButChangedOnlyByItsOwner() {
        WorkspaceItem task = item(WorkspaceKind.TASK, "alice", "bob");

        assertThat(WorkspaceRules.canView(task, "carol")).isTrue();
        assertThat(WorkspaceRules.canEdit(task, "alice")).isTrue();
        assertThat(WorkspaceRules.canEdit(task, "bob")).isFalse();
        assertThat(WorkspaceRules.canDelete(task, "alice")).isTrue();
        assertThat(WorkspaceRules.canDelete(task, "bob")).isFalse();
    }

    @Test
    void theOwnerAndTheAssigneeTickOffATaskButNobodyElseAndNothingElseHasAStatus() {
        WorkspaceItem task = item(WorkspaceKind.TASK, "alice", "bob");

        assertThat(WorkspaceRules.canChangeStatus(task, "alice")).isTrue();
        assertThat(WorkspaceRules.canChangeStatus(task, "bob")).isTrue();
        assertThat(WorkspaceRules.canChangeStatus(task, "carol")).isFalse();
        assertThat(WorkspaceRules.canChangeStatus(item(WorkspaceKind.NOTE, "alice", null), "alice")).isFalse();
        assertThat(WorkspaceRules.canChangeStatus(item(WorkspaceKind.HANDOVER, "alice", null), "alice")).isFalse();
    }

    @Test
    void tickingOffStampsTheTimeAndReopeningClearsIt() {
        WorkspaceItem open = item(WorkspaceKind.TODO, "alice", null);
        Instant later = NOW.plusSeconds(60);

        WorkspaceItem done = open.withStatus(WorkspaceStatus.DONE, later);
        WorkspaceItem reopened = done.withStatus(WorkspaceStatus.OPEN, later.plusSeconds(1));

        assertThat(done.completedAt()).isEqualTo(later);
        assertThat(done.updatedAt()).isEqualTo(later);
        assertThat(reopened.completedAt()).isNull();
    }
}
