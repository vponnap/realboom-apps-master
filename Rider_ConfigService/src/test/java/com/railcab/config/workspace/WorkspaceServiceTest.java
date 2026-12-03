package com.railcab.config.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.railcab.config.common.PageResult;
import com.railcab.config.workspace.application.WorkspaceFilter;
import com.railcab.config.workspace.application.WorkspaceService;
import com.railcab.config.workspace.application.WorkspaceSummary;
import com.railcab.config.workspace.domain.WorkspaceAccessDeniedException;
import com.railcab.config.workspace.domain.WorkspaceCaller;
import com.railcab.config.workspace.domain.WorkspaceDraft;
import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceItemRepository;
import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspaceNotFoundException;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceValidationException;
import com.railcab.config.workspace.domain.WorkspaceVisibility;
import com.railcab.configtest.support.MutableClock;

/** Use-case tests with an in-memory port and a controllable clock: ownership, privacy, organization separation, summary. */
class WorkspaceServiceTest {

    private static final Instant START = Instant.parse("2026-10-24T10:00:00Z");

    private final InMemoryItems store = new InMemoryItems();
    private final MutableClock clock = new MutableClock(START);
    private final WorkspaceService service = new WorkspaceService(store, clock);

    private final WorkspaceCaller alice = new WorkspaceCaller("org-a", "alice");
    private final WorkspaceCaller bob = new WorkspaceCaller("org-a", "bob");
    private final WorkspaceCaller zed = new WorkspaceCaller("org-b", "zed");

    private static WorkspaceDraft draft(WorkspaceKind kind, String title) {
        return new WorkspaceDraft(kind, title, kind == WorkspaceKind.HANDOVER || kind == WorkspaceKind.RECORD_NOTE ? "text" : null,
                null, null, null, null, kind == WorkspaceKind.RECORD_NOTE ? "PROFILE" : null,
                kind == WorkspaceKind.RECORD_NOTE ? "p1" : null);
    }

    private static WorkspaceFilter all() {
        return new WorkspaceFilter(Set.of(), null, null, null, null, null);
    }

    @Test
    void creatingStampsTheOwnerOrganizationTimeAndVisibilityFromTheCaller() {
        WorkspaceItem note = service.create(alice, draft(WorkspaceKind.NOTE, "n"));
        WorkspaceItem handover = service.create(alice, draft(WorkspaceKind.HANDOVER, null));

        assertThat(note.ownerId()).isEqualTo("alice");
        assertThat(note.tenantId()).isEqualTo("org-a");
        assertThat(note.createdAt()).isEqualTo(START);
        assertThat(note.status()).isEqualTo(WorkspaceStatus.OPEN);
        assertThat(note.visibility()).isEqualTo(WorkspaceVisibility.PRIVATE);
        assertThat(handover.visibility()).isEqualTo(WorkspaceVisibility.SHARED);
        assertThat(java.util.UUID.fromString(note.id())).isNotNull();
    }

    @Test
    void anInvalidOrKindlessDraftIsNotStored() {
        assertThatThrownBy(() -> service.create(alice, draft(WorkspaceKind.NOTE, " "))).isInstanceOf(WorkspaceValidationException.class);
        assertThatThrownBy(() -> service.create(alice, new WorkspaceDraft(null, "t", null, null, null, null, null, null, null)))
                .isInstanceOf(WorkspaceValidationException.class);
        assertThat(store.items).isEmpty();
    }

    @Test
    void aPrivateNoteDoesNotExistForAnotherUserOfTheSameOrganization() {
        WorkspaceItem note = service.create(alice, draft(WorkspaceKind.NOTE, "secret"));

        assertThatThrownBy(() -> service.get(bob, note.id())).isInstanceOf(WorkspaceNotFoundException.class);
        assertThat(service.list(bob, all(), 0, 20).content()).isEmpty();
        assertThat(service.list(alice, all(), 0, 20).content()).extracting(WorkspaceItem::id).containsExactly(note.id());
    }

