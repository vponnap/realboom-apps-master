import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { createInContext, pageOf, partial } from '../../testing/component-test.helpers';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { UserNamesService } from '../shared/services/user-names.service';
import { ChangeRequestDetail } from './change-request-detail';
import { ChangeRequestsList } from './change-requests';
import { ChangeRequestDetailView, ChangeRequestTimeline, ChangeRequestView } from './change-requests.models';
import { ChangeRequestsService } from './change-requests.service';

const req = (over: Partial<ChangeRequestView> = {}): ChangeRequestView =>
  partial<ChangeRequestView>({ id: 'r1', subjectType: 'CONFIG_SETTING', subjectId: 'k|GLOBAL|', status: 'PENDING', maker: 'm1', checker: null, createdAt: 1, decidedAt: null, ...over });

describe('ChangeRequestsList', () => {
  const service = { list: vi.fn() };
  const router = { navigate: vi.fn() };
  const route = {};
  const names = { resolve: vi.fn() };
  const tz = { formatDateTime: vi.fn() };
  let c: ChangeRequestsList;

  beforeEach(() => {
    vi.useFakeTimers();
    service.list.mockReset().mockReturnValue(of(pageOf([req({ checker: 'c1', decidedAt: 5 }), req({ id: 'r2' })], 2)));
    router.navigate.mockReset().mockResolvedValue(true);
    names.resolve.mockReset().mockReturnValue(of(new Map([['m1', { id: 'm1', displayName: 'Maya', userName: 'maya' }]])));
    tz.formatDateTime.mockReset().mockReturnValue('DATE');
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ChangeRequestsService, useValue: service },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: route },
        { provide: UserNamesService, useValue: names },
        { provide: RouTimezoneService, useValue: tz },
        { provide: ApiErrorService, useValue: { messageFor: (_e: unknown, k: string) => `msg:${k}` } },
      ],
    });
    c = createInContext(ChangeRequestsList);
    c.ngOnInit();
  });

  afterEach(() => {
    c.ngOnDestroy();
    vi.useRealTimers();
  });

  it('loads the first page on init and resolves maker and checker names', () => {
    expect(service.list).toHaveBeenCalledWith(1, 20, { status: '', subjectType: '', subjectId: '', mine: false, pendingForMe: false });
    expect(c.rows).toHaveLength(2);
    expect(c.total).toBe(2);
    expect(c.loading).toBe(false);
    expect(names.resolve).toHaveBeenCalledWith(['m1', 'c1', 'm1', null]);
    expect(c.who('m1')).toBe('Maya (maya)');
    expect(c.who(null)).toBe('—');
  });

  it('builds columns whose renderers format each cell', () => {
    const byKey = Object.fromEntries(c.columns.map((col) => [col.key, col]));
    const row = c.rows[0];
    expect(byKey['title'].render).toBeUndefined();
    expect(byKey['createdAt'].render!(row)).toBe('DATE');
    expect(byKey['subjectType'].render!(row)).toBe('CONFIG_SETTING · k|GLOBAL|');
    expect(byKey['maker'].render!(row)).toBe('Maya (maya)');
    expect(byKey['status'].render!(row)).toBe('adminChangeRequests.status.PENDING');
    expect(byKey['checker'].render!(row)).toBe('c1');
    expect(byKey['checker'].render!(c.rows[1])).toBe('adminShared.fields.none');
    expect(byKey['decidedAt'].render!(row)).toBe('DATE');
    expect(byKey['decidedAt'].render!(c.rows[1])).toBe('adminShared.fields.none');
  });

  it('switches tabs, pages and page sizes and reloads', () => {
    service.list.mockClear();
    c.selectTab('all');
    expect(service.list).not.toHaveBeenCalled();
    c.page = 3;
    c.selectTab('mine');
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenLastCalledWith(1, 20, expect.objectContaining({ mine: true, pendingForMe: false }));
    c.selectTab('pendingForMe');
    expect(service.list).toHaveBeenLastCalledWith(1, 20, expect.objectContaining({ mine: false, pendingForMe: true }));
    c.onPage(4);
    expect(service.list).toHaveBeenLastCalledWith(4, 20, expect.anything());
    c.onPageSize(50);
    expect(c.pageSize).toBe(50);
    expect(service.list).toHaveBeenLastCalledWith(1, 50, expect.anything());
    expect(c.emptyKey()).toBe('adminChangeRequests.empty.pendingForMe');
  });

  it('reloads at once for dropdown filters and after a debounce for text filters', () => {
    service.list.mockClear();
    c.page = 2;
    c.status = 'APPLIED';
    c.filtersChanged(true);
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenCalledTimes(1);
    c.page = 2;
    c.filtersChanged();
    c.filtersChanged();
    expect(service.list).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(400);
    expect(service.list).toHaveBeenCalledTimes(2);
    expect(c.page).toBe(1);
  });

  it('opens a row relative to the current route', () => {
    c.open(req({ id: 'abc' }));
    expect(router.navigate).toHaveBeenCalledWith(['abc'], { relativeTo: route });
  });

  it('shows an error and empties the table when loading fails; ignores stale responses', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    c.load();
    expect(c.rows).toEqual([]);
    expect(c.total).toBe(0);
    expect(c.errorMessage).toBe('msg:adminChangeRequests.loadError');

    const first = new Subject<unknown>();
    const second = new Subject<unknown>();
    service.list.mockReturnValueOnce(first).mockReturnValueOnce(second);
    c.load();
    c.load();
    second.next(pageOf([req({ id: 'new' })], 1));
    first.next(pageOf([req({ id: 'old' })], 1));
    first.error(new Error('late'));
    expect(c.rows.map((r) => r.id)).toEqual(['new']);
    expect(c.errorMessage).toBe('');
  });

  it('labels statuses, falling back to the raw code', () => {
    expect(c.statusLabel('APPLIED')).toBe('adminChangeRequests.status.APPLIED');
    expect(c.statusLabel('ODD')).toBe('ODD');
  });
});

