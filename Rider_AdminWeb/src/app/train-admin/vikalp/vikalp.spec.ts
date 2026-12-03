import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, pageOf, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminVikalp } from './vikalp';
import { VikalpAllotment } from './vikalp.models';
import { TrainVikalpService } from './vikalp.service';

const row = (over: Partial<VikalpAllotment> = {}): VikalpAllotment =>
  partial<VikalpAllotment>({
    bookingId: 5, clientTxnId: null, pnr: '123', trainName: 'Express', journeyDate: '2026-10-01', optedAt: '2026-09-30T10:00:00Z',
    selectedTrains: 2, specialTrainFlag: '1', irctcMessage: 'ok', optInCount: 1, ...over,
  });

describe('TrainAdminVikalp', () => {
  const service = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    service.list.mockReset().mockReturnValue(of(pageOf([row()], 45, 1, 20)));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainVikalpService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  function create(): TrainAdminVikalp {
    const c = createInContext(TrainAdminVikalp);
    c.ngOnInit();
    return c;
  }

  it('loads the first page and tracks whether more exist', () => {
    const c = create();
    expect(service.list).toHaveBeenCalledWith(1, c.pageSize);
    expect(c.rows).toHaveLength(1);
    expect(c.hasMore).toBe(true);
    expect(c.lastUpdated).not.toBeNull();
    c.ngOnDestroy();
  });

  it('pages and resizes', () => {
    const c = create();
    c.onPage(2);
    expect(service.list).toHaveBeenLastCalledWith(2, c.pageSize);
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenLastCalledWith(1, 50);
  });

  it('shows an error on failure', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
  });

  it('renders all columns and the special-train flag', () => {
    const c = create();
    const blank = row({ pnr: null, clientTxnId: null, trainName: null, journeyDate: null, optedAt: 'bad', irctcMessage: null, specialTrainFlag: '0' });
    for (const col of c.columns) {
      expect(typeof col.render?.(row())).toBe('string');
      expect(typeof col.render?.(blank)).toBe('string');
    }
    expect(c.columns.find((x) => x.key === 'clientTxnId')?.render?.(blank)).toBe('5');
    expect(c.columns.find((x) => x.key === 'specialTrainFlag')?.render?.(row())).toBe('adminTrainVikalp.special.included');
    expect(c.columns.find((x) => x.key === 'specialTrainFlag')?.render?.(blank)).toBe('adminTrainVikalp.special.excluded');
    expect(c.columns.find((x) => x.key === 'journeyDate')?.render?.(blank)).toBe('adminShared.fields.none');
  });
});