    @Test
    void anotherOrganizationNeverSeesAnythingEvenSharedItems() {
        WorkspaceItem task = service.create(alice, draft(WorkspaceKind.TASK, "shared task"));
        WorkspaceItem handover = service.create(alice, draft(WorkspaceKind.HANDOVER, null));

        assertThatThrownBy(() -> service.get(zed, task.id())).isInstanceOf(WorkspaceNotFoundException.class);
        assertThat(service.list(zed, all(), 0, 20).content()).isEmpty();
        assertThat(service.summary(zed)).isEqualTo(new WorkspaceSummary(0, 0, 0, 0));
        assertThatThrownBy(() -> service.delete(zed, handover.id())).isInstanceOf(WorkspaceNotFoundException.class);
        assertThatThrownBy(() -> service.update(zed, task.id(), draft(WorkspaceKind.TASK, "hijack"))).isInstanceOf(WorkspaceNotFoundException.class);
        assertThat(store.items).hasSize(2);
    }

    @Test
    void aSharedItemIsSeenByColleaguesButOnlyTheOwnerEditsOrDeletesIt() {
        WorkspaceItem task = service.create(alice, draft(WorkspaceKind.TASK, "t"));

        assertThat(service.get(bob, task.id()).title()).isEqualTo("t");
        assertThatThrownBy(() -> service.update(bob, task.id(), draft(WorkspaceKind.TASK, "x"))).isInstanceOf(WorkspaceAccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(bob, task.id())).isInstanceOf(WorkspaceAccessDeniedException.class);

        clock.advance(Duration.ofMinutes(5));
        WorkspaceItem edited = service.update(alice, task.id(), draft(WorkspaceKind.NOTE, "renamed"));
        assertThat(edited.title()).isEqualTo("renamed");
        assertThat(edited.kind()).isEqualTo(WorkspaceKind.TASK);
        assertThat(edited.updatedAt()).isEqualTo(START.plus(Duration.ofMinutes(5)));
        assertThat(edited.createdAt()).isEqualTo(START);

        service.delete(alice, task.id());
        assertThat(store.items).isEmpty();
    }

    @Test
    void theAssigneeCanTickOffATaskAssignedToThemButNotEditIt() {
        WorkspaceItem task = service.create(alice, new WorkspaceDraft(WorkspaceKind.TASK, "t", null, "bob", null, null, null, null, null));

        WorkspaceItem done = service.changeStatus(bob, task.id(), WorkspaceStatus.DONE);

        assertThat(done.status()).isEqualTo(WorkspaceStatus.DONE);
        assertThat(done.completedAt()).isEqualTo(START);
        assertThatThrownBy(() -> service.update(bob, task.id(), draft(WorkspaceKind.TASK, "x"))).isInstanceOf(WorkspaceAccessDeniedException.class);
        assertThat(service.changeStatus(alice, task.id(), WorkspaceStatus.OPEN).completedAt()).isNull();
    }

    @Test
    void aColleagueWhoIsNotInvolvedCannotTickOffATaskAndNotesHaveNoStatus() {
        WorkspaceItem task = service.create(alice, draft(WorkspaceKind.TASK, "t"));
        WorkspaceItem note = service.create(alice, draft(WorkspaceKind.NOTE, "n"));

        assertThatThrownBy(() -> service.changeStatus(bob, task.id(), WorkspaceStatus.DONE)).isInstanceOf(WorkspaceAccessDeniedException.class);
        assertThatThrownBy(() -> service.changeStatus(alice, note.id(), WorkspaceStatus.DONE)).isInstanceOf(WorkspaceValidationException.class);
        assertThatThrownBy(() -> service.changeStatus(alice, task.id(), null)).isInstanceOf(WorkspaceValidationException.class);
    }