describe('ChangeRequestDetail', () => {
  const service = {
    get: vi.fn(), timeline: vi.fn(), approve: vi.fn(), reject: vi.fn(), withdraw: vi.fn(),
    mayDecide: vi.fn(), mayWithdraw: vi.fn(), canReview: vi.fn(),
  };
  const notifier = { success: vi.fn(), warning: vi.fn() };
  const names = { resolve: vi.fn() };
  const errors = {
    toError: vi.fn(),
    messageFor: vi.fn(),
  };
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let c: ChangeRequestDetail;

  const detail = (over: Partial<ChangeRequestView> = {}): ChangeRequestDetailView =>
    partial<ChangeRequestDetailView>({
      request: req(over),
      before: { a: 1 },
      after: { a: 2 },
      diff: { entries: [{ path: 'a', change: 'CHANGED', before: 1, after: 2 }], added: 0, removed: 0, changed: 1 },
    });
  const timeline = partial<ChangeRequestTimeline>({ entries: [{ actor: 'a1' } as never, { actor: null } as never] });

  beforeEach(() => {
    Object.values(service).forEach((f) => f.mockReset());
    notifier.success.mockReset();
    notifier.warning.mockReset();
    service.get.mockReturnValue(of(detail()));
    service.timeline.mockReturnValue(of(timeline));
    service.approve.mockReturnValue(of({}));
    service.reject.mockReturnValue(of({}));
    service.withdraw.mockReturnValue(of({}));
    names.resolve.mockReset().mockReturnValue(of(new Map()));
    errors.toError.mockReset().mockReturnValue({ status: 500, message: '' });
    errors.messageFor.mockReset().mockImplementation((_e: unknown, k?: string) => `msg:${k ?? 'plain'}`);
    params = new BehaviorSubject(convertToParamMap({ id: 'r1' }));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ChangeRequestsService, useValue: service },
        { provide: ActivatedRoute, useValue: { paramMap: params } },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: UserNamesService, useValue: names },
      ],
    });
    c = createInContext(ChangeRequestDetail);
    c.ngOnInit();
  });

  afterEach(() => {
    c.ngOnDestroy();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('loads the detail, json panels, config subject and timeline for the route id', () => {
    expect(service.get).toHaveBeenCalledWith('r1');
    expect(c.loading).toBe(false);
    expect(c.beforeLines.length).toBeGreaterThan(0);
    expect(c.afterLines.length).toBeGreaterThan(0);
    expect(c.configSubject).toEqual({ key: 'k', scope: 'GLOBAL', cityCode: null });
    expect(c.timeline).toBe(timeline);
    expect(names.resolve).toHaveBeenCalledWith(['m1', null]);
    expect(names.resolve).toHaveBeenCalledWith(['a1', null]);
    expect(c.entries).toHaveLength(1);
    expect(c.entries).toBe(c.entries);
    expect(c.request?.id).toBe('r1');
  });

  it('does nothing without an id and reloads when the route changes', () => {
    service.get.mockClear();
    params.next(convertToParamMap({}));
    expect(c.id).toBe('');
    expect(service.get).not.toHaveBeenCalled();
    params.next(convertToParamMap({ id: 'r9' }));
    expect(service.get).toHaveBeenCalledWith('r9');
  });

  it('flags not found on 404 and shows the message otherwise', () => {
    service.get.mockReturnValue(throwError(() => 'e'));
    errors.toError.mockReturnValue({ status: 404, message: '' });
    c.load();
    expect(c.notFound).toBe(true);
    expect(c.detail).toBeNull();
    errors.toError.mockReturnValue({ status: 500, message: '' });
    c.load();
    expect(c.notFound).toBe(false);
    expect(c.errorMessage).toBe('msg:adminChangeRequests.detail.loadError');
    expect(c.request).toBeNull();
    expect(c.entries).toEqual([]);
    expect(c.canDecide).toBe(false);
    expect(c.makerBlocked).toBe(false);
    expect(c.canWithdraw).toBe(false);
    expect(c.showApply).toBe(false);
  });

  it('tolerates a missing timeline and reports timeline errors', () => {
    service.timeline.mockReturnValue(of(null));
    c.load();
    expect(c.timeline).toBeNull();
    service.timeline.mockReturnValue(throwError(() => 'e'));
    c.load();
    expect(c.timelineError).toBe('msg:adminChangeRequests.detail.timeline.loadError');
  });

  it('derives decision flags from the service', () => {
    service.mayDecide.mockReturnValue(true);
    service.mayWithdraw.mockReturnValue(true);
    expect(c.canDecide).toBe(true);
    expect(c.canWithdraw).toBe(true);
    expect(c.makerBlocked).toBeFalsy();
    service.mayDecide.mockReturnValue(false);
    service.canReview.mockReturnValue(true);
    expect(c.makerBlocked).toBe(true);
    expect(c.showApply).toBe(false);
    service.get.mockReturnValue(of(detail({ status: 'APPLIED' })));
    c.load();
    expect(c.showApply).toBe(true);
    expect(c.makerBlocked).toBe(false);
  });

  it('approves with the comment, resets it and reloads', () => {
    c.comment.setValue('ok');
    c.approve();
    expect(service.approve).toHaveBeenCalledWith('r1', 'ok');
    expect(notifier.success).toHaveBeenCalledWith('adminChangeRequests.toast.approved');
    expect(c.comment.value).toBe('');
    expect(c.busy).toBe(false);
    expect(service.get).toHaveBeenCalledTimes(2);
  });

  it('does not approve while busy or when the comment is too long', () => {
    c.busy = true;
    c.approve();
    c.busy = false;
    c.comment.setValue('x'.repeat(4001));
    c.approve();
    expect(service.approve).not.toHaveBeenCalled();
  });

  it('requires a comment to reject, then rejects', () => {
    expect(c.rejectDisabled).toBe(true);
    c.reject();
    expect(service.reject).not.toHaveBeenCalled();
    c.comment.setValue('no');
    expect(c.rejectDisabled).toBe(false);
    c.reject();
    expect(service.reject).toHaveBeenCalledWith('r1', 'no');
    expect(notifier.success).toHaveBeenCalledWith('adminChangeRequests.toast.rejected');
  });

  it('maps decision failures: 403 note, 409 reload with warning, other message', () => {
    errors.toError.mockReturnValue({ status: 403, message: '' });
    service.approve.mockReturnValue(throwError(() => 'e'));
    c.approve();
    expect(c.decisionError).toBe('adminChangeRequests.detail.decision.forbidden');
    expect(c.busy).toBe(false);

    errors.toError.mockReturnValue({ status: 409, message: '' });
    service.get.mockClear();
    c.approve();
    expect(notifier.warning).toHaveBeenCalledWith('adminChangeRequests.toast.noLongerPending');
    expect(service.get).toHaveBeenCalledTimes(1);

    errors.toError.mockReturnValue({ status: 500, message: '' });
    service.reject.mockReturnValue(throwError(() => 'e'));
    c.comment.setValue('r');
    c.reject();
    expect(c.decisionError).toBe('msg:plain');
  });

  it('confirms or cancels a withdraw, restoring focus', () => {
    vi.useFakeTimers();
    const origin = document.createElement('button');
    document.body.appendChild(origin);
    const bar = document.createElement('div');
    bar.id = 'crd-withdraw-bar';
    bar.tabIndex = -1;
    document.body.appendChild(bar);
    origin.focus();
    c.withdraw();
    expect(c.confirmingWithdraw).toBe(true);
    vi.runAllTimers();
    expect(document.activeElement).toBe(bar);
    c.cancelWithdraw();
    expect(c.confirmingWithdraw).toBe(false);
    expect(document.activeElement).toBe(origin);
    c.cancelWithdraw();

    c.withdraw();
    c.confirmWithdraw();
    expect(service.withdraw).toHaveBeenCalledWith('r1');
    expect(notifier.success).toHaveBeenCalledWith('adminChangeRequests.toast.withdrawn');
    service.withdraw.mockReturnValue(throwError(() => 'e'));
    c.confirmWithdraw();
    expect(c.decisionError).toBe('msg:plain');
    vi.runAllTimers();
    origin.remove();
    bar.remove();
  });

  it('withdraw works when nothing is focused', () => {
    vi.useFakeTimers();
    vi.spyOn(document, 'activeElement', 'get').mockReturnValue(null);
    c.withdraw();
    vi.runAllTimers();
    c.cancelWithdraw();
    expect(c.confirmingWithdraw).toBe(false);
  });

  it('helpers: line class, value text, long values, toggling, labels and tones', () => {
    expect(c.lineClass({ text: '', path: 'a' }, 'before')).toBe('cr-line cr-line--changed');
    expect(c.lineClass({ text: '', path: 'zzz' }, 'before')).toBe('cr-line');
    expect(c.valueText({ a: 1 })).toBe('{"a":1}');
    expect(c.valueText(undefined)).toBe('');
    expect(c.isLong('x'.repeat(200))).toBe(true);
    expect(c.isLong('x')).toBe(false);
    c.toggle('p');
    expect(c.expanded.has('p')).toBe(true);
    c.toggle('p');
    expect(c.expanded.has('p')).toBe(false);
    expect(c.statusTone('PENDING')).toBeDefined();
    expect(c.decisionTone('APPROVED')).toBeDefined();
    expect(c.statusLabel('APPLIED')).toBe('adminChangeRequests.status.APPLIED');
    expect(c.statusLabel('ODD')).toBe('ODD');
    expect(c.timelineLabel('ENDED')).toBe('adminChangeRequests.detail.timeline.types.ENDED');
    expect(c.timelineLabel('ODD')).toBe('ODD');
    expect(c.trackIndex(4)).toBe(4);
  });
});
