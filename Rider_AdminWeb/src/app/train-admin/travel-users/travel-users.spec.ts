import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, pageOf, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminTravelUsers } from './travel-users';
import { TravelUserAdmin } from './travel-users.models';
import { TrainTravelUsersService } from './travel-users.service';

const user = (over: Partial<TravelUserAdmin> = {}): TravelUserAdmin =>
  partial<TravelUserAdmin>({
    id: 1, userId: 'u1', ownerName: 'Owner', ownerPhone: '90', fullName: 'Asha', age: 30, gender: 'Female', berthPreference: 'LB',
    nationality: 'IN', passengerFoodChoice: 'V', passengerBedrollChoice: true, childBerthFlag: false, createdAt: 'c', updatedAt: 'u', ...over,
  });

describe('TrainAdminTravelUsers', () => {
  const service = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    vi.useFakeTimers();
    service.list.mockReset().mockReturnValue(of(pageOf([user()], 45, 1, 20)));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainTravelUsersService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminTravelUsers {
    const c = createInContext(TrainAdminTravelUsers);
    c.ngOnInit();
    return c;
  }

  it('loads page one and exposes totals and stat card', () => {
    const c = create();
    expect(service.list).toHaveBeenCalledWith(1, c.pageSize, { gender: '', query: '' });
    expect(c.rows).toHaveLength(1);
    expect(c.total).toBe(45);
    expect(c.hasMore).toBe(true);
    expect(c.statCards[0].value).toBe(45);
    c.ngOnDestroy();
  });

  it('debounces the search box', () => {
    const c = create();
    c.query = 'asha';
    c.onQueryChange();
    c.onQueryChange();
    expect(service.list).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(2000);
    expect(service.list).toHaveBeenCalledTimes(2);
    expect(service.list).toHaveBeenLastCalledWith(1, c.pageSize, { gender: '', query: 'asha' });
    c.ngOnDestroy();
  });

  it('changes page size, clears filters and shows load errors', () => {
    const c = create();
    c.setPageSize(50);
    expect(service.list).toHaveBeenLastCalledWith(1, 50, { gender: '', query: '' });
    c.gender = 'Male';
    expect(c.hasFilters).toBe(true);
    c.clearFilters();
    expect(c.hasFilters).toBe(false);
    service.list.mockReturnValue(throwError(() => new Error('x')));
    c.load(2);
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    expect(c.page).toBe(2);
  });

  it('opens and closes the detail with yes/no values', () => {
    const c = create();
    c.open(user({ passengerBedrollChoice: false, childBerthFlag: true }));
    expect(c.selected?.fullName).toBe('Asha');
    expect(c.details.length).toBe(13);
    expect(c.details.find((d) => d.labelKey?.endsWith('bedroll'))?.value).toBe('adminShared.fields.no');
    expect(c.details.find((d) => d.labelKey?.endsWith('childBerth'))?.value).toBe('adminShared.fields.yes');
    c.close();
    vi.runAllTimers();
    expect(c.selected).toBeNull();
  });

  it('labels genders and renders table cells', () => {
    const c = create();
    expect(c.genderLabel(null)).toBe('');
    expect(c.genderLabel('Other-X')).toBe('Other-X');
    expect(c.owner(user({ ownerName: null }))).toBe('90');
    const blank = user({ age: null, gender: null, berthPreference: null, ownerName: null, ownerPhone: null });
    for (const col of c.columns) {
      expect(typeof col.render?.(user())).toBe('string');
      expect(typeof col.render?.(blank)).toBe('string');
    }
    expect(c.columns.find((x) => x.key === 'age')?.render?.(blank)).toBe('adminShared.fields.none');
  });
});