    @Test
    void notesOnARecordAreFoundByTheRecordAndSeenByColleagues() {
        service.create(alice, draft(WorkspaceKind.RECORD_NOTE, null));
        service.create(alice, new WorkspaceDraft(WorkspaceKind.RECORD_NOTE, null, "other", null, null, null, null, "PROFILE", "p2"));

        PageResult<WorkspaceItem> found = service.list(bob, new WorkspaceFilter(Set.of(WorkspaceKind.RECORD_NOTE), null, null, null, "PROFILE", "p1"), 0, 20);

        assertThat(found.content()).hasSize(1);
        assertThat(found.content().get(0).refId()).isEqualTo("p1");
    }

    @Test
    void theScopeNarrowsToMineAssignedOrShared() {
        WorkspaceItem mine = service.create(alice, draft(WorkspaceKind.TODO, "mine"));
        WorkspaceItem assigned = service.create(bob, new WorkspaceDraft(WorkspaceKind.TASK, "for alice", null, "alice", null, null, null, null, null));
        WorkspaceItem shared = service.create(bob, draft(WorkspaceKind.HANDOVER, null));

        assertThat(ids(alice, WorkspaceQuery.Scope.MINE)).containsExactly(mine.id());
        assertThat(ids(alice, WorkspaceQuery.Scope.ASSIGNED)).containsExactly(assigned.id());
        assertThat(ids(alice, WorkspaceQuery.Scope.SHARED)).containsExactlyInAnyOrder(assigned.id(), shared.id());
        assertThat(ids(alice, WorkspaceQuery.Scope.VISIBLE)).containsExactlyInAnyOrder(mine.id(), assigned.id(), shared.id());
    }

    @Test
    void listingIsNewestFirstPagedAndTheSizeIsCapped() {
        for (int i = 0; i < 3; i++) {
            service.create(alice, draft(WorkspaceKind.NOTE, "n" + i));
            clock.advance(Duration.ofMinutes(1));
        }

        PageResult<WorkspaceItem> first = service.list(alice, all(), 0, 2);
        PageResult<WorkspaceItem> second = service.list(alice, all(), 1, 2);

        assertThat(first.content()).extracting(WorkspaceItem::title).containsExactly("n2", "n1");
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(second.content()).extracting(WorkspaceItem::title).containsExactly("n0");
        assertThat(second.last()).isTrue();
        assertThat(service.list(alice, all(), -5, 1000).size()).isEqualTo(50);
        assertThat(service.list(alice, all(), 0, 0).size()).isEqualTo(1);
    }

