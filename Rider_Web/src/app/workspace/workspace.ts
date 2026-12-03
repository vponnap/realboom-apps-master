import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs/operators';

import { AppDialogService } from '../shared/services/app-dialog-service';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import {
  WORKSPACE_MAX_BODY,
  WORKSPACE_MAX_TITLE,
  WORKSPACE_MESSAGE_KEYS,
  WORKSPACE_PAGE_SIZE,
  WORKSPACE_PRIORITIES,
  WORKSPACE_PRIORITY_LABEL_KEYS,
  WORKSPACE_PRIVILEGES,
  WORKSPACE_TABS,
  WorkspaceTab,
} from './workspace.constants';
import { canEditItem, canTickItem, dueState, fromLocalInput, openFirst, toLocalInput } from './workspace.helpers';
import { DueState, WorkspaceDraft, WorkspaceItem, WorkspacePriority } from './workspace.models';
import { WorkspaceService } from './workspace.service';

/** What the add / edit form holds, as the inputs give it (the due date and reminder are datetime-local text). */
interface WorkspaceForm {
  title: string;
  body: string;
  assigneeId: string;
  priority: WorkspacePriority;
  due: string;
  remind: string;
}

const emptyForm = (): WorkspaceForm => ({ title: '', body: '', assigneeId: '', priority: 'NORMAL', due: '', remind: '' });

/**
 * The operations workspace: personal notes and to-dos, team tasks and shift-handover notes in one screen. The organization
 * and the user are the session's (the server takes them from the token); who may edit, tick off or delete an item is decided
 * by the server too, the buttons here only follow it.
 */
@Component({
  selector: 'app-workspace',
  standalone: false,
  templateUrl: './workspace.html',
  styleUrl: './workspace.scss',
})
export class Workspace implements OnInit {
  private readonly svc = inject(WorkspaceService);
  private readonly auth = inject(AuthService);
  private readonly notify = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(AppDialogService);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly tabs = WORKSPACE_TABS;
  readonly privileges = WORKSPACE_PRIVILEGES;
  readonly priorities = WORKSPACE_PRIORITIES;
  readonly priorityKeys = WORKSPACE_PRIORITY_LABEL_KEYS;
  readonly maxTitle = WORKSPACE_MAX_TITLE;
  readonly maxBody = WORKSPACE_MAX_BODY;

  active: WorkspaceTab = WORKSPACE_TABS[0];
  items: WorkspaceItem[] = [];
  total = 0;
  page = 0;
  loading = false;
  loadError = false;
  saving = false;
  editingId: string | null = null;
  form: WorkspaceForm = emptyForm();

  get userId(): string | null {
    return this.auth.currentUser?.id ?? null;
  }

  get hasMore(): boolean {
    return this.items.length < this.total;
  }

  /** The form needs a title where the tab has one, and text where it has none (handover notes). */
  get canSubmit(): boolean {
    const text = this.active.titled ? this.form.title : this.form.body;
    return !this.saving && text.trim().length > 0;
  }

  ngOnInit(): void {
    this.reload();
  }

  selectTab(tab: WorkspaceTab): void {
    if (tab === this.active) return;
    this.active = tab;
    this.cancelEdit();
    this.reload();
  }

  reload(): void {
    this.page = 0;
    this.load(false);
  }

  loadMore(): void {
    this.page += 1;
    this.load(true);
  }

  private load(append: boolean): void {
    this.loading = true;
    this.loadError = false;
    this.svc
      .list({ kinds: [this.active.kind], scope: this.active.scope }, this.page, WORKSPACE_PAGE_SIZE)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (res) => {
          this.total = res.totalElements;
          this.items = openFirst(append ? [...this.items, ...res.content] : res.content);
        },
        error: () => {
          this.loadError = true;
          this.notify.error(this.translate.instant(WORKSPACE_MESSAGE_KEYS.loadFailed));
        },
      });
  }

  /** Creates the item, or saves the one being edited. */
  submit(): void {
    if (!this.canSubmit) return;
    const draft = this.toDraft();
    this.saving = true;
    const request = this.editingId ? this.svc.update(this.editingId, draft) : this.svc.create(draft);
    request.pipe(finalize(() => { this.saving = false; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.notify.success(this.translate.instant(WORKSPACE_MESSAGE_KEYS.saved));
        this.cancelEdit();
        this.reload();
      },
      error: (err: unknown) => this.notify.error(this.errorText(err, WORKSPACE_MESSAGE_KEYS.saveFailed)),
    });
  }

  edit(item: WorkspaceItem): void {
    this.editingId = item.id;
    this.form = {
      title: item.title ?? '',
      body: item.body ?? '',
      assigneeId: item.assigneeId ?? '',
      priority: item.priority,
      due: toLocalInput(item.dueAt),
      remind: toLocalInput(item.remindAt),
    };
  }

  cancelEdit(): void {
    this.editingId = null;
    this.form = emptyForm();
  }

  /** Ticks an open item off, or re-opens a finished one. */
  toggleDone(item: WorkspaceItem): void {
    this.svc.setStatus(item.id, item.status === 'DONE' ? 'OPEN' : 'DONE').subscribe({
      next: () => this.reload(),
      error: (err: unknown) => this.notify.error(this.errorText(err, WORKSPACE_MESSAGE_KEYS.saveFailed)),
    });
  }

  remove(item: WorkspaceItem): void {
    this.dialog
      .confirm({
        title: this.translate.instant(WORKSPACE_MESSAGE_KEYS.deleteTitle),
        message: this.translate.instant(WORKSPACE_MESSAGE_KEYS.deleteMessage),
        icon: 'bi-trash',
        variant: 'warning',
        confirmText: this.translate.instant(WORKSPACE_MESSAGE_KEYS.deleteConfirm),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.svc.remove(item.id).subscribe({
          next: () => {
            this.notify.success(this.translate.instant(WORKSPACE_MESSAGE_KEYS.deleted));
            if (this.editingId === item.id) this.cancelEdit();
            this.reload();
          },
          error: (err: unknown) => this.notify.error(this.errorText(err, WORKSPACE_MESSAGE_KEYS.saveFailed)),
        });
      });
  }

  isMine(item: WorkspaceItem): boolean {
    return canEditItem(item, this.userId);
  }

  canTick(item: WorkspaceItem): boolean {
    return canTickItem(item, this.userId);
  }

  due(item: WorkspaceItem): DueState {
    return dueState(item, new Date());
  }

  trackItem(_: number, item: WorkspaceItem): string {
    return item.id;
  }

  private toDraft(): WorkspaceDraft {
    const tab = this.active;
    return {
      kind: tab.kind,
      title: tab.titled ? this.form.title : null,
      body: this.form.body,
      assigneeId: tab.assignee ? this.form.assigneeId : null,
      priority: tab.priority ? this.form.priority : null,
      dueAt: tab.due ? fromLocalInput(this.form.due) : null,
      remindAt: tab.reminder ? fromLocalInput(this.form.remind) : null,
    };
  }

  /** The server's own message when it sent one, else the generic text of the action. */
  private errorText(err: unknown, fallbackKey: string): string {
    const body = (err as { error?: { message?: string; responseObject?: { message?: string }[] } })?.error;
    const detail = body?.responseObject?.[0]?.message ?? body?.message;
    return detail ?? this.translate.instant(fallbackKey);
  }
}
