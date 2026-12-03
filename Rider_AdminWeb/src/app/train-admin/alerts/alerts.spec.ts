import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminAlerts } from './alerts';
import { TrainAlert } from './alerts.models';
import { TrainAlertsService } from './alerts.service';

const alert = (over: Partial<TrainAlert> = {}): TrainAlert =>
  partial<TrainAlert>({ id: 'a', severity: 'critical', type: 'REFUND_FAILED', bookingId: 9, clientTxnId: null, pnr: '123', amount: { code: 'INR', value: 100 }, occurredAt: '2026-10-01T10:00:00Z', ...over });

describe('TrainAdminAlerts', () => {
  const service = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    service.list.mockReset().mockReturnValue(of([alert(), alert({ id: 'b', severity: 'warning' }), alert({ id: 'c', severity: 'warning' })]));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainAlertsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  function create(): TrainAdminAlerts {
    const c = createInContext(TrainAdminAlerts);
    c.ngOnInit();
    return c;
  }

  it('loads alerts and counts by severity', () => {
    const c = create();
    expect(c.rows).toHaveLength(3);
    expect(c.count('warning')).toBe(2);
    expect(c.limitReached).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    c.ngOnDestroy();
  });

  it('toggles the severity filter', () => {
    const c = create();
    c.select('warning');
    expect(c.rows).toHaveLength(2);
    c.select('warning');
    expect(c.severity).toBe('');
    expect(c.rows).toHaveLength(3);
  });

  it('shows an error on failure', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
  });

  it('resolves titles, descriptions, severity labels and links with fallbacks', () => {
    const c = create();
    expect(c.title('NOPE')).toBe('NOPE');
    expect(c.description('NOPE')).toBe('');
    expect(c.severityLabel('odd')).toBe('odd');
    expect(c.link('REFUND_FAILED')).toBe('/train-admin/refunds');
    expect(c.link('NOPE')).toBeNull();
  });

  it('renders every column, including empty amount and date', () => {
    const c = create();
    const blank = alert({ pnr: null, amount: null, occurredAt: null, clientTxnId: 'tx' });
    for (const col of c.columns) {
      expect(typeof col.render?.(alert())).toBe('string');
      expect(typeof col.render?.(blank)).toBe('string');
    }
    expect(c.columns.find((x) => x.key === 'amount')?.render?.(blank)).toBe('adminShared.fields.none');
    expect(c.columns.find((x) => x.key === 'amount')?.render?.(alert())).toContain('100');
    expect(c.columns.find((x) => x.key === 'booking')?.render?.(blank)).toBe('tx');
  });
});