    @Test
    void theSummaryCountsOpenTodosAssignedTasksOverdueAndDueReminders() {
        Instant past = START.minus(Duration.ofHours(1));
        Instant future = START.plus(Duration.ofHours(1));
        service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "overdue", null, null, WorkspacePriority.HIGH, past, null, null, null));
        service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "later", null, null, null, future, past, null, null));
        WorkspaceItem done = service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "done", null, null, null, past, null, null, null));
        service.changeStatus(alice, done.id(), WorkspaceStatus.DONE);
        service.create(bob, new WorkspaceDraft(WorkspaceKind.TASK, "for alice", null, "alice", null, past, null, null, null));
        service.create(bob, new WorkspaceDraft(WorkspaceKind.TASK, "not for alice", null, "carol", null, past, null, null, null));

        WorkspaceSummary summary = service.summary(alice);

        assertThat(summary.openTodos()).isEqualTo(2);
        assertThat(summary.openAssigned()).isEqualTo(1);
        assertThat(summary.overdue()).isEqualTo(2);
        assertThat(summary.remindersDue()).isEqualTo(1);
    }

    @Test
    void theHighPriorityOpenItemsOfTheCallerAreFoundByPriorityAndStatus() {
        WorkspaceItem urgent = service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "urgent", null, null, WorkspacePriority.HIGH, null, null, null, null));
        WorkspaceItem finished = service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "was urgent", null, null, WorkspacePriority.HIGH, null, null, null, null));
        service.changeStatus(alice, finished.id(), WorkspaceStatus.DONE);
        service.create(alice, new WorkspaceDraft(WorkspaceKind.TODO, "routine", null, null, WorkspacePriority.NORMAL, null, null, null, null));
        WorkspaceItem assigned = service.create(bob, new WorkspaceDraft(WorkspaceKind.TASK, "for alice", null, "alice", WorkspacePriority.HIGH, null, null, null, null));
        service.create(bob, new WorkspaceDraft(WorkspaceKind.TASK, "not hers", null, "carol", WorkspacePriority.HIGH, null, null, null, null));

        PageResult<WorkspaceItem> found = service.list(alice, new WorkspaceFilter(Set.of(WorkspaceKind.TODO, WorkspaceKind.TASK),
                WorkspaceStatus.OPEN, WorkspacePriority.HIGH, WorkspaceQuery.Scope.INVOLVED, null, null), 0, 20);

        assertThat(found.content()).extracting(WorkspaceItem::id).containsExactlyInAnyOrder(urgent.id(), assigned.id());
    }

    private List<String> ids(WorkspaceCaller caller, WorkspaceQuery.Scope scope) {
        return service.list(caller, new WorkspaceFilter(Set.of(), null, null, scope, null, null), 0, 50).content().stream()
                .map(WorkspaceItem::id).toList();
    }

    /** An in-memory port that applies the same visibility, scope and organization rules as the real adapters. */
    private static final class InMemoryItems implements WorkspaceItemRepository {

        final List<WorkspaceItem> items = new ArrayList<>();

        @Override
        public WorkspaceItem save(WorkspaceItem item) {
            items.removeIf(i -> i.id().equals(item.id()));
            items.add(item);
            return item;
        }

        @Override
        public Optional<WorkspaceItem> findById(String tenantId, String id) {
            return items.stream().filter(i -> i.id().equals(id) && i.tenantId().equals(tenantId)).findFirst();
        }

        @Override
        public List<WorkspaceItem> search(WorkspaceQuery q, int page, int size) {
            return items.stream().filter(i -> matches(q, i))
                    .sorted(Comparator.comparing(WorkspaceItem::createdAt).reversed().thenComparing(WorkspaceItem::id))
                    .skip((long) page * size).limit(size).toList();
        }

        @Override
        public long count(WorkspaceQuery q) {
            return items.stream().filter(i -> matches(q, i)).count();
        }

        @Override
        public boolean delete(String tenantId, String id) {
            return items.removeIf(i -> i.id().equals(id) && i.tenantId().equals(tenantId));
        }

        private static boolean matches(WorkspaceQuery q, WorkspaceItem i) {
            boolean owner = q.viewerId().equals(i.ownerId());
            boolean assignee = q.viewerId().equals(i.assigneeId());
            boolean shared = i.visibility() == WorkspaceVisibility.SHARED;
            boolean visible = switch (q.scope()) {
                case MINE -> owner;
                case ASSIGNED -> assignee;
                case INVOLVED -> owner || assignee;
                case SHARED -> shared;
                case VISIBLE -> owner || assignee || shared;
            };
            return i.tenantId().equals(q.tenantId()) && visible
                    && (q.kinds().isEmpty() || q.kinds().contains(i.kind()))
                    && (q.status() == null || q.status() == i.status())
                    && (q.priority() == null || q.priority() == i.priority())
                    && (q.refType() == null || q.refType().equals(i.refType()))
                    && (q.refId() == null || q.refId().equals(i.refId()))
                    && (q.dueBefore() == null || (i.dueAt() != null && !i.dueAt().isAfter(q.dueBefore())))
                    && (q.remindBefore() == null || (i.remindAt() != null && !i.remindAt().isAfter(q.remindBefore())));
        }
    }
}
