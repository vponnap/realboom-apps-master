import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { TranslateModule } from '@ngx-translate/core';
import { RouDatePipe, RouSharedLibModule } from 'rou-shared-lib';
import { of } from 'rxjs';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { BookingFilter, BookingListView } from './bookings.models';
import { EMPTY_STATUS_COUNTS } from './bookings.constants';
import { TrainAdminBookings } from './bookings';
import { TrainBookingsService } from './bookings.service';

function view(total = 0): BookingListView {
  return { items: [], total, page: 1, pageSize: 10, totalPages: 1, statusCounts: { ...EMPTY_STATUS_COUNTS, All: total, Failed: 2 } };
}

describe('TrainAdminBookings', () => {
  const list = vi.fn<(page: number, size: number, filter: BookingFilter) => ReturnType<TrainBookingsService['list']>>();

  beforeEach(async () => {
    list.mockReset();
    list.mockReturnValue(of(view(3)));
    await TestBed.configureTestingModule({
      declarations: [TrainAdminBookings],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), SharedUiModule, RouDatePipe, RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: TrainBookingsService, useValue: { list } },
        { provide: ApiErrorService, useValue: { messageFor: () => 'err', notify: () => 'err' } },
        { provide: NotificationService, useValue: { success: () => undefined, error: () => undefined } },
      ],
    }).compileComponents();
  });

  it('loads the first page on init and shows tab counts', () => {
    const fixture = TestBed.createComponent(TrainAdminBookings);
    fixture.detectChanges();
    expect(list).toHaveBeenCalledTimes(1);
    expect(list.mock.calls[0].slice(0, 2)).toEqual([1, 10]);
    expect(fixture.componentInstance.counts.Failed).toBe(2);
    const tabs = (fixture.nativeElement as HTMLElement).querySelectorAll('.tab-toggle .tab-btn');
    expect(tabs.length).toBe(5);
    expect(tabs[3].textContent).toContain('2');
  });

  it('switching tab reloads from page one with the status filter', () => {
    const fixture = TestBed.createComponent(TrainAdminBookings);
    fixture.detectChanges();
    fixture.componentInstance.page = 4;
    fixture.componentInstance.selectTab('Failed');
    const last = list.mock.calls[list.mock.calls.length - 1];
    expect(last[0]).toBe(1);
    expect(last[2].status).toBe('Failed');
    expect(fixture.componentInstance.showStatusColumn).toBe(false);
  });

  it('holds back a reversed date range and clears filters but keeps the tab', () => {
    const fixture = TestBed.createComponent(TrainAdminBookings);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    cmp.selectTab('Pending');
    const before = list.mock.calls.length;
    cmp.filter = { ...cmp.filter, fromDate: '2026-10-10', toDate: '2026-10-01' };
    cmp.filtersChanged();
    expect(cmp.dateRangeInvalid).toBe(true);
    expect(list.mock.calls.length).toBe(before);
    cmp.clearFilters();
    expect(cmp.filter.status).toBe('Pending');
    expect(cmp.filter.fromDate).toBe('');
    expect(list.mock.calls.length).toBe(before + 1);
  });

  it('debounces the search and resets to page one', () => {
    vi.useFakeTimers();
    try {
      const fixture = TestBed.createComponent(TrainAdminBookings);
      fixture.detectChanges();
      const cmp = fixture.componentInstance;
      const before = list.mock.calls.length;
      cmp.onSearch('abc');
      cmp.onSearch('abcd');
      vi.advanceTimersByTime(299);
      expect(list.mock.calls.length).toBe(before);
      vi.advanceTimersByTime(2);
      expect(list.mock.calls.length).toBe(before + 1);
      expect(list.mock.calls[before][2].query).toBe('abcd');
    } finally {
      vi.useRealTimers();
    }
  });
});
